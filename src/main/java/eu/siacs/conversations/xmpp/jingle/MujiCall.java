package eu.siacs.conversations.xmpp.jingle;

import android.content.Context;
import android.media.AudioManager;
import android.util.Log;
import androidx.annotation.NonNull;
import com.google.common.base.Strings;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Iterables;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;
import com.google.common.util.concurrent.SettableFuture;
import eu.siacs.conversations.Config;
import eu.siacs.conversations.xmpp.Jid;
import eu.siacs.conversations.xmpp.XmppConnection;
import eu.siacs.conversations.xmpp.jingle.stanzas.IceUdpTransportInfo;
import eu.siacs.conversations.xmpp.jingle.stanzas.RtpDescription;
import im.conversations.android.xmpp.model.error.Condition;
import im.conversations.android.xmpp.model.jingle.Jingle;
import im.conversations.android.xmpp.model.jingle.Reason;
import im.conversations.android.xmpp.model.jingle.error.JingleCondition;
import im.conversations.android.xmpp.model.stanza.Iq;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.DataChannel;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStream;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.VideoTrack;
import org.webrtc.audio.JavaAudioDeviceModule;

/**
 * A XEP-0272 Muji group call: one Jingle RTP session with every other participant of the room
 * (full mesh), sharing one set of local tracks. All WebRTC work runs on a single thread.
 */
public class MujiCall {

    public interface Listener {
        void onCallChanged();
    }

    public enum State {
        PREPARING,
        ACTIVE,
        ENDED
    }

    public enum PeerState {
        CONNECTING,
        CONNECTED,
        FAILED
    }

    /** What the UI shows for one remote participant. */
    public record Participant(Jid address, String nick, PeerState state, VideoTrack video) {}

    private static final long STEP_TIMEOUT_SECONDS = 10;
    private static final long GATHERING_TIMEOUT_SECONDS = 3;
    private static final List<String> STREAM = ImmutableList.of("muji");

    private final Context context;
    private final XmppConnection connection;
    private final Jid room;
    private final Jid self;
    private final Set<Media> media;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Map<Jid, Peer> peers = new ConcurrentHashMap<>();
    private final Set<Listener> listeners = new CopyOnWriteArraySet<>();

    private volatile State state = State.PREPARING;
    private volatile boolean muted;
    private volatile boolean cameraOff;
    private volatile boolean speaker;
    private Collection<PeerConnection.IceServer> iceServers = Collections.emptyList();
    private EglBase eglBase;
    private PeerConnectionFactory factory;
    private AudioSource audioSource;
    private AudioTrack audioTrack;
    private VideoSourceWrapper videoSource;
    private VideoTrack videoTrack;
    private int previousAudioMode = AudioManager.MODE_NORMAL;

    public MujiCall(
            final Context context,
            final XmppConnection connection,
            final Jid room,
            final Jid self,
            final Set<Media> media) {
        this.context = context.getApplicationContext();
        this.connection = connection;
        this.room = room.asBareJid();
        this.self = self;
        this.media = media.isEmpty() ? EnumSet.of(Media.AUDIO) : EnumSet.copyOf(media);
        this.speaker = this.media.contains(Media.VIDEO);
    }

    // ---- public state ------------------------------------------------------------------------

    public Jid getRoom() {
        return room;
    }

    public Jid getSelf() {
        return self;
    }

    public Set<Media> getMedia() {
        return Collections.unmodifiableSet(media);
    }

    public State getState() {
        return state;
    }

    public boolean isMuted() {
        return muted;
    }

    public boolean isCameraOff() {
        return cameraOff || videoTrack == null;
    }

    public boolean hasCamera() {
        return videoTrack != null;
    }

    public boolean isSpeaker() {
        return speaker;
    }

    public EglBase.Context getEglContext() {
        final EglBase base = this.eglBase;
        return base == null ? null : base.getEglBaseContext();
    }

    public VideoTrack getLocalVideo() {
        return cameraOff ? null : videoTrack;
    }

