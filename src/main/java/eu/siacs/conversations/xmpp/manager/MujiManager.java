package eu.siacs.conversations.xmpp.manager;

import android.content.Context;
import android.util.Log;
import androidx.annotation.NonNull;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.MoreExecutors;
import eu.siacs.conversations.Config;
import eu.siacs.conversations.entities.Conversation;
import eu.siacs.conversations.services.XmppConnectionService;
import eu.siacs.conversations.xmpp.Jid;
import eu.siacs.conversations.xmpp.XmppConnection;
import eu.siacs.conversations.xmpp.jingle.Media;
import eu.siacs.conversations.xmpp.jingle.MujiCall;
import im.conversations.android.xmpp.model.Extension;
import im.conversations.android.xmpp.model.jingle.Jingle;
import im.conversations.android.xmpp.model.muji.Muji;
import im.conversations.android.xmpp.model.stanza.Iq;
import im.conversations.android.xmpp.model.stanza.Presence;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.webrtc.PeerConnection;

/**
 * XEP-0272 Multiparty Jingle (Muji) in a group chat: tracks who is in a call through room
 * presence, and owns this account's call, if any.
 */
public class MujiManager extends AbstractManager {

    /** Time to let other preparing participants settle before announcing our contents. */
    private static final long PREPARING_MILLIS = 1500;

    /** If a participant that joined after us has not called us by then, the lower address calls. */
    private static final long FALLBACK_MILLIS = 5000;

    private static final ScheduledExecutorService SCHEDULER =
            Executors.newSingleThreadScheduledExecutor();

    /** Room → occupant → announced media; empty media means preparing. */
    private final Map<Jid, Map<Jid, Set<Media>>> rooms = new ConcurrentHashMap<>();

    private final XmppConnectionService service;
    private volatile MujiCall call;

    public MujiManager(final XmppConnectionService service, final XmppConnection connection) {
        super(service.getApplicationContext(), connection);
        this.service = service;
    }

    public MujiCall getCall() {
        return call;
    }

    /** Occupants of [room] currently in a call (with contents), excluding ourselves. */
    public List<Jid> participants(final Jid room) {
        final Map<Jid, Set<Media>> occupants = rooms.get(room.asBareJid());
        if (occupants == null) {
            return ImmutableList.of();
        }
        final MujiCall current = this.call;
        final ImmutableList.Builder<Jid> builder = ImmutableList.builder();
        for (final Map.Entry<Jid, Set<Media>> entry : occupants.entrySet()) {
            if (!entry.getValue().isEmpty() && (current == null || !entry.getKey().equals(current.getSelf()))) {
                builder.add(entry.getKey());
            }
        }
        return builder.build();
    }

    /** The Muji element to add to our presence in [room], if we are in a call there. */
    public Extension[] presenceExtensions(final Jid room) {
        final MujiCall current = this.call;
        if (current == null || !current.getRoom().equals(room.asBareJid())) {
            return new Extension[0];
        }
        return switch (current.getState()) {
            case PREPARING -> new Extension[] {Muji.preparing()};
            case ACTIVE -> new Extension[] {Muji.of(current.getMedia())};
            case ENDED -> new Extension[0];
        };
    }

    // ---- presence ----------------------------------------------------------------------------

    public void handlePresence(final Presence presence) {
        final Jid from = presence.getFrom();
        if (from == null || from.isBareJid()) {
            return;
        }
        final Jid room = from.asBareJid();
        final Muji muji = presence.getOnlyExtension(Muji.class);
        final boolean unavailable = presence.getType() == Presence.Type.UNAVAILABLE;
        final MujiCall current = this.call;
        final boolean self = current != null && from.equals(current.getSelf());
        final Map<Jid, Set<Media>> occupants = rooms.computeIfAbsent(room, r -> new ConcurrentHashMap<>());
        if (unavailable || muji == null) {
            final boolean wasInCall = occupants.remove(from) != null;
            if (wasInCall && current != null && current.getRoom().equals(room) && !self) {
                current.participantLeft(from);
            }
            if (wasInCall) {
                service.updateConversationUi();
            }
            return;
        }
        final Set<Media> media = muji.isPreparing() ? java.util.Collections.<Media>emptySet() : muji.getMedia();
        final Set<Media> before = occupants.put(from, media);
        if (before == null || !before.equals(media)) {
            service.updateConversationUi();
        }
        if (self || current == null || !current.getRoom().equals(room) || media.isEmpty()) {
            return;
        }
        if (current.getState() == MujiCall.State.ACTIVE && !current.hasPeer(from)) {
            // they joined after us: XEP-0272 has the newcomer call us; fall back if they do not
            SCHEDULER.schedule(
                    () -> {
                        final MujiCall still = this.call;
                        final Set<Media> now = occupants.get(from);
                        if (still == current
                                && still.getState() == MujiCall.State.ACTIVE
                                && now != null
                                && !now.isEmpty()
                                && !still.hasPeer(from)
                                && still.getSelf().toString().compareTo(from.toString()) < 0) {
                            still.initiate(from);
                        }
                    },
                    FALLBACK_MILLIS,
                    TimeUnit.MILLISECONDS);
        }
    }

