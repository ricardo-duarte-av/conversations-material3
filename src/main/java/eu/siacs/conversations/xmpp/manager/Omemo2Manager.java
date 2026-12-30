package eu.siacs.conversations.xmpp.manager;

import android.content.Context;
import android.util.Log;
import com.google.common.base.Joiner;
import com.google.common.base.Splitter;
import com.google.common.base.Strings;
import com.google.common.io.BaseEncoding;
import com.google.common.primitives.Ints;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.MoreExecutors;
import eu.siacs.conversations.Config;
import eu.siacs.conversations.crypto.axolotl.FingerprintStatus;
import eu.siacs.conversations.crypto.omemo2.Omemo2Crypto;
import eu.siacs.conversations.crypto.omemo2.Omemo2Exception;
import eu.siacs.conversations.crypto.omemo2.Omemo2Payload;
import eu.siacs.conversations.crypto.omemo2.Omemo2Session;
import eu.siacs.conversations.crypto.omemo2.Proto;
import eu.siacs.conversations.entities.Conversation;
import eu.siacs.conversations.entities.Message;
import eu.siacs.conversations.utils.CryptoHelper;
import eu.siacs.conversations.xml.Element;
import eu.siacs.conversations.xml.Namespace;
import eu.siacs.conversations.xml.Tag;
import eu.siacs.conversations.xml.XmlReader;
import eu.siacs.conversations.xmpp.Jid;
import eu.siacs.conversations.xmpp.XmppConnection;
import im.conversations.android.xmpp.NodeConfiguration;
import im.conversations.android.xmpp.StreamElementWriter;
import im.conversations.android.xmpp.model.hints.Store;
import im.conversations.android.xmpp.model.omemo2.Bundle;
import im.conversations.android.xmpp.model.omemo2.Devices;
import im.conversations.android.xmpp.model.omemo2.Encrypted;
import im.conversations.android.xmpp.model.pubsub.Items;
import im.conversations.android.xmpp.model.sce.Envelope;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.whispersystems.libsignal.IdentityKey;
import org.whispersystems.libsignal.SignalProtocolAddress;
import org.whispersystems.libsignal.ecc.Curve;
import org.whispersystems.libsignal.ecc.ECKeyPair;

/**
 * XEP-0384 OMEMO 2, next to the 0.3 implementation: same device id, same identity key (published
 * in its Ed25519 form) and the same trust store, so fingerprints and trust carry over. Messages go
 * out as OMEMO 2 when every recipient announces an OMEMO 2 device list, and 0.3 otherwise.
 */
public class Omemo2Manager extends AbstractManager {

    private static final int PRE_KEY_COUNT = 100;
    private static final int PRE_KEY_MINIMUM = 75;
    private static final long FETCH_TIMEOUT_SECONDS = 15;
    private static final String CURRENT = "current";
    private static final int RPAD_MAX = 200;

    private final Map<Jid, Set<Integer>> deviceLists = new ConcurrentHashMap<>();
    private final Map<String, Omemo2Session> sessions = new ConcurrentHashMap<>();
    private volatile boolean bundlePublished = false;

    public Omemo2Manager(final Context context, final XmppConnection connection) {
        super(context, connection);
    }

    // ---- own key material -------------------------------------------------------------------

    private ECKeyPair identity() {
        final var pair = getAccount().getAxolotlService().getStore().getIdentityKeyPair();
        return new ECKeyPair(pair.getPublicKey().getPublicKey(), pair.getPrivateKey());
    }

    private byte[] identityEd() {
        final ECKeyPair identity = identity();
        return Omemo2Crypto.edPublic(identity.getPublicKey(), identity.getPrivateKey());
    }

    private int deviceId() {
        return getAccount().getAxolotlService().getOwnDeviceId();
    }

    private record SignedPreKey(int id, ECKeyPair pair, byte[] signature) {}

    private static final int SPK_LENGTH = 4 + 32 + 32 + 64;
    /** XEP-0384 recommends rotating the signed PreKey periodically; we do so weekly. */
    private static final long SPK_ROTATION_MS = TimeUnit.DAYS.toMillis(7);