    public List<Participant> getParticipants() {
        final List<Participant> participants = new ArrayList<>();
        for (final Peer peer : peers.values()) {
            participants.add(
                    new Participant(peer.with, peer.with.getResource(), peer.state, peer.remoteVideo));
        }
        participants.sort((a, b) -> Strings.nullToEmpty(a.nick()).compareToIgnoreCase(Strings.nullToEmpty(b.nick())));
        return participants;
    }

    public boolean hasPeer(final Jid with) {
        return peers.containsKey(with);
    }

    public void addListener(final Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(final Listener listener) {
        listeners.remove(listener);
    }

    private void changed() {
        for (final Listener listener : listeners) {
            listener.onCallChanged();
        }
    }

    // ---- controls ----------------------------------------------------------------------------

    public void setMuted(final boolean muted) {
        this.muted = muted;
        executor.execute(
                () -> {
                    if (audioTrack != null) {
                        audioTrack.setEnabled(!muted);
                    }
                    changed();
                });
    }

    public void setCameraOff(final boolean off) {
        this.cameraOff = off;
        executor.execute(
                () -> {
                    if (videoTrack != null) {
                        videoTrack.setEnabled(!off);
                        try {
                            if (off) {
                                videoSource.stopCapture();
                            } else {
                                videoSource.startCapture();
                            }
                        } catch (final InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    changed();
                });
    }

    public void switchCamera() {
        executor.execute(
                () -> {
                    if (videoSource != null && videoSource.isCameraSwitchable()) {
                        videoSource.switchCamera();
                    }
                });
    }

    public void setSpeaker(final boolean on) {
        this.speaker = on;
        final AudioManager audioManager = context.getSystemService(AudioManager.class);
        if (audioManager != null) {
            audioManager.setSpeakerphoneOn(on);
        }
        changed();
    }

    // ---- lifecycle ---------------------------------------------------------------------------

    /** Sets up WebRTC and the local tracks; the call stays in PREPARING until [activate]. */
    public ListenableFuture<Void> start(final Collection<PeerConnection.IceServer> iceServers) {
        final SettableFuture<Void> started = SettableFuture.create();
        executor.execute(
                () -> {
                    try {
                        setup(iceServers);
                        started.set(null);
                    } catch (final RuntimeException e) {
                        started.setException(e);
                    }
                });
        return started;
    }

    private void setup(final Collection<PeerConnection.IceServer> iceServers) {
        this.iceServers = ImmutableList.copyOf(iceServers);
        PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context)
                        .setFieldTrials("WebRTC-BindUsingInterfaceName/Enabled/")
                        .createInitializationOptions());
        this.eglBase = EglBase.create();
        this.factory =
                PeerConnectionFactory.builder()
                        .setVideoDecoderFactory(new DefaultVideoDecoderFactory(eglBase.getEglBaseContext()))
                        .setVideoEncoderFactory(
                                new DefaultVideoEncoderFactory(eglBase.getEglBaseContext(), true, true))
                        .setAudioDeviceModule(
                                JavaAudioDeviceModule.builder(context)
                                        .setUseHardwareAcousticEchoCanceler(true)
                                        .createAudioDeviceModule())
                        .createPeerConnectionFactory();
        this.audioSource = factory.createAudioSource(new MediaConstraints());
        this.audioTrack = factory.createAudioTrack(TrackWrapper.id(AudioTrack.class), audioSource);
        if (media.contains(Media.VIDEO)) {
            final VideoSourceWrapper source = new VideoSourceWrapper.Factory(context).create();
            if (source != null) {
                source.initialize(factory, context, eglBase.getEglBaseContext());
                source.startCapture();
                this.videoSource = source;
                this.videoTrack =
                        factory.createVideoTrack(TrackWrapper.id(VideoTrack.class), source.getVideoSource());
            }
        }
        final AudioManager audioManager = context.getSystemService(AudioManager.class);
        if (audioManager != null) {
            previousAudioMode = audioManager.getMode();
            audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
            audioManager.setSpeakerphoneOn(speaker);
        }
        changed();
    }

    public void activate() {
        if (state == State.PREPARING) {
            state = State.ACTIVE;
            changed();
        }
    }

    /** Hangs up every session and releases WebRTC. */
    public void end() {
        if (state == State.ENDED) {
            return;
        }
        state = State.ENDED;
        executor.execute(
                () -> {
                    for (final Peer peer : ImmutableList.copyOf(peers.values())) {
                        sendTerminate(peer.with, peer.sessionId, new Reason.Success());
                        peer.close();
                    }
                    peers.clear();
                    release();
                    changed();
                });
        executor.shutdown();
    }

    private void release() {
        try {
            if (videoSource != null) {
                videoSource.stopCapture();
                videoSource.dispose();
            }
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (final RuntimeException e) {
            Log.d(Config.LOGTAG, "could not release camera", e);
        }
        if (videoTrack != null) {
            videoTrack.dispose();
        }
        if (audioTrack != null) {
            audioTrack.dispose();
        }
        if (audioSource != null) {
            audioSource.dispose();
        }
        if (factory != null) {
            factory.dispose();
        }
        if (eglBase != null) {
            eglBase.release();
        }
        videoSource = null;
        videoTrack = null;
        audioTrack = null;
        audioSource = null;
        factory = null;
        eglBase = null;
        final AudioManager audioManager = context.getSystemService(AudioManager.class);
        if (audioManager != null) {
            audioManager.setSpeakerphoneOn(false);
            audioManager.setMode(previousAudioMode);
        }
    }

    // ---- sessions ----------------------------------------------------------------------------

    /** Starts a session with [with], a participant that announced Muji contents. */
    public void initiate(final Jid with) {
        if (state == State.ENDED || with.equals(self)) {
            return;
        }
        executor.execute(
                () -> {
                    if (peers.containsKey(with) || factory == null) {
                        return;
                    }
                    final Peer peer = createPeer(with, newSessionId(), true);
                    try {
                        if (!media.contains(Media.VIDEO) || videoTrack == null) {
                            peer.connection.addTransceiver(
                                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                                    new RtpTransceiver.RtpTransceiverInit(
                                            RtpTransceiver.RtpTransceiverDirection.RECV_ONLY));
                        }
                        final org.webrtc.SessionDescription offer = create(peer.connection, true);
                        setDescription(peer.connection, offer, true);
                        final RtpContentMap local = gathered(peer, true);
                        peer.local = local;
                        final Iq iq = local.toJinglePacket(Jingle.Action.SESSION_INITIATE, peer.sessionId);
                        iq.getExtension(Jingle.class).setInitiator(self);
                        send(peer, iq);
                    } catch (final Exception e) {
                        Log.d(Config.LOGTAG, room + ": could not initiate Muji session with " + with, e);
                        dropPeer(peer, new Reason.FailedApplication());
                    }
                });
    }

    /** A Jingle iq from an occupant of the call's room. */
    public void deliver(final Iq packet, final Jingle jingle) {
        final Jid from = packet.getFrom();
        if (from == null || state == State.ENDED) {
            connection.sendErrorFor(packet, new Condition.ItemNotFound(), new JingleCondition.UnknownSession());
            return;
        }
        executor.execute(() -> handle(packet, jingle, from));
    }

    private void handle(final Iq packet, final Jingle jingle, final Jid from) {
        final Jingle.Action action = jingle.getAction();
        final Peer existing = peers.get(from);
        if (action == Jingle.Action.SESSION_INITIATE) {
            if (existing != null && existing.initiator && existing.remote == null) {
                // glare: both sides initiated; the lower full address keeps its session
                if (self.toString().compareTo(from.toString()) < 0) {
                    connection.sendErrorFor(packet, new Condition.Conflict(), new JingleCondition.TieBreak());
                    return;
                }
                dropPeer(existing, new Reason.AlternativeSession());
            } else if (existing != null) {
                dropPeer(existing, new Reason.AlternativeSession());
            }
            accept(packet, jingle, from);
            return;
        }
        if (existing == null || !existing.sessionId.equals(jingle.getSessionId())) {
            connection.sendErrorFor(packet, new Condition.ItemNotFound(), new JingleCondition.UnknownSession());
            return;
        }
        switch (action) {
            case SESSION_ACCEPT -> {
                connection.sendResultFor(packet);
                try {
                    final RtpContentMap remote = RtpContentMap.of(jingle);
                    existing.remote = remote;
                    setDescription(
                            existing.connection,
                            new org.webrtc.SessionDescription(
                                    org.webrtc.SessionDescription.Type.ANSWER,
                                    SessionDescription.of(remote, false).toString()),
                            false);
                } catch (final Exception e) {
                    Log.d(Config.LOGTAG, room + ": invalid Muji session-accept from " + from, e);
                    dropPeer(existing, new Reason.FailedApplication());
                }
            }
            case TRANSPORT_INFO -> {
                connection.sendResultFor(packet);
                try {
                    addCandidates(existing, RtpContentMap.of(jingle));
                } catch (final RuntimeException e) {
                    Log.d(Config.LOGTAG, room + ": invalid transport-info from " + from, e);
                }
            }
            case SESSION_TERMINATE -> {
                connection.sendResultFor(packet);
                existing.close();
                peers.remove(from);
                changed();
            }
            case SESSION_INFO -> connection.sendResultFor(packet);
            default ->
                    connection.sendErrorFor(
                            packet, new Condition.FeatureNotImplemented(), new JingleCondition.UnsupportedInfo());
        }
    }

    private void accept(final Iq packet, final Jingle jingle, final Jid from) {
        final RtpContentMap remote;
        try {
            remote = RtpContentMap.of(jingle);
        } catch (final RuntimeException e) {
            connection.sendErrorFor(packet, new Condition.BadRequest());
            return;
        }
        if (factory == null) {
            connection.sendErrorFor(packet, new Condition.ResourceConstraint());
            return;
        }
        connection.sendResultFor(packet);
        final Peer peer = createPeer(from, jingle.getSessionId(), false);
        peer.remote = remote;
        try {
            setDescription(
                    peer.connection,
                    new org.webrtc.SessionDescription(
                            org.webrtc.SessionDescription.Type.OFFER,
                            SessionDescription.of(remote, true).toString()),
                    false);
            final org.webrtc.SessionDescription answer = create(peer.connection, false);
            setDescription(peer.connection, answer, true);
            final RtpContentMap local = gathered(peer, false);
            peer.local = local;
            final Iq iq = local.toJinglePacket(Jingle.Action.SESSION_ACCEPT, peer.sessionId);
            iq.getExtension(Jingle.class).setResponder(self);
            send(peer, iq);
        } catch (final Exception e) {
            Log.d(Config.LOGTAG, room + ": could not accept Muji session from " + from, e);
            dropPeer(peer, new Reason.FailedApplication());
        }
    }

    /** Called when [with] left the call (presence without contents, or unavailable). */
    public void participantLeft(final Jid with) {
        executor.execute(
                () -> {
                    final Peer peer = peers.remove(with);
                    if (peer != null) {
                        peer.close();
                        changed();
                    }
                });
    }

    private Peer createPeer(final Jid with, final String sessionId, final boolean initiator) {
        final Peer peer = new Peer(with, sessionId, initiator);
        final PeerConnection.RTCConfiguration configuration =
                WebRTCWrapper.buildConfiguration(iceServers, false, false);
        final PeerConnection pc = factory.createPeerConnection(configuration, peer);
        if (pc == null) {
            throw new IllegalStateException("Could not create PeerConnection");
        }
        peer.connection = pc;
        pc.addTrack(audioTrack, STREAM);
        if (videoTrack != null) {
            pc.addTrack(videoTrack, STREAM);
        }
        pc.setAudioPlayout(true);
        pc.setAudioRecording(true);
        peers.put(with, peer);
        changed();
        return peer;
    }

    private void dropPeer(final Peer peer, final Reason reason) {
        sendTerminate(peer.with, peer.sessionId, reason);
        peer.close();
        peers.remove(peer.with, peer);
        changed();
    }

    private void sendTerminate(final Jid with, final String sessionId, final Reason reason) {
        final Iq iq = new Iq(Iq.Type.SET);
        final Jingle jingle = iq.addExtension(new Jingle(Jingle.Action.SESSION_TERMINATE, sessionId));
        jingle.setReason(reason, null);
        iq.setTo(with);
        connection.sendIqPacket(iq);
    }

    private void send(final Peer peer, final Iq iq) {
        iq.setTo(peer.with);
        Futures.addCallback(
                connection.sendIqPacket(iq),
                new FutureCallback<>() {
                    @Override
                    public void onSuccess(final Iq result) {}

                    @Override
                    public void onFailure(@NonNull final Throwable t) {
                        executor.execute(
                                () -> {
                                    if (peers.get(peer.with) == peer) {
                                        peer.close();
                                        peers.remove(peer.with);
                                        changed();
                                    }
                                });
                    }
                },
                MoreExecutors.directExecutor());
    }

    /** Waits for ICE gathering and returns the local description with all its candidates. */
    private static RtpContentMap gathered(final Peer peer, final boolean initiator) throws Exception {
        try {
            peer.gathering.get(GATHERING_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (final java.util.concurrent.TimeoutException e) {
            Log.d(Config.LOGTAG, "ICE gathering did not complete; sending what we have");
        }
        final org.webrtc.SessionDescription description = peer.connection.getLocalDescription();
        final SessionDescription sdp = SessionDescription.parse(description.description);
        return RtpContentMap.of(sdp, initiator).withCandidates(candidates(sdp));
    }

    private static ImmutableMultimap<String, IceUdpTransportInfo.Candidate> candidates(
            final SessionDescription description) {
        final ImmutableMultimap.Builder<String, IceUdpTransportInfo.Candidate> builder =
                new ImmutableMultimap.Builder<>();
        for (final SessionDescription.Media m : description.media) {
            final String mid = Iterables.getFirst(m.attributes.get("mid"), null);
            if (Strings.isNullOrEmpty(mid)) {
                continue;
            }
            for (final String value : m.attributes.get("candidate")) {
                final IceUdpTransportInfo.Candidate candidate =
                        IceUdpTransportInfo.Candidate.fromSdpAttributeValue(value, null);
                if (candidate != null) {
                    builder.put(mid, candidate);
                }
            }
        }
        return builder.build();
    }

    private static void addCandidates(final Peer peer, final RtpContentMap contents) {
        final RtpContentMap offer = peer.initiator ? peer.local : peer.remote;
        if (offer == null) {
            return;
        }
        final List<String> tags = offer.group == null ? offer.getNames() : offer.group.getIdentificationTags();
        for (final Map.Entry<String, DescriptionTransport<RtpDescription, IceUdpTransportInfo>> content :
                contents.contents.entrySet()) {
            final String mid = content.getKey();
            final IceUdpTransportInfo transport = content.getValue().transport;
            final IceUdpTransportInfo.Credentials credentials = transport.getCredentials();
            final String ufrag = credentials == null ? null : credentials.ufrag;
            for (final IceUdpTransportInfo.Candidate candidate : transport.getCandidates()) {
                try {
                    peer.connection.addIceCandidate(
                            new IceCandidate(mid, tags.indexOf(mid), candidate.toSdpAttribute(ufrag)));
                } catch (final IllegalArgumentException e) {
                    Log.d(Config.LOGTAG, "ignoring invalid ICE candidate: " + e.getMessage());
                }
            }
        }
    }

    private static org.webrtc.SessionDescription create(final PeerConnection pc, final boolean offer)
            throws Exception {
        final SettableFuture<org.webrtc.SessionDescription> future = SettableFuture.create();
        final SdpObserver observer =
                new SdpObserver() {
                    @Override
                    public void onCreateSuccess(final org.webrtc.SessionDescription description) {
                        future.set(description);
                    }

                    @Override
                    public void onSetSuccess() {}

                    @Override
                    public void onCreateFailure(final String error) {
                        future.setException(new IllegalStateException(error));
                    }

                    @Override
                    public void onSetFailure(final String error) {}
                };
        if (offer) {
            pc.createOffer(observer, new MediaConstraints());
        } else {
            pc.createAnswer(observer, new MediaConstraints());
        }
        return future.get(STEP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private static void setDescription(
            final PeerConnection pc, final org.webrtc.SessionDescription description, final boolean local)
            throws Exception {
        final SettableFuture<Void> future = SettableFuture.create();
        final SdpObserver observer =
                new SdpObserver() {
                    @Override
                    public void onCreateSuccess(final org.webrtc.SessionDescription d) {}

                    @Override
                    public void onSetSuccess() {
                        future.set(null);
                    }

                    @Override
                    public void onCreateFailure(final String error) {}

                    @Override
                    public void onSetFailure(final String error) {
                        future.setException(new IllegalStateException(error));
                    }
                };
        if (local) {
            pc.setLocalDescription(observer, description);
        } else {
            pc.setRemoteDescription(observer, description);
        }
        future.get(STEP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private static String newSessionId() {
        final byte[] random = new byte[12];
        new SecureRandom().nextBytes(random);
        return com.google.common.io.BaseEncoding.base32().omitPadding().encode(random).toLowerCase(java.util.Locale.ROOT);
    }

    /** One Jingle session in the mesh. */
    private final class Peer implements PeerConnection.Observer {
        final Jid with;
        final String sessionId;
        final boolean initiator;
        final SettableFuture<Void> gathering = SettableFuture.create();
        PeerConnection connection;
        RtpContentMap local;
        RtpContentMap remote;
        volatile PeerState state = PeerState.CONNECTING;
        volatile VideoTrack remoteVideo;

        Peer(final Jid with, final String sessionId, final boolean initiator) {
            this.with = with;
            this.sessionId = sessionId;
            this.initiator = initiator;
        }

        void close() {
            final PeerConnection pc = this.connection;
            this.connection = null;
            this.remoteVideo = null;
            if (pc != null) {
                try {
                    pc.dispose();
                } catch (final IllegalStateException e) {
                    Log.d(Config.LOGTAG, "could not dispose peer connection", e);
                }
            }
        }

        @Override
        public void onSignalingChange(final PeerConnection.SignalingState signalingState) {}

        @Override
        public void onIceConnectionChange(final PeerConnection.IceConnectionState iceConnectionState) {}

        @Override
        public void onConnectionChange(final PeerConnection.PeerConnectionState newState) {
            final PeerState mapped =
                    switch (newState) {
                        case CONNECTED -> PeerState.CONNECTED;
                        case FAILED -> PeerState.FAILED;
                        default -> PeerState.CONNECTING;
                    };
            if (mapped != state) {
                state = mapped;
                changed();
            }
        }

        @Override
        public void onIceConnectionReceivingChange(final boolean receiving) {}

        @Override
        public void onIceGatheringChange(final PeerConnection.IceGatheringState gatheringState) {
            if (gatheringState == PeerConnection.IceGatheringState.COMPLETE) {
                gathering.set(null);
            }
        }

        @Override
        public void onIceCandidate(final IceCandidate iceCandidate) {}

        @Override
        public void onIceCandidatesRemoved(final IceCandidate[] iceCandidates) {}

        @Override
        public void onAddStream(final MediaStream mediaStream) {}

        @Override
        public void onRemoveStream(final MediaStream mediaStream) {}

        @Override
        public void onDataChannel(final DataChannel dataChannel) {}

        @Override
        public void onRenegotiationNeeded() {}

        @Override
        public void onTrack(final RtpTransceiver transceiver) {
            final MediaStreamTrack track = transceiver.getReceiver().track();
            if (track instanceof VideoTrack video) {
                remoteVideo = video;
                changed();
            }
        }
    }
}
