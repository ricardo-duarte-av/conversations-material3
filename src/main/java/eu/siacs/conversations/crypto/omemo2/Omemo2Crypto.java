package eu.siacs.conversations.crypto.omemo2;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.whispersystems.libsignal.InvalidKeyException;
import org.whispersystems.libsignal.ecc.Curve;
import org.whispersystems.libsignal.ecc.ECPrivateKey;
import org.whispersystems.libsignal.ecc.ECPublicKey;

/** XEP-0384 (OMEMO 2) primitives: HKDF, AES-256-CBC + truncated HMAC, X25519, Ed25519 keys. */
public final class Omemo2Crypto {

    public static final byte[] ZERO_SALT = new byte[32];
    public static final int MAC_LENGTH = 16;
    private static final BigInteger P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    private static final SecureRandom RANDOM = new SecureRandom();

    private Omemo2Crypto() {}

    public static byte[] random(final int length) {
        final byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    public static byte[] hmac(final byte[] key, final byte[]... parts) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            for (final byte[] part : parts) {
                mac.update(part);
            }
            return mac.doFinal();
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** RFC 5869 HKDF-SHA-256. */
    public static byte[] hkdf(final byte[] ikm, final byte[] salt, final String info, final int length) {
        final byte[] prk = hmac(salt == null || salt.length == 0 ? ZERO_SALT : salt, ikm);
        final byte[] infoBytes = info.getBytes(StandardCharsets.UTF_8);
        final byte[] out = new byte[length];
        byte[] previous = new byte[0];
        int offset = 0;
        for (int i = 1; offset < length; i++) {
            previous = hmac(prk, previous, infoBytes, new byte[] {(byte) i});
            final int n = Math.min(previous.length, length - offset);
            System.arraycopy(previous, 0, out, offset, n);
            offset += n;
        }
        return out;
    }

    /** encryption key (32), authentication key (32) and IV (16) derived from [key] with [info]. */
    public record Keys(byte[] encryption, byte[] authentication, byte[] iv) {
        static Keys derive(final byte[] key, final String info) {
            final byte[] material = hkdf(key, ZERO_SALT, info, 80);
            return new Keys(
                    Arrays.copyOfRange(material, 0, 32),
                    Arrays.copyOfRange(material, 32, 64),
                    Arrays.copyOfRange(material, 64, 80));
        }
    }

    public static byte[] aesCbc(final boolean encrypt, final Keys keys, final byte[] input) {
        try {
            final Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(
                    encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(keys.encryption(), "AES"),
                    new IvParameterSpec(keys.iv()));
            return cipher.doFinal(input);
        } catch (final GeneralSecurityException e) {
            throw new Omemo2Exception("AES failure", e);
        }
    }

    public static byte[] truncatedMac(final byte[] key, final byte[]... parts) {
        return Arrays.copyOf(hmac(key, parts), MAC_LENGTH);
    }

    public static boolean constantTimeEquals(final byte[] a, final byte[] b) {
        return MessageDigest.isEqual(a, b);
    }

    public static byte[] concat(final byte[]... parts) {
        int length = 0;
        for (final byte[] part : parts) {
            length += part.length;
        }
        final byte[] out = new byte[length];
        int offset = 0;
        for (final byte[] part : parts) {
            System.arraycopy(part, 0, out, offset, part.length);
            offset += part.length;
        }
        return out;
    }

    // ---- X25519 -------------------------------------------------------------------------------

    /** A libsignal public key from a raw 32 byte u-coordinate. */
    public static ECPublicKey curvePublic(final byte[] raw) {
        if (raw == null || raw.length != 32) {
            throw new Omemo2Exception("Invalid Curve25519 key length");
        }
        try {
            return Curve.decodePoint(concat(new byte[] {Curve.DJB_TYPE}, raw), 0);
        } catch (final InvalidKeyException e) {
            throw new Omemo2Exception("Invalid Curve25519 key", e);
        }
    }

    /** The raw 32 byte u-coordinate of a libsignal public key. */
    public static byte[] raw(final ECPublicKey key) {
        final byte[] serialized = key.serialize();
        return Arrays.copyOfRange(serialized, serialized.length - 32, serialized.length);
    }

    public static byte[] agreement(final ECPublicKey publicKey, final ECPrivateKey privateKey) {
        try {
            return Curve.calculateAgreement(publicKey, privateKey);
        } catch (final InvalidKeyException e) {
            throw new Omemo2Exception("X25519 failure", e);
        }
    }

    // ---- Ed25519 <-> Curve25519 ---------------------------------------------------------------

    private static BigInteger littleEndian(final byte[] bytes) {
        final byte[] big = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            big[i] = bytes[bytes.length - 1 - i];
        }
        return new BigInteger(1, big);
    }

