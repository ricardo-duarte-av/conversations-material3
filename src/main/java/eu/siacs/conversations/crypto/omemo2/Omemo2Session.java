package eu.siacs.conversations.crypto.omemo2;

import static eu.siacs.conversations.crypto.omemo2.Omemo2Crypto.agreement;
import static eu.siacs.conversations.crypto.omemo2.Omemo2Crypto.concat;
import static eu.siacs.conversations.crypto.omemo2.Omemo2Crypto.curvePublic;
import static eu.siacs.conversations.crypto.omemo2.Omemo2Crypto.raw;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import com.google.common.io.BaseEncoding;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.whispersystems.libsignal.ecc.Curve;
import org.whispersystems.libsignal.ecc.ECKeyPair;

/**
 * One XEP-0384 session with one remote device: X3DH (info "OMEMO X3DH", every exchange uses a
 * PreKey) followed by the Double Ratchet with the OMEMO 2 KDF labels.
 */
public final class Omemo2Session {

    private static final String X3DH_INFO = "OMEMO X3DH";
    private static final String ROOT_INFO = "OMEMO Root Chain";
    private static final String MESSAGE_INFO = "OMEMO Message Key Material";
    private static final byte[] X3DH_PREFIX = filled(32, (byte) 0xFF);
    private static final byte[] MESSAGE_KEY_SEED = {0x01};
    private static final byte[] CHAIN_KEY_SEED = {0x02};
    /** Skipped message keys kept per session, and skipped per message at most. */
    public static final int MAX_SKIP = 1000;
    /** Received messages without a reply after which a heartbeat is due. */
    public static final int HEARTBEAT_AFTER = 53;
    private static final int VERSION = 1;

    private byte[] rootKey;
    private ECKeyPair sendingRatchet;
    private byte[] receivingRatchet;
    private byte[] sendingChain;
    private byte[] receivingChain;
    private int sendCount;
    private int receiveCount;
    private int previousCount;
    private byte[] associatedData;
    private byte[] remoteIdentity;
    /** The X3DH ephemeral key: ours as initiator, theirs as responder. */
    private byte[] ephemeral;
    // pending key exchange header (initiator, until the peer answers)
    private boolean confirmed;
    private int preKeyId;
    private int signedPreKeyId;
    private byte[] ownIdentity;
    private int receivedSinceSend;
    private final LinkedHashMap<String, byte[]> skipped = new LinkedHashMap<>();

    private Omemo2Session() {}

    /** The remote device's identity key, Ed25519 encoded. */
    public byte[] getRemoteIdentity() {
        return remoteIdentity.clone();
    }

