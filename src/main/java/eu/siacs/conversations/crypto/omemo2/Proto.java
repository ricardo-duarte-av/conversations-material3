package eu.siacs.conversations.crypto.omemo2;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * The three XEP-0384 protobuf messages, hand-encoded (proto2, varint and length-delimited
 * fields only), so no protobuf runtime is needed.
 */
public final class Proto {

    private Proto() {}

    /** OMEMOMessage: n = 1, pn = 2, dh_pub = 3, ciphertext = 4 (optional). */
    public record OmemoMessage(int n, int pn, byte[] dhPub, byte[] ciphertext) {
        public byte[] encode() {
            final Writer writer = new Writer();
            writer.varint(1, n);
            writer.varint(2, pn);
            writer.bytes(3, dhPub);
            if (ciphertext != null) {
                writer.bytes(4, ciphertext);
            }
            return writer.toByteArray();
        }

        public static OmemoMessage decode(final byte[] data) {
            final Fields fields = Fields.parse(data);
            return new OmemoMessage(
                    (int) fields.requireVarint(1),
                    (int) fields.requireVarint(2),
                    fields.requireBytes(3),
                    fields.bytes.get(4));
        }
    }

    /** OMEMOAuthenticatedMessage: mac = 1, message = 2. */
    public record AuthenticatedMessage(byte[] mac, byte[] message) {
        public byte[] encode() {
            final Writer writer = new Writer();
            writer.bytes(1, mac);
            writer.bytes(2, message);
            return writer.toByteArray();
        }

        public static AuthenticatedMessage decode(final byte[] data) {
            final Fields fields = Fields.parse(data);
            return new AuthenticatedMessage(fields.requireBytes(1), fields.requireBytes(2));
        }
    }

    /** OMEMOKeyExchange: pk_id = 1, spk_id = 2, ik = 3, ek = 4, message = 5. */
    public record KeyExchange(int pkId, int spkId, byte[] ik, byte[] ek, AuthenticatedMessage message) {
        public byte[] encode() {
            final Writer writer = new Writer();
            writer.varint(1, pkId);
            writer.varint(2, spkId);
            writer.bytes(3, ik);
            writer.bytes(4, ek);
            writer.bytes(5, message.encode());
            return writer.toByteArray();
        }

        public static KeyExchange decode(final byte[] data) {
            final Fields fields = Fields.parse(data);
            return new KeyExchange(
                    (int) fields.requireVarint(1),
                    (int) fields.requireVarint(2),
                    fields.requireBytes(3),
                    fields.requireBytes(4),
                    AuthenticatedMessage.decode(fields.requireBytes(5)));
        }
    }

    private static final class Writer {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        private void raw(long value) {
            while ((value & ~0x7FL) != 0) {
                out.write((int) ((value & 0x7F) | 0x80));
                value >>>= 7;
            }
            out.write((int) value);
        }

        void varint(final int field, final long value) {
            raw((long) field << 3);
            raw(value & 0xFFFFFFFFL);
        }

        void bytes(final int field, final byte[] value) {
            raw(((long) field << 3) | 2);
            raw(value.length);
            out.write(value, 0, value.length);
        }

        byte[] toByteArray() {
            return out.toByteArray();
        }
    }

    private static final class Fields {
        final Map<Integer, Long> varints = new HashMap<>();
        final Map<Integer, byte[]> bytes = new HashMap<>();

        static Fields parse(final byte[] data) {
            if (data == null) {
                throw new Omemo2Exception("Missing protobuf data");
            }
            final Fields fields = new Fields();
            final int[] position = {0};
            while (position[0] < data.length) {
                final long key = readVarint(data, position);
                final int field = (int) (key >>> 3);
                final int type = (int) (key & 7);
                switch (type) {
                    case 0 -> fields.varints.put(field, readVarint(data, position));
                    case 2 -> {
                        final long length = readVarint(data, position);
                        if (length < 0 || position[0] + length > data.length) {
                            throw new Omemo2Exception("Truncated protobuf field");
                        }
                        final byte[] value = new byte[(int) length];
                        System.arraycopy(data, position[0], value, 0, (int) length);
                        position[0] += (int) length;
                        fields.bytes.put(field, value);
                    }
                    case 1 -> position[0] += 8;
                    case 5 -> position[0] += 4;
                    default -> throw new Omemo2Exception("Unsupported protobuf wire type " + type);
                }
            }
            if (position[0] > data.length) {
                throw new Omemo2Exception("Truncated protobuf message");
            }
            return fields;
        }

        private static long readVarint(final byte[] data, final int[] position) {
            long result = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                if (position[0] >= data.length) {
                    throw new Omemo2Exception("Truncated varint");
                }
                final byte b = data[position[0]++];
                result |= (long) (b & 0x7F) << shift;
                if ((b & 0x80) == 0) {
                    return result;
                }
            }
            throw new Omemo2Exception("Varint too long");
        }

        long requireVarint(final int field) {
            final Long value = varints.get(field);
            if (value == null) {
                throw new Omemo2Exception("Missing protobuf field " + field);
            }
            return value;
        }

        byte[] requireBytes(final int field) {
            final byte[] value = bytes.get(field);
            if (value == null) {
                throw new Omemo2Exception("Missing protobuf field " + field);
            }
            return value;
        }
    }
}
