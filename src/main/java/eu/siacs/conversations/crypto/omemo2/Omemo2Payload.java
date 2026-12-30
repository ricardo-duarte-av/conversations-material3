package eu.siacs.conversations.crypto.omemo2;

import java.util.Arrays;

/** XEP-0384 §4.4 payload encryption: the SCE envelope under a fresh 32 byte key. */
public final class Omemo2Payload {

    private static final String INFO = "OMEMO Payload";
    public static final int KEY_LENGTH = 32;

    private Omemo2Payload() {}

    /** The ciphertext for &lt;payload&gt; and the key || HMAC to encrypt for every device. */
    public record Sealed(byte[] ciphertext, byte[] keyAndMac) {}

    public static Sealed seal(final byte[] envelope) {
        final byte[] key = Omemo2Crypto.random(KEY_LENGTH);
        final var keys = Omemo2Crypto.Keys.derive(key, INFO);
        final byte[] ciphertext = Omemo2Crypto.aesCbc(true, keys, envelope);
        final byte[] mac = Omemo2Crypto.truncatedMac(keys.authentication(), ciphertext);
        return new Sealed(ciphertext, Omemo2Crypto.concat(key, mac));
    }

    public static byte[] open(final byte[] keyAndMac, final byte[] ciphertext) {
        if (keyAndMac == null || keyAndMac.length != KEY_LENGTH + Omemo2Crypto.MAC_LENGTH) {
            throw new Omemo2Exception("Invalid payload key length");
        }
        final byte[] key = Arrays.copyOfRange(keyAndMac, 0, KEY_LENGTH);
        final byte[] mac = Arrays.copyOfRange(keyAndMac, KEY_LENGTH, keyAndMac.length);
        final var keys = Omemo2Crypto.Keys.derive(key, INFO);
        if (!Omemo2Crypto.constantTimeEquals(Omemo2Crypto.truncatedMac(keys.authentication(), ciphertext), mac)) {
            throw new Omemo2Exception("Payload authentication failed");
        }
        return Omemo2Crypto.aesCbc(false, keys, ciphertext);
    }
}
