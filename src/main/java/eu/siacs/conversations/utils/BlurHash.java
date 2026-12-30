package eu.siacs.conversations.utils;

import android.graphics.Bitmap;
import androidx.annotation.Nullable;

/**
 * BlurHash (https://blurha.sh) encoder and decoder, used for XEP-0264 "blurhash:" thumbnails: a
 * compact DCT of the image's colours, encoded in base 83.
 */
public final class BlurHash {

    private static final String DIGITS =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz#$%*+,-.:;=?@[]^_{|}~";
    private static final int SAMPLE_SIZE = 64;

    private BlurHash() {}

    /** Encodes [bitmap] with [componentsX] × [componentsY] components (each 1–9). */
    public static String encode(final Bitmap bitmap, final int componentsX, final int componentsY) {
        final Bitmap sample = downscale(bitmap);
        final int width = sample.getWidth();
        final int height = sample.getHeight();
        final int[] pixels = new int[width * height];
        sample.getPixels(pixels, 0, width, 0, 0, width, height);
        final float[][] linear = new float[pixels.length][3];
        for (int i = 0; i < pixels.length; i++) {
            linear[i][0] = toLinear((pixels[i] >> 16) & 0xff);
            linear[i][1] = toLinear((pixels[i] >> 8) & 0xff);
            linear[i][2] = toLinear(pixels[i] & 0xff);
        }
        final float[][] factors = new float[componentsX * componentsY][3];
        for (int j = 0; j < componentsY; j++) {
            for (int i = 0; i < componentsX; i++) {
                final float normalisation = (i == 0 && j == 0) ? 1f : 2f;
                float r = 0, g = 0, b = 0;
                for (int y = 0; y < height; y++) {
                    final double cy = Math.cos(Math.PI * j * y / height);
                    for (int x = 0; x < width; x++) {
                        final float basis = (float) (Math.cos(Math.PI * i * x / width) * cy);
                        final float[] p = linear[y * width + x];
                        r += basis * p[0];
                        g += basis * p[1];
                        b += basis * p[2];
                    }
                }
                final float scale = normalisation / (width * height);
                factors[j * componentsX + i] = new float[] {r * scale, g * scale, b * scale};
            }
        }
        final StringBuilder hash = new StringBuilder();
        append(hash, (componentsX - 1) + (componentsY - 1) * 9, 1);
        final float maximum;
        if (factors.length > 1) {
            float actual = 0;
            for (int k = 1; k < factors.length; k++) {
                for (final float v : factors[k]) {
                    actual = Math.max(actual, Math.abs(v));
                }
            }
            final int quantised = (int) Math.max(0, Math.min(82, Math.floor(actual * 166 - 0.5)));
            maximum = (quantised + 1) / 166f;
            append(hash, quantised, 1);
        } else {
            maximum = 1f;
            append(hash, 0, 1);
        }
        final float[] dc = factors[0];
        append(hash, (toSrgb(dc[0]) << 16) + (toSrgb(dc[1]) << 8) + toSrgb(dc[2]), 4);
        for (int k = 1; k < factors.length; k++) {
            final float[] ac = factors[k];
            append(
                    hash,
                    quantiseAc(ac[0], maximum) * 19 * 19
                            + quantiseAc(ac[1], maximum) * 19
                            + quantiseAc(ac[2], maximum),
                    2);
        }
        return hash.toString();
    }

    /** Decodes [hash] into a [width] × [height] bitmap, or null if it is not a valid BlurHash. */
    @Nullable
    public static Bitmap decode(final String hash, final int width, final int height) {
        if (hash == null || hash.length() < 6) {
            return null;
        }
        try {
            final int sizeFlag = decode83(hash, 0, 1);
            final int componentsY = sizeFlag / 9 + 1;
            final int componentsX = sizeFlag % 9 + 1;
            if (hash.length() != 4 + 2 * componentsX * componentsY) {
                return null;
            }
            final float maximum = (decode83(hash, 1, 2) + 1) / 166f;
            final float[][] colours = new float[componentsX * componentsY][];
            final int dc = decode83(hash, 2, 6);
            colours[0] =
                    new float[] {
                        toLinear((dc >> 16) & 0xff), toLinear((dc >> 8) & 0xff), toLinear(dc & 0xff)
                    };
            for (int k = 1; k < colours.length; k++) {
                final int value = decode83(hash, 4 + k * 2, 6 + k * 2);
                colours[k] =
                        new float[] {
                            unquantiseAc(value / (19 * 19), maximum),
                            unquantiseAc((value / 19) % 19, maximum),
                            unquantiseAc(value % 19, maximum)
                        };
            }
            final int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    float r = 0, g = 0, b = 0;
                    for (int j = 0; j < componentsY; j++) {
                        final double cy = Math.cos(Math.PI * y * j / height);
                        for (int i = 0; i < componentsX; i++) {
                            final float basis = (float) (Math.cos(Math.PI * x * i / width) * cy);
                            final float[] c = colours[j * componentsX + i];
                            r += c[0] * basis;
                            g += c[1] * basis;
                            b += c[2] * basis;
                        }
                    }
                    pixels[y * width + x] =
                            0xff000000 | (toSrgb(r) << 16) | (toSrgb(g) << 8) | toSrgb(b);
                }
            }
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }

    private static Bitmap downscale(final Bitmap bitmap) {
        final int longest = Math.max(bitmap.getWidth(), bitmap.getHeight());
        if (longest <= SAMPLE_SIZE) {
            return bitmap;
        }
        final float scale = SAMPLE_SIZE / (float) longest;
        return Bitmap.createScaledBitmap(
                bitmap,
                Math.max(1, Math.round(bitmap.getWidth() * scale)),
                Math.max(1, Math.round(bitmap.getHeight() * scale)),
                true);
    }

    private static int quantiseAc(final float value, final float maximum) {
        return (int) Math.max(0, Math.min(18, Math.floor(signedPow(value / maximum, 0.5f) * 9 + 9.5)));
    }

    private static float unquantiseAc(final int quantised, final float maximum) {
        return signedPow((quantised - 9) / 9f, 2f) * maximum;
    }

    private static float signedPow(final float value, final float exponent) {
        return Math.copySign((float) Math.pow(Math.abs(value), exponent), value);
    }

    private static float toLinear(final int channel) {
        final float v = channel / 255f;
        return v <= 0.04045f ? v / 12.92f : (float) Math.pow((v + 0.055f) / 1.055f, 2.4f);
    }

    private static int toSrgb(final float linear) {
        final float v = Math.max(0f, Math.min(1f, linear));
        final double srgb = v <= 0.0031308f ? v * 12.92f : 1.055f * Math.pow(v, 1 / 2.4f) - 0.055f;
        return (int) Math.max(0, Math.min(255, Math.round(srgb * 255)));
    }

    private static void append(final StringBuilder out, final int value, final int length) {
        for (int i = 1; i <= length; i++) {
            int digit = value;
            for (int k = 0; k < length - i; k++) {
                digit /= 83;
            }
            out.append(DIGITS.charAt(digit % 83));
        }
    }

    private static int decode83(final String hash, final int start, final int end) {
        int value = 0;
        for (int i = start; i < end; i++) {
            final int digit = DIGITS.indexOf(hash.charAt(i));
            if (digit < 0) {
                throw new IllegalArgumentException("not a base83 digit");
            }
            value = value * 83 + digit;
        }
        return value;
    }
}