    private static SignedPreKey decodeSignedPreKey(final byte[] stored) {
        if (stored == null || stored.length != SPK_LENGTH) {
            return null;
        }
        final ByteBuffer buffer = ByteBuffer.wrap(stored);
        final int id = buffer.getInt();
        final byte[] privateKey = new byte[32];
        final byte[] publicKey = new byte[32];
        final byte[] signature = new byte[64];
        buffer.get(privateKey).get(publicKey).get(signature);
        return new SignedPreKey(
                id, new ECKeyPair(Omemo2Crypto.curvePublic(publicKey), Curve.decodePrivatePoint(privateKey)), signature);
    }

    private SignedPreKey generateSignedPreKey(final int id) {
        final ECKeyPair pair = Curve.generateKeyPair();
        final byte[] publicKey = Omemo2Crypto.raw(pair.getPublicKey());
        final byte[] signature = Omemo2Crypto.sign(identity().getPrivateKey(), publicKey);
        getDatabase()
                .putOmemo2(
                        getAccount(),
                        "spk",
                        ByteBuffer.allocate(SPK_LENGTH)
                                .putInt(id)
                                .put(pair.getPrivateKey().serialize())
                                .put(publicKey)
                                .put(signature)
                                .array());
        getDatabase().putOmemo2(getAccount(), "spk-time", ByteBuffer.allocate(8).putLong(System.currentTimeMillis()).array());
        return new SignedPreKey(id, pair, signature);
    }

    /** The current signed PreKey, rotated when it is older than {@link #SPK_ROTATION_MS}. */
    private synchronized SignedPreKey signedPreKey() {
        final byte[] stored = getDatabase().getOmemo2(getAccount(), "spk");
        final SignedPreKey current = decodeSignedPreKey(stored);
        if (current == null) {
            return generateSignedPreKey(1);
        }
        final byte[] time = getDatabase().getOmemo2(getAccount(), "spk-time");
        if (time == null || time.length != 8) {
            // keys from before rotation existed: start the clock now
            getDatabase().putOmemo2(getAccount(), "spk-time", ByteBuffer.allocate(8).putLong(System.currentTimeMillis()).array());
            return current;
        }
        if (System.currentTimeMillis() - ByteBuffer.wrap(time).getLong() < SPK_ROTATION_MS) {
            return current;
        }
        // keep the previous key so key exchanges built on the old bundle still work for a while
        getDatabase().putOmemo2(getAccount(), "spk-prev", stored);
        final int next = current.id() >= Integer.MAX_VALUE - 1 ? 1 : current.id() + 1;
        Log.d(Config.LOGTAG, getAccount().getJid().asBareJid() + ": rotating OMEMO 2 signed PreKey to " + next);
        return generateSignedPreKey(next);
    }

    /** The signed PreKey with [id]: the current one or the one it replaced. */
    private synchronized SignedPreKey signedPreKey(final int id) {
        // no rotation here: a rotated key must be published first, which publish() does
        final SignedPreKey current = decodeSignedPreKey(getDatabase().getOmemo2(getAccount(), "spk"));
        if (current != null && current.id() == id) {
            return current;
        }
        final SignedPreKey previous = decodeSignedPreKey(getDatabase().getOmemo2(getAccount(), "spk-prev"));
        return previous != null && previous.id() == id ? previous : null;
    }

    private ECKeyPair preKey(final int id) {
        final byte[] stored = getDatabase().getOmemo2(getAccount(), "pk:" + id);
        if (stored == null || stored.length != 64) {
            return null;
        }
        return new ECKeyPair(
                Omemo2Crypto.curvePublic(Arrays.copyOfRange(stored, 32, 64)),
                Curve.decodePrivatePoint(Arrays.copyOfRange(stored, 0, 32)));
    }