    private static byte[] littleEndian(final BigInteger value) {
        final byte[] big = value.toByteArray();
        final byte[] out = new byte[32];
        for (int i = 0; i < 32 && i < big.length; i++) {
            out[i] = big[big.length - 1 - i];
        }
        return out;
    }

    /** Ed25519 public key (RFC 8032 encoding) to Curve25519 u-coordinate: u = (1 + y) / (1 - y). */
    public static byte[] edToCurve(final byte[] ed) {
        if (ed == null || ed.length != 32) {
            throw new Omemo2Exception("Invalid Ed25519 key length");
        }
        final byte[] copy = ed.clone();
        copy[31] &= 0x7f;
        final BigInteger y = littleEndian(copy);
        final BigInteger denominator = BigInteger.ONE.subtract(y).mod(P);
        if (denominator.signum() == 0) {
            throw new Omemo2Exception("Ed25519 key has no Curve25519 form");
        }
        return littleEndian(BigInteger.ONE.add(y).multiply(denominator.modInverse(P)).mod(P));
    }

    /** Curve25519 u-coordinate to Ed25519 public key with the given sign bit: y = (u - 1) / (u + 1). */
    public static byte[] curveToEd(final byte[] curve, final boolean negative) {
        final BigInteger u = littleEndian(curve);
        final BigInteger y = u.subtract(BigInteger.ONE).multiply(u.add(BigInteger.ONE).modInverse(P)).mod(P);
        final byte[] out = littleEndian(y);
        if (negative) {
            out[31] |= (byte) 0x80;
        }
        return out;
    }

    /**
     * Signs with a Curve25519 private key. curve25519-java stores the Ed25519 sign bit in the top
     * bit of the last byte; that bit is cleared, which leaves a plain RFC 8032 signature for the
     * key returned by {@link #edPublic}.
     */
    public static byte[] sign(final ECPrivateKey privateKey, final byte[] message) {
        try {
            final byte[] signature = Curve.calculateSignature(privateKey, message);
            signature[63] &= 0x7f;
            return signature;
        } catch (final InvalidKeyException e) {
            throw new Omemo2Exception("Signing failed", e);
        }
    }

    /** The Ed25519 form of our Curve25519 identity key, sign bit included. */
    public static byte[] edPublic(final ECPublicKey publicKey, final ECPrivateKey privateKey) {
        try {
            final byte[] probe = Curve.calculateSignature(privateKey, new byte[] {0});
            return curveToEd(raw(publicKey), (probe[63] & 0x80) != 0);
        } catch (final InvalidKeyException e) {
            throw new Omemo2Exception("Signing failed", e);
        }
    }

    public static boolean verify(final byte[] edPublicKey, final byte[] message, final byte[] signature) {
        if (edPublicKey == null || edPublicKey.length != 32 || signature == null || signature.length != 64) {
            return false;
        }
        try {
            final Ed25519Signer signer = new Ed25519Signer();
            signer.init(false, new Ed25519PublicKeyParameters(edPublicKey, 0));
            signer.update(message, 0, message.length);
            return signer.verifySignature(signature);
        } catch (final IllegalArgumentException e) {
            return false;
        }
    }
}