    public byte[] getEphemeral() {
        return ephemeral.clone();
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public boolean isHeartbeatDue() {
        return receivedSinceSend >= HEARTBEAT_AFTER;
    }

    // ---- X3DH -------------------------------------------------------------------------------

    /** The parts of a remote bundle needed to start a session. */
    public record RemoteBundle(byte[] identity, int signedPreKeyId, byte[] signedPreKey, byte[] signature, int preKeyId, byte[] preKey) {}

    /** Starts a session as initiator against [bundle] (Alice). */
    public static Omemo2Session initiate(final ECKeyPair identity, final byte[] identityEd, final RemoteBundle bundle) {
        if (!Omemo2Crypto.verify(bundle.identity(), bundle.signedPreKey(), bundle.signature())) {
            throw new Omemo2Exception("Invalid signed PreKey signature");
        }
        final var remoteIdentity = curvePublic(Omemo2Crypto.edToCurve(bundle.identity()));
        final var signedPreKey = curvePublic(bundle.signedPreKey());
        final var preKey = curvePublic(bundle.preKey());
        final ECKeyPair ephemeral = Curve.generateKeyPair();
        final byte[] secret =
                Omemo2Crypto.hkdf(
                        concat(
                                X3DH_PREFIX,
                                agreement(signedPreKey, identity.getPrivateKey()),
                                agreement(remoteIdentity, ephemeral.getPrivateKey()),
                                agreement(signedPreKey, ephemeral.getPrivateKey()),
                                agreement(preKey, ephemeral.getPrivateKey())),
                        Omemo2Crypto.ZERO_SALT,
                        X3DH_INFO,
                        32);
        final Omemo2Session session = new Omemo2Session();
        session.associatedData = concat(identityEd, bundle.identity());
        session.remoteIdentity = bundle.identity().clone();
        session.ephemeral = raw(ephemeral.getPublicKey());
        session.ownIdentity = identityEd.clone();
        session.preKeyId = bundle.preKeyId();
        session.signedPreKeyId = bundle.signedPreKeyId();
        session.confirmed = false;
        session.sendingRatchet = Curve.generateKeyPair();
        session.receivingRatchet = bundle.signedPreKey().clone();
        final byte[][] root = kdfRoot(secret, agreement(signedPreKey, session.sendingRatchet.getPrivateKey()));
        session.rootKey = root[0];
        session.sendingChain = root[1];
        return session;
    }

    /** Accepts a key exchange as responder (Bob); decrypt the contained message next. */
    public static Omemo2Session respond(
            final ECKeyPair identity,
            final byte[] identityEd,
            final ECKeyPair signedPreKey,
            final ECKeyPair preKey,
            final Proto.KeyExchange exchange) {
        final var remoteIdentity = curvePublic(Omemo2Crypto.edToCurve(exchange.ik()));
        final var ephemeral = curvePublic(exchange.ek());
        final byte[] secret =
                Omemo2Crypto.hkdf(
                        concat(
                                X3DH_PREFIX,
                                agreement(remoteIdentity, signedPreKey.getPrivateKey()),
                                agreement(ephemeral, identity.getPrivateKey()),
                                agreement(ephemeral, signedPreKey.getPrivateKey()),
                                agreement(ephemeral, preKey.getPrivateKey())),
                        Omemo2Crypto.ZERO_SALT,
                        X3DH_INFO,
                        32);
        final Omemo2Session session = new Omemo2Session();
        session.associatedData = concat(exchange.ik(), identityEd);
        session.remoteIdentity = exchange.ik().clone();
        session.ephemeral = exchange.ek().clone();
        session.ownIdentity = identityEd.clone();
        session.confirmed = true;
        session.sendingRatchet = signedPreKey;
        session.rootKey = secret;
        return session;
    }

    // ---- Double Ratchet ---------------------------------------------------------------------

    private static byte[][] kdfRoot(final byte[] rootKey, final byte[] dhOutput) {
        final byte[] out = Omemo2Crypto.hkdf(dhOutput, rootKey, ROOT_INFO, 64);
        return new byte[][] {Arrays.copyOfRange(out, 0, 32), Arrays.copyOfRange(out, 32, 64)};
    }

    /** Encrypted key material for one device, and whether it is a key exchange. */
    public record Encrypted(byte[] data, boolean keyExchange) {}

    public synchronized Encrypted encrypt(final byte[] plaintext) {
        if (sendingChain == null) {
            throw new Omemo2Exception("Session cannot send yet");
        }
        final byte[] messageKey = Omemo2Crypto.hmac(sendingChain, MESSAGE_KEY_SEED);
        sendingChain = Omemo2Crypto.hmac(sendingChain, CHAIN_KEY_SEED);
        final byte[] dhPub = raw(sendingRatchet.getPublicKey());
        final var keys = Omemo2Crypto.Keys.derive(messageKey, MESSAGE_INFO);
        final byte[] ciphertext = Omemo2Crypto.aesCbc(true, keys, plaintext);
        final byte[] message = new Proto.OmemoMessage(sendCount, previousCount, dhPub, ciphertext).encode();
        sendCount++;
        receivedSinceSend = 0;
        final byte[] mac = Omemo2Crypto.truncatedMac(keys.authentication(), associatedData, message);
        final var authenticated = new Proto.AuthenticatedMessage(mac, message);
        if (!confirmed) {
            return new Encrypted(
                    new Proto.KeyExchange(preKeyId, signedPreKeyId, ownIdentity, ephemeral, authenticated).encode(), true);
        }
        return new Encrypted(authenticated.encode(), false);
    }

    /** Decrypts an OMEMOAuthenticatedMessage; the state is left untouched if this fails. */
    public synchronized byte[] decrypt(final Proto.AuthenticatedMessage authenticated) {
        final byte[] snapshot = serialize();
        try {
            final byte[] plaintext = decryptUnsafe(authenticated);
            confirmed = true;
            receivedSinceSend++;
            return plaintext;
        } catch (final RuntimeException e) {
            restore(snapshot);
            throw e instanceof Omemo2Exception ? e : new Omemo2Exception("Decryption failed", e);
        }
    }

    private byte[] decryptUnsafe(final Proto.AuthenticatedMessage authenticated) {
        final var message = Proto.OmemoMessage.decode(authenticated.message());
        final String skippedId = skippedId(message.dhPub(), message.n());
        final byte[] skippedKey = skipped.remove(skippedId);
        if (skippedKey != null) {
            return open(skippedKey, message, authenticated);
        }
        if (receivingRatchet == null || !Arrays.equals(receivingRatchet, message.dhPub())) {
            skipTo(message.pn());
            ratchet(message.dhPub());
        }
        skipTo(message.n());
        final byte[] messageKey = Omemo2Crypto.hmac(receivingChain, MESSAGE_KEY_SEED);
        receivingChain = Omemo2Crypto.hmac(receivingChain, CHAIN_KEY_SEED);
        receiveCount++;
        return open(messageKey, message, authenticated);
    }

    private byte[] open(final byte[] messageKey, final Proto.OmemoMessage message, final Proto.AuthenticatedMessage authenticated) {
        final var keys = Omemo2Crypto.Keys.derive(messageKey, MESSAGE_INFO);
        final byte[] expected = Omemo2Crypto.truncatedMac(keys.authentication(), associatedData, authenticated.message());
        if (!Omemo2Crypto.constantTimeEquals(expected, authenticated.mac())) {
            throw new Omemo2Exception("Message authentication failed");
        }
        if (message.ciphertext() == null) {
            throw new Omemo2Exception("Message has no ciphertext");
        }
        return Omemo2Crypto.aesCbc(false, keys, message.ciphertext());
    }

    private void skipTo(final int until) {
        if (receivingChain == null) {
            return;
        }
        if (until - receiveCount > MAX_SKIP) {
            throw new Omemo2Exception("Too many skipped messages");
        }
        while (receiveCount < until) {
            final byte[] messageKey = Omemo2Crypto.hmac(receivingChain, MESSAGE_KEY_SEED);
            receivingChain = Omemo2Crypto.hmac(receivingChain, CHAIN_KEY_SEED);
            skipped.put(skippedId(receivingRatchet, receiveCount), messageKey);
            receiveCount++;
            if (skipped.size() > MAX_SKIP) {
                final Iterator<String> oldest = skipped.keySet().iterator();
                oldest.next();
                oldest.remove();
            }
        }
    }

    private void ratchet(final byte[] remoteRatchet) {
        previousCount = sendCount;
        sendCount = 0;
        receiveCount = 0;
        receivingRatchet = remoteRatchet.clone();
        final var remote = curvePublic(remoteRatchet);
        byte[][] root = kdfRoot(rootKey, agreement(remote, sendingRatchet.getPrivateKey()));
        rootKey = root[0];
        receivingChain = root[1];
        sendingRatchet = Curve.generateKeyPair();
        root = kdfRoot(rootKey, agreement(remote, sendingRatchet.getPrivateKey()));
        rootKey = root[0];
        sendingChain = root[1];
    }

    private static String skippedId(final byte[] ratchet, final int n) {
        return BaseEncoding.base16().encode(ratchet) + ':' + n;
    }

    private static byte[] filled(final int length, final byte value) {
        final byte[] bytes = new byte[length];
        Arrays.fill(bytes, value);
        return bytes;
    }

    // ---- persistence ------------------------------------------------------------------------

    public synchronized byte[] serialize() {
        try {
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            final DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(VERSION);
            writeBytes(out, rootKey);
            writeBytes(out, raw(sendingRatchet.getPublicKey()));
            writeBytes(out, sendingRatchet.getPrivateKey().serialize());
            writeBytes(out, receivingRatchet);
            writeBytes(out, sendingChain);
            writeBytes(out, receivingChain);
            out.writeInt(sendCount);
            out.writeInt(receiveCount);
            out.writeInt(previousCount);
            writeBytes(out, associatedData);
            writeBytes(out, remoteIdentity);
            writeBytes(out, ephemeral);
            out.writeBoolean(confirmed);
            out.writeInt(preKeyId);
            out.writeInt(signedPreKeyId);
            writeBytes(out, ownIdentity);
            out.writeInt(receivedSinceSend);
            out.writeInt(skipped.size());
            for (final Map.Entry<String, byte[]> entry : skipped.entrySet()) {
                out.writeUTF(entry.getKey());
                writeBytes(out, entry.getValue());
            }
            out.flush();
            return bytes.toByteArray();
        } catch (final IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Omemo2Session deserialize(final byte[] data) {
        final Omemo2Session session = new Omemo2Session();
        session.restore(data);
        return session;
    }

    private void restore(final byte[] data) {
        try {
            final DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            if (in.readInt() != VERSION) {
                throw new Omemo2Exception("Unknown session version");
            }
            rootKey = readBytes(in);
            final byte[] ratchetPublic = readBytes(in);
            final byte[] ratchetPrivate = readBytes(in);
            sendingRatchet = new ECKeyPair(curvePublic(ratchetPublic), Curve.decodePrivatePoint(ratchetPrivate));
            receivingRatchet = readBytes(in);
            sendingChain = readBytes(in);
            receivingChain = readBytes(in);
            sendCount = in.readInt();
            receiveCount = in.readInt();
            previousCount = in.readInt();
            associatedData = readBytes(in);
            remoteIdentity = readBytes(in);
            ephemeral = readBytes(in);
            confirmed = in.readBoolean();
            preKeyId = in.readInt();
            signedPreKeyId = in.readInt();
            ownIdentity = readBytes(in);
            receivedSinceSend = in.readInt();
            skipped.clear();
            final int count = in.readInt();
            for (int i = 0; i < count; i++) {
                skipped.put(in.readUTF(), readBytes(in));
            }
        } catch (final IOException e) {
            throw new Omemo2Exception("Corrupt session", e);
        }
    }

    private static void writeBytes(final DataOutputStream out, final byte[] value) throws IOException {
        if (value == null) {
            out.writeInt(-1);
        } else {
            out.writeInt(value.length);
            out.write(value);
        }
    }

    private static byte[] readBytes(final DataInputStream in) throws IOException {
        final int length = in.readInt();
        if (length < 0) {
            return null;
        }
        final byte[] value = new byte[length];
        in.readFully(value);
        return value;
    }
}