    /** Our PreKeys, topped up to {@link #PRE_KEY_COUNT} when fewer than the minimum are left. */
    private synchronized Map<Integer, byte[]> preKeys() {
        final Map<Integer, byte[]> preKeys = new LinkedHashMap<>();
        for (final var entry : getDatabase().getOmemo2Prefixed(getAccount(), "pk:").entrySet()) {
            final Integer id = Ints.tryParse(entry.getKey().substring(3));
            if (id != null && entry.getValue() != null && entry.getValue().length == 64) {
                preKeys.put(id, Arrays.copyOfRange(entry.getValue(), 32, 64));
            }
        }
        if (preKeys.size() < PRE_KEY_MINIMUM) {
            final byte[] counter = getDatabase().getOmemo2(getAccount(), "pk-next");
            int next = counter == null ? 1 : ByteBuffer.wrap(counter).getInt();
            while (preKeys.size() < PRE_KEY_COUNT) {
                final ECKeyPair pair = Curve.generateKeyPair();
                final byte[] publicKey = Omemo2Crypto.raw(pair.getPublicKey());
                getDatabase()
                        .putOmemo2(
                                getAccount(),
                                "pk:" + next,
                                Omemo2Crypto.concat(pair.getPrivateKey().serialize(), publicKey));
                preKeys.put(next, publicKey);
                next = next >= Integer.MAX_VALUE - 1 ? 1 : next + 1;
            }
            getDatabase().putOmemo2(getAccount(), "pk-next", ByteBuffer.allocate(4).putInt(next).array());
        }
        return preKeys;
    }

    // ---- publishing -------------------------------------------------------------------------

    /** After bind: publish our bundle and make sure our device is in our OMEMO 2 device list. */
    public void publish() {
        if (!new eu.siacs.conversations.AppSettings(context).isOmemo2Enabled()) {
            withdraw();
            return;
        }
        final SignedPreKey signedPreKey;
        final Map<Integer, byte[]> preKeys;
        try {
            signedPreKey = signedPreKey();
            preKeys = preKeys();
        } catch (final RuntimeException e) {
            Log.w(Config.LOGTAG, getAccount().getJid().asBareJid() + ": could not prepare OMEMO 2 keys", e);
            return;
        }
        final Bundle bundle =
                Bundle.of(
                        identityEd(),
                        signedPreKey.id(),
                        Omemo2Crypto.raw(signedPreKey.pair().getPublicKey()),
                        signedPreKey.signature(),
                        preKeys);
        final var pubSub = getManager(PubSubManager.class);
        final Jid self = getAccount().getJid().asBareJid();
        final var bundleFuture =
                pubSub.publish(self, bundle, String.valueOf(deviceId()), Namespace.OMEMO2_BUNDLES, NodeConfiguration.OPEN_MAX_ITEMS);
        Futures.addCallback(
                bundleFuture,
                new FutureCallback<>() {
                    @Override
                    public void onSuccess(final Void result) {
                        bundlePublished = true;
                        announceDevice();
                    }

                    @Override
                    public void onFailure(final Throwable t) {
                        Log.d(Config.LOGTAG, self + ": could not publish OMEMO 2 bundle", t);
                    }
                },
                MoreExecutors.directExecutor());
    }

    private void announceDevice() {
        final Jid self = getAccount().getJid().asBareJid();
        final var fetch =
                Futures.catching(
                        getManager(PubSubManager.class).fetchItem(self, Namespace.OMEMO2_DEVICES, CURRENT, Devices.class),
                        Exception.class,
                        e -> null,
                        MoreExecutors.directExecutor());
        Futures.addCallback(
                fetch,
                new FutureCallback<>() {
                    @Override
                    public void onSuccess(final Devices devices) {
                        final Set<Integer> ids = devices == null ? new LinkedHashSet<>() : devices.getDeviceIds();
                        rememberDevices(self, ids);
                        if (!ids.contains(deviceId())) {
                            ids.add(deviceId());
                            publishDevices(ids);
                        }
                    }

                    @Override
                    public void onFailure(final Throwable t) {
                        Log.d(Config.LOGTAG, self + ": could not fetch own OMEMO 2 device list", t);
                    }
                },
                MoreExecutors.directExecutor());
    }

    /** OMEMO 2 opt-out: take our device out of our OMEMO 2 device list, so contacts use 0.3. */
    public void withdraw() {
        bundlePublished = false;
        final Jid self = getAccount().getJid().asBareJid();
        final var fetch =
                Futures.catching(
                        getManager(PubSubManager.class).fetchItem(self, Namespace.OMEMO2_DEVICES, CURRENT, Devices.class),
                        Exception.class,
                        e -> null,
                        MoreExecutors.directExecutor());
        Futures.addCallback(
                fetch,
                new FutureCallback<>() {
                    @Override
                    public void onSuccess(final Devices devices) {
                        if (devices == null) {
                            return;
                        }
                        final Set<Integer> ids = devices.getDeviceIds();
                        if (ids.remove(deviceId())) {
                            rememberDevices(self, ids);
                            publishDevices(ids);
                        }
                    }

                    @Override
                    public void onFailure(final Throwable t) {
                        Log.d(Config.LOGTAG, self + ": could not withdraw from OMEMO 2 device list", t);
                    }
                },
                MoreExecutors.directExecutor());
    }