    // ---- signaling ---------------------------------------------------------------------------

    /** Takes a Jingle iq that belongs to our group call; false if it is not ours. */
    public boolean process(final Iq packet) {
        final MujiCall current = this.call;
        final Jid from = packet.getFrom();
        if (current == null || from == null || !from.asBareJid().equals(current.getRoom())) {
            return false;
        }
        final Jingle jingle = packet.getExtension(Jingle.class);
        if (jingle == null) {
            return false;
        }
        current.deliver(packet, jingle);
        return true;
    }

    // ---- joining and leaving -----------------------------------------------------------------

    /** Joins the call in [conversation]'s room, starting it if nobody is in one yet. */
    public MujiCall join(final Conversation conversation, final Set<Media> media) {
        final MujiCall existing = this.call;
        if (existing != null) {
            if (existing.getRoom().equals(conversation.getAddress().asBareJid())) {
                return existing;
            }
            leave();
        }
        final var mucOptions = conversation.getMucOptions();
        if (!mucOptions.online()) {
            return null;
        }
        final Jid self = mucOptions.getSelf().getFullJid();
        final MujiCall created =
                new MujiCall(context, connection, conversation.getAddress().asBareJid(), self, media);
        this.call = created;
        final var muc = getManager(MultiUserChatManager.class);
        muc.resendPresence(conversation);
        Futures.addCallback(
                getManager(ExternalServiceDiscoveryManager.class).getIceServers(),
                new FutureCallback<>() {
                    @Override
                    public void onSuccess(final Collection<PeerConnection.IceServer> servers) {
                        start(conversation, created, servers);
                    }

                    @Override
                    public void onFailure(@NonNull final Throwable t) {
                        Log.d(Config.LOGTAG, "no ICE servers for group call", t);
                        start(conversation, created, ImmutableList.of());
                    }
                },
                MoreExecutors.directExecutor());
        return created;
    }

    private void start(
            final Conversation conversation,
            final MujiCall created,
            final Collection<PeerConnection.IceServer> servers) {
        Futures.addCallback(
                created.start(servers),
                new FutureCallback<>() {
                    @Override
                    public void onSuccess(final Void result) {
                        SCHEDULER.schedule(
                                () -> activate(conversation, created), PREPARING_MILLIS, TimeUnit.MILLISECONDS);
                    }

                    @Override
                    public void onFailure(@NonNull final Throwable t) {
                        Log.w(Config.LOGTAG, "could not start group call", t);
                        if (call == created) {
                            leave();
                        }
                    }
                },
                MoreExecutors.directExecutor());
    }

    private void activate(final Conversation conversation, final MujiCall created) {
        if (call != created || created.getState() != MujiCall.State.PREPARING) {
            return;
        }
        created.activate();
        getManager(MultiUserChatManager.class).resendPresence(conversation);
        for (final Jid participant : participants(created.getRoom())) {
            created.initiate(participant);
        }
        service.updateConversationUi();
    }

    public void leave() {
        final MujiCall current = this.call;
        if (current == null) {
            return;
        }
        this.call = null;
        current.end();
        final Conversation conversation = service.find(getAccount(), current.getRoom());
        if (conversation != null) {
            getManager(MultiUserChatManager.class).resendPresence(conversation);
        }
        service.updateConversationUi();
    }
}
