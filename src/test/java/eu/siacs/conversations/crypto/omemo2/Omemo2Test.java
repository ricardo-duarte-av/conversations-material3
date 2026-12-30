package eu.siacs.conversations.crypto.omemo2;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import org.bouncycastle.math.ec.rfc7748.X25519;
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.junit.Test;
import org.whispersystems.libsignal.ecc.Curve;
import org.whispersystems.libsignal.ecc.ECKeyPair;

public class Omemo2Test {

    private static byte[] utf8(final String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    public void curveEdRoundTrip() {
        for (int i = 0; i < 20; i++) {
            final ECKeyPair pair = Curve.generateKeyPair();
            final byte[] u = Omemo2Crypto.raw(pair.getPublicKey());
            assertArrayEquals(u, Omemo2Crypto.edToCurve(Omemo2Crypto.curveToEd(u, false)));
            assertArrayEquals(u, Omemo2Crypto.edToCurve(Omemo2Crypto.curveToEd(u, true)));
        }
    }

    /** Our birational map against Bouncy Castle's independent Ed25519 and X25519. */
    @Test
    public void edToCurveMatchesBouncyCastle() throws Exception {
        for (int i = 0; i < 20; i++) {
            final byte[] seed = Omemo2Crypto.random(32);
            final byte[] edPublic = new Ed25519PrivateKeyParameters(seed, 0).generatePublicKey().getEncoded();
            final byte[] scalar = Arrays.copyOf(MessageDigest.getInstance("SHA-512").digest(seed), 32);
            final byte[] xPublic = new byte[32];
            X25519.scalarMultBase(scalar, 0, xPublic, 0);
            assertArrayEquals(xPublic, Omemo2Crypto.edToCurve(edPublic));
        }
    }

    /** libsignal (XEdDSA) signatures, sign bit cleared, verify as RFC 8032 under edPublic. */
    @Test
    public void xeddsaSignaturesVerifyAsEd25519() {
        for (int i = 0; i < 20; i++) {
            final ECKeyPair pair = Curve.generateKeyPair();
            final byte[] ed = Omemo2Crypto.edPublic(pair.getPublicKey(), pair.getPrivateKey());
            final byte[] message = Omemo2Crypto.random(32);
            final byte[] signature = Omemo2Crypto.sign(pair.getPrivateKey(), message);
            assertTrue(Omemo2Crypto.verify(ed, message, signature));
            message[0] ^= 1;
            assertFalse(Omemo2Crypto.verify(ed, message, signature));
        }
    }

    @Test
    public void protobufRoundTrip() {
        final var message = new Proto.OmemoMessage(300, 7, Omemo2Crypto.random(32), Omemo2Crypto.random(48));
        final var decoded = Proto.OmemoMessage.decode(message.encode());
        assertEquals(300, decoded.n());
        assertEquals(7, decoded.pn());
        assertArrayEquals(message.dhPub(), decoded.dhPub());
        assertArrayEquals(message.ciphertext(), decoded.ciphertext());
        final var auth = new Proto.AuthenticatedMessage(Omemo2Crypto.random(16), message.encode());
        final var kex = new Proto.KeyExchange(Integer.MAX_VALUE, 1, Omemo2Crypto.random(32), Omemo2Crypto.random(32), auth);
        final var kexDecoded = Proto.KeyExchange.decode(kex.encode());
        assertEquals(Integer.MAX_VALUE, kexDecoded.pkId());
        assertArrayEquals(auth.mac(), kexDecoded.message().mac());
    }

    @Test
    public void payloadRoundTrip() {
        final byte[] envelope = utf8("<envelope xmlns='urn:xmpp:sce:1'/>");
        final var sealed = Omemo2Payload.seal(envelope);
        assertEquals(48, sealed.keyAndMac().length);
        assertArrayEquals(envelope, Omemo2Payload.open(sealed.keyAndMac(), sealed.ciphertext()));
        sealed.ciphertext()[0] ^= 1;
        try {
            Omemo2Payload.open(sealed.keyAndMac(), sealed.ciphertext());
            fail();
        } catch (final Omemo2Exception expected) {
            // tampering is detected
        }
    }

    private record Device(ECKeyPair identity, byte[] ed) {
        static Device create() {
            final ECKeyPair identity = Curve.generateKeyPair();
            return new Device(identity, Omemo2Crypto.edPublic(identity.getPublicKey(), identity.getPrivateKey()));
        }
    }

    @Test
    public void sessionConversation() {
        final Device alice = Device.create();
        final Device bob = Device.create();
        final ECKeyPair signedPreKey = Curve.generateKeyPair();
        final ECKeyPair preKey = Curve.generateKeyPair();
        final byte[] spk = Omemo2Crypto.raw(signedPreKey.getPublicKey());
        final var bundle =
                new Omemo2Session.RemoteBundle(
                        bob.ed(), 1, spk, Omemo2Crypto.sign(bob.identity().getPrivateKey(), spk), 42, Omemo2Crypto.raw(preKey.getPublicKey()));

        final Omemo2Session aliceSession = Omemo2Session.initiate(alice.identity(), alice.ed(), bundle);
        final var first = aliceSession.encrypt(utf8("one"));
        final var second = aliceSession.encrypt(utf8("two"));
        final var third = aliceSession.encrypt(utf8("three"));
        assertTrue(first.keyExchange());
        assertTrue(third.keyExchange());

        final var exchange = Proto.KeyExchange.decode(first.data());
        assertEquals(42, exchange.pkId());
        final Omemo2Session bobSession = Omemo2Session.respond(bob.identity(), bob.ed(), signedPreKey, preKey, exchange);
        assertArrayEquals(utf8("one"), bobSession.decrypt(exchange.message()));
        // out of order, the second arrives last
        assertArrayEquals(utf8("three"), bobSession.decrypt(Proto.KeyExchange.decode(third.data()).message()));
        assertArrayEquals(utf8("two"), bobSession.decrypt(Proto.KeyExchange.decode(second.data()).message()));

        // persistence keeps working state
        final Omemo2Session bobRestored = Omemo2Session.deserialize(bobSession.serialize());
        final var reply = bobRestored.encrypt(utf8("hi alice"));
        assertFalse(reply.keyExchange());
        assertArrayEquals(utf8("hi alice"), aliceSession.decrypt(Proto.AuthenticatedMessage.decode(reply.data())));
        assertTrue(aliceSession.isConfirmed());

        final var after = aliceSession.encrypt(utf8("no more kex"));
        assertFalse(after.keyExchange());
        assertArrayEquals(utf8("no more kex"), bobRestored.decrypt(Proto.AuthenticatedMessage.decode(after.data())));

        // tampering fails and leaves the session usable
        final var next = aliceSession.encrypt(utf8("intact"));
        final var parsed = Proto.AuthenticatedMessage.decode(next.data());
        final byte[] badMac = parsed.mac().clone();
        badMac[0] ^= 1;
        try {
            bobRestored.decrypt(new Proto.AuthenticatedMessage(badMac, parsed.message()));
            fail();
        } catch (final Omemo2Exception expected) {
            // rejected
        }
        assertArrayEquals(utf8("intact"), bobRestored.decrypt(parsed));
    }

    @Test
    public void rejectsForgedSignedPreKey() {
        final Device alice = Device.create();
        final Device bob = Device.create();
        final ECKeyPair signedPreKey = Curve.generateKeyPair();
        final byte[] spk = Omemo2Crypto.raw(signedPreKey.getPublicKey());
        final byte[] signature = Omemo2Crypto.sign(alice.identity().getPrivateKey(), spk);
        final var bundle = new Omemo2Session.RemoteBundle(bob.ed(), 1, spk, signature, 1, Omemo2Crypto.raw(Curve.generateKeyPair().getPublicKey()));
        try {
            Omemo2Session.initiate(alice.identity(), alice.ed(), bundle);
            fail();
        } catch (final Omemo2Exception expected) {
            // signature by the wrong key
        }
    }
}
