package eu.siacs.conversations.generator;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.util.Log;
import eu.siacs.conversations.Config;
import eu.siacs.conversations.entities.FileMetadata;
import eu.siacs.conversations.entities.Message;
import eu.siacs.conversations.utils.BlurHash;
import java.io.File;

/** Computes (and caches on the message) the XEP-0264 BlurHash thumbnail of an outgoing file. */
final class Thumbnails {

    private static final int COMPONENTS_LONG = 4;
    private static final int COMPONENTS_SHORT = 3;
    private static final int SAMPLE_TARGET = 64;

    private Thumbnails() {}

    static String blurhash(final Message message) {
        final var existing = message.getFileMetadata();
        if (existing != null && existing.blurhash() != null) {
            return existing.blurhash();
        }
        final var location = message.getRelativeFilePath();
        final var mime = message.getMimeType();
        if (location == null || mime == null) {
            return null;
        }
        final File file = location.file();
        if (!file.exists()) {
            return null;
        }
        Bitmap bitmap = null;
        try {
            if (mime.startsWith("image/")) {
                bitmap = sampledImage(file);
            } else if (mime.startsWith("video/")) {
                final var retriever = new MediaMetadataRetriever();
                try {
                    retriever.setDataSource(file.getAbsolutePath());
                    bitmap = retriever.getFrameAtTime();
                } finally {
                    retriever.release();
                }
            }
            if (bitmap == null) {
                return null;
            }
            final boolean landscape = bitmap.getWidth() >= bitmap.getHeight();
            final String hash =
                    BlurHash.encode(
                            bitmap,
                            landscape ? COMPONENTS_LONG : COMPONENTS_SHORT,
                            landscape ? COMPONENTS_SHORT : COMPONENTS_LONG);
            final var metadata = existing != null ? existing : new FileMetadata();
            metadata.thumbnails =
                    java.util.List.of(
                            new FileMetadata.Thumbnail(
                                    "blurhash:" + android.net.Uri.encode(hash),
                                    null,
                                    bitmap.getWidth(),
                                    bitmap.getHeight()));
            message.setFileMetadata(metadata);
            return hash;
        } catch (final RuntimeException | java.io.IOException e) {
            Log.d(Config.LOGTAG, "could not compute blurhash", e);
            return null;
        }
    }

    private static Bitmap sampledImage(final File file) {
        final var bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SAMPLE_TARGET) {
            sample *= 2;
        }
        final var options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }
}