    private void publishDevices(final Set<Integer> ids) {
        final Jid self = getAccount().getJid().asBareJid();
        Futures.addCallback(
                getManager(PubSubManager.class)
                        .publish(self, Devices.of(ids), CURRENT, Namespace.OMEMO2_DEVICES, NodeConfiguration.OPEN),
                new FutureCallback<>() {
                    @Override
                    public void onSuccess(final Void result) {
                        rememberDevices(self, ids);
                    }

                    @Override
                    public void onFailure(final Throwable t) {
                        Log.d(Config.LOGTAG, self + ": could not publish OMEMO 2 device list", t);
                    }
                },
                MoreExecutors.directExecutor());
    }

    /** PEP notification for urn:xmpp:omemo:2:devices. */
    public void handleItems(final Jid from, final Items items) {
        final Devices devices = items.getFirstItem(Devices.class);
        if (devices == null) {
            return;
        }
        final Set<Integer> ids = devices.getDeviceIds();
        final Jid address = from.asBareJid();
        rememberDevices(address, ids);
        if (address.equals(getAccount().getJid().asBareJid()) && bundlePublished && !ids.contains(deviceId())) {
            final Set<Integer> updated = new LinkedHashSet<>(ids);
            updated.add(deviceId());
            publishDevices(updated);
        }
    }

    private void rememberDevices(final Jid address, final Set<Integer> ids) {
        deviceLists.put(address, new LinkedHashSet<>(ids));
        getDatabase()
                .putOmemo2(getAccount(), "dl:" + address, Joiner.on(',').join(ids).getBytes(StandardCharsets.UTF_8));
    }

    /** The OMEMO 2 devices of [address]: cached, stored, or fetched (blocking, off the main thread). */
    private Set<Integer> devices(final Jid address) {
        final Set<Integer> cached = deviceLists.get(address);
        if (cached != null) {
            return cached;
        }
        final byte[] stored = getDatabase().getOmemo2(getAccount(), "dl:" + address);
        if (stored != null) {
            final Set<Integer> ids = new LinkedHashSet<>();
            for (final String part : Splitter.on(',').omitEmptyStrings().split(new String(stored, StandardCharsets.UTF_8))) {
                final Integer id = Ints.tryParse(part);
                if (id != null) {
                    ids.add(id);
                }
            }
            deviceLists.put(address, ids);
            return ids;
        }
        Set<Integer> ids;
        try {
            final Devices devices =
                    getManager(PubSubManager.class)
                            .fetchItem(address, Namespace.OMEMO2_DEVICES, CURRENT, Devices.class)
                            .get(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            ids = devices == null ? new LinkedHashSet<>() : devices.getDeviceIds();
        } catch (final Exception e) {
            ids = new LinkedHashSet<>();
        }
        rememberDevices(address, ids);
        return ids;
    }

    // ---- sessions and trust -----------------------------------------------------------------

    private static String sessionKey(final Jid address, final int device) {
        return "s:" + address + "/" + device;
    }

    private Omemo2Session loadSession(final Jid address, final int device) {
        final String key = sessionKey(address, device);
        final Omemo2Session cached = sessions.get(key);
        if (cached != null) {
            return cached;
        }
        final byte[] stored = getDatabase().getOmemo2(getAccount(), key);
        if (stored == null) {
            return null;
        }
        try {
            final Omemo2Session session = Omemo2Session.deserialize(stored);
            sessions.put(key, session);
            return session;
        } catch (final Omemo2Exception e) {
            Log.w(Config.LOGTAG, "dropping corrupt OMEMO 2 session with " + address + "/" + device, e);
            getDatabase().deleteOmemo2(getAccount(), key);
            return null;
        }
    }

    private void saveSession(final Jid address, final int device, final Omemo2Session session) {
        final String key = sessionKey(address, device);
        sessions.put(key, session);
        getDatabase().putOmemo2(getAccount(), key, session.serialize());
    }

    /** Records the device's identity in the shared trust store; returns its fingerprint. */
    private String registerIdentity(final Jid address, final int device, final byte[] identityEd) {
        final IdentityKey identityKey = new IdentityKey(Omemo2Crypto.curvePublic(Omemo2Crypto.edToCurve(identityEd)));
        getAccount().getAxolotlService().getStore().saveIdentity(new SignalProtocolAddress(address.toString(), device), identityKey);
        return CryptoHelper.bytesToHex(identityKey.getPublicKey().serialize());
    }

    private boolean trusted(final String fingerprint) {
        final FingerprintStatus status = getAccount().getAxolotlService().getFingerprintTrust(fingerprint);
        return status != null && status.isTrusted() && !status.isCompromised();
    }

    private Omemo2Session buildSession(final Jid address, final int device) {
        try {
            final Bundle bundle =
                    getManager(PubSubManager.class)
                            .fetchItem(address, Namespace.OMEMO2_BUNDLES, String.valueOf(device), Bundle.class)
                            .get(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (bundle == null) {
                return null;
            }
            final List<Map.Entry<Integer, byte[]>> preKeys = new ArrayList<>(bundle.getPreKeys().entrySet());
            if (preKeys.isEmpty() || bundle.getIdentityKey() == null || bundle.getSignedPreKey() == null) {
                return null;
            }
            final var preKey = preKeys.get((Omemo2Crypto.random(1)[0] & 0xff) % preKeys.size());
            final var remote =
                    new Omemo2Session.RemoteBundle(
                            bundle.getIdentityKey(),
                            bundle.getSignedPreKeyId(),
                            bundle.getSignedPreKey(),
                            bundle.getSignature(),
                            preKey.getKey(),
                            preKey.getValue());
            final Omemo2Session session = Omemo2Session.initiate(identity(), identityEd(), remote);
            registerIdentity(address, device, bundle.getIdentityKey());
            saveSession(address, device, session);
            return session;
        } catch (final Exception e) {
            Log.d(Config.LOGTAG, getAccount().getJid().asBareJid() + ": no OMEMO 2 session with " + address + "/" + device + ": " + e.getMessage());
            return null;
        }
    }

    // ---- sending ----------------------------------------------------------------------------

    private record Recipient(Jid address, int device, Omemo2Session session) {}

    /**
     * The OMEMO 2 element for [message], or null to fall back to 0.3: when a recipient has no
     * OMEMO 2 devices, or none of them is trusted. Blocks on network; call off the main thread.
     */
    public Encrypted encrypt(final Message message) {
        if (!new eu.siacs.conversations.AppSettings(context).isOmemo2Enabled()) {
            return null;
        }
        if (!(message.getConversation() instanceof Conversation conversation)) {
            return null;
        }
        final Collection<Jid> targets =
                message.isPrivateMessage()
                        ? com.google.common.collect.ImmutableList.of(message.getTrueCounterpart().asBareJid())
                        : getAccount().getAxolotlService().getCryptoTargets(conversation);
        if (targets.isEmpty()) {
            return null;
        }
        final Jid self = getAccount().getJid().asBareJid();
        final List<Recipient> recipients = new ArrayList<>();
        for (final Jid target : targets) {
            final List<Recipient> forTarget = recipients(target);
            if (forTarget.isEmpty()) {
                return null;
            }
            recipients.addAll(forTarget);
        }
        if (!targets.contains(self)) {
            recipients.addAll(recipients(self));
        }
        final String content = message.hasFileOnRemoteHost() ? message.getFileParams().url : message.getBody();
        final Envelope envelope = new Envelope();
        final Element payloadContent = envelope.addChild("content");
        payloadContent.addChild("body", Namespace.JABBER_CLIENT).setContent(content);
        envelope.addChild("rpad").setContent(padding());
        envelope.addChild("from").setAttribute("jid", self.toString());
        if (conversation.getMode() == Conversation.MODE_MULTI) {
            envelope.addChild("to").setAttribute("jid", conversation.getAddress().asBareJid().toString());
        }
        final var sealed = Omemo2Payload.seal(StreamElementWriter.asStringUnchecked(envelope).getBytes(StandardCharsets.UTF_8));
        final Encrypted encrypted = header(recipients, sealed.keyAndMac());
        encrypted.addChild("payload").setContent(BaseEncoding.base64().encode(sealed.ciphertext()));
        return encrypted;
    }

    private List<Recipient> recipients(final Jid address) {
        final List<Recipient> recipients = new ArrayList<>();
        final boolean self = address.equals(getAccount().getJid().asBareJid());
        for (final int device : devices(address)) {
            if (self && device == deviceId()) {
                continue;
            }
            Omemo2Session session = loadSession(address, device);
            if (session == null) {
                session = buildSession(address, device);
            }
            if (session == null) {
                continue;
            }
            final String fingerprint = registerIdentity(address, device, session.getRemoteIdentity());
            if (trusted(fingerprint)) {
                recipients.add(new Recipient(address, device, session));
            }
        }
        return recipients;
    }

    private Encrypted header(final List<Recipient> recipients, final byte[] keyMaterial) {
        final Encrypted encrypted = new Encrypted();
        final Element header = encrypted.addChild("header");
        header.setAttribute("sid", String.valueOf(deviceId()));
        final Map<Jid, Element> keysByJid = new LinkedHashMap<>();
        for (final Recipient recipient : recipients) {
            final var result = recipient.session().encrypt(keyMaterial);
            saveSession(recipient.address(), recipient.device(), recipient.session());
            final Element keys =
                    keysByJid.computeIfAbsent(
                            recipient.address(),
                            jid -> header.addChild("keys").setAttribute("jid", jid.toString()));
            final Element key = keys.addChild("key").setAttribute("rid", String.valueOf(recipient.device()));
            if (result.keyExchange()) {
                key.setAttribute("kex", "true");
            }
            key.setContent(BaseEncoding.base64().encode(result.data()));
        }
        return encrypted;
    }

    private static String padding() {
        final byte[] random = Omemo2Crypto.random(RPAD_MAX);
        final int length = (random[0] & 0xff) % RPAD_MAX + 1;
        return BaseEncoding.base64Url().omitPadding().encode(random).substring(0, length);
    }

    /** An empty OMEMO 2 message (32 zero bytes, no payload) to one device: completes key exchanges and heartbeats. */
    private void sendEmpty(final Jid address, final int device, final Omemo2Session session) {
        final Encrypted encrypted = header(com.google.common.collect.ImmutableList.of(new Recipient(address, device, session)), new byte[32]);
        final var packet = new im.conversations.android.xmpp.model.stanza.Message();
        packet.setType(im.conversations.android.xmpp.model.stanza.Message.Type.CHAT);
        packet.setTo(address);
        packet.addExtension(encrypted);
        packet.addExtension(new Store());
        connection.sendMessagePacket(packet);
    }

    // ---- receiving --------------------------------------------------------------------------

    /** A decrypted OMEMO 2 message: the SCE content and the sender device's fingerprint. */
    public record Decrypted(Element content, String fingerprint) {
        public String body() {
            final Element body = content == null ? null : content.findChild("body");
            return body == null ? null : body.getContent();
        }
    }

    /** Thrown when a message is not encrypted for this device. */
    public static class NotForThisDeviceException extends Exception {
        public NotForThisDeviceException() {
            super("Not encrypted for this device");
        }
    }

    /**
     * Decrypts an incoming OMEMO 2 element from [origin] (bare, real JID). Returns null for empty
     * (key transport) messages.
     */
    public synchronized Decrypted decrypt(final Encrypted encrypted, final Jid origin, final boolean catchup)
            throws NotForThisDeviceException {
        final Jid sender = origin.asBareJid();
        final Element header = encrypted.findChild("header");
        if (header == null) {
            throw new Omemo2Exception("Missing header");
        }
        final Integer senderDevice = Ints.tryParse(Strings.nullToEmpty(header.getAttribute("sid")));
        if (senderDevice == null) {
            throw new Omemo2Exception("Missing sender device");
        }
        final Jid self = getAccount().getJid().asBareJid();
        if (sender.equals(self) && senderDevice == deviceId()) {
            return null;
        }
        Element ownKey = null;
        for (final Element keys : header.getChildren()) {
            if ("keys".equals(keys.getName()) && self.toString().equals(keys.getAttribute("jid"))) {
                for (final Element key : keys.getChildren()) {
                    if ("key".equals(key.getName()) && String.valueOf(deviceId()).equals(key.getAttribute("rid"))) {
                        ownKey = key;
                    }
                }
            }
        }
        if (ownKey == null || ownKey.getContent() == null) {
            throw new NotForThisDeviceException();
        }
        final byte[] data = BaseEncoding.base64().decode(ownKey.getContent().replaceAll("\\s", ""));
        final boolean keyExchange = "true".equals(ownKey.getAttribute("kex")) || "1".equals(ownKey.getAttribute("kex"));
        Omemo2Session session = loadSession(sender, senderDevice);
        final byte[] keyMaterial;
        boolean answer = false;
        if (keyExchange) {
            final var exchange = Proto.KeyExchange.decode(data);
            if (session != null && Arrays.equals(session.getEphemeral(), exchange.ek())) {
                keyMaterial = session.decrypt(exchange.message());
            } else {
                final SignedPreKey signedPreKey = signedPreKey(exchange.spkId());
                final ECKeyPair preKey = preKey(exchange.pkId());
                if (signedPreKey == null || preKey == null) {
                    throw new Omemo2Exception("Unknown PreKey " + exchange.pkId() + " / signed PreKey " + exchange.spkId());
                }
                final Omemo2Session fresh =
                        Omemo2Session.respond(identity(), identityEd(), signedPreKey.pair(), preKey, exchange);
                keyMaterial = fresh.decrypt(exchange.message());
                session = fresh;
                if (!catchup) {
                    // XEP-0384: the PreKey is used up; publish a fresh bundle
                    getDatabase().deleteOmemo2(getAccount(), "pk:" + exchange.pkId());
                    publish();
                }
                answer = true;
            }
        } else {
            if (session == null) {
                throw new Omemo2Exception("No OMEMO 2 session with " + sender + "/" + senderDevice);
            }
            keyMaterial = session.decrypt(Proto.AuthenticatedMessage.decode(data));
        }
        saveSession(sender, senderDevice, session);
        final String fingerprint = registerIdentity(sender, senderDevice, session.getRemoteIdentity());
        if (answer || session.isHeartbeatDue()) {
            final Omemo2Session answering = session;
            try {
                sendEmpty(sender, senderDevice, answering);
            } catch (final RuntimeException e) {
                Log.d(Config.LOGTAG, "could not send OMEMO 2 heartbeat", e);
            }
        }
        final Element payload = encrypted.findChild("payload");
        if (payload == null || payload.getContent() == null) {
            return null;
        }
        final byte[] envelopeBytes =
                Omemo2Payload.open(keyMaterial, BaseEncoding.base64().decode(payload.getContent().replaceAll("\\s", "")));
        final Element envelope = parse(envelopeBytes);
        if (envelope == null || !"envelope".equals(envelope.getName())) {
            throw new Omemo2Exception("Invalid SCE envelope");
        }
        final Element from = envelope.findChild("from");
        if (from != null && from.getAttribute("jid") != null && !sender.toString().equals(Jid.of(from.getAttribute("jid")).asBareJid().toString())) {
            throw new Omemo2Exception("SCE sender mismatch");
        }
        return new Decrypted(envelope.findChild("content"), fingerprint);
    }

    private static Element parse(final byte[] xml) {
        try (final XmlReader reader = new XmlReader()) {
            reader.setInputStream(new ByteArrayInputStream(xml));
            final Tag tag = reader.readTag();
            if (tag instanceof Tag.Start start) {
                return reader.readElement(start);
            }
            return null;
        } catch (final Exception e) {
            throw new Omemo2Exception("Could not parse SCE envelope", e);
        }
    }

    private final Map<String, Encrypted> prepared = new ConcurrentHashMap<>();

    /** Holds an encrypted element until the send path picks it up for [uuid]. */
    public void putPrepared(final String uuid, final Encrypted encrypted) {
        prepared.put(uuid, encrypted);
    }

    public Encrypted takePrepared(final String uuid) {
        return prepared.remove(uuid);
    }

    /** Whether [address] announces OMEMO 2 devices (cached knowledge only, no network). */
    public boolean hasOmemo2(final Jid address) {
        final Set<Integer> ids = deviceLists.get(address.asBareJid());
        return ids != null && !ids.isEmpty();
    }
}
