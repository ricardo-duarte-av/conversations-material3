package eu.siacs.conversations.entities;

import android.util.Log;
import androidx.annotation.NonNull;
import com.google.common.base.Strings;
import com.google.gson.JsonSyntaxException;
import eu.siacs.conversations.Config;
import im.conversations.android.json.Services;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * XEP-0446 file metadata as announced by the sender (XEP-0447 stateless file sharing, or the
 * legacy XEP-0385 SIMS), with any XEP-0264 thumbnails. Everything is optional.
 */
public class FileMetadata {

    public String mediaType;
    public String name;
    public String desc;
    public Long size;
    public Integer width;
    public Integer height;
    /** Duration of audio/video in milliseconds. */
    public Long length;
    /** Hash algorithm (e.g. sha-256) to base64 value. */
    public Map<String, String> hashes = Collections.emptyMap();
    public List<Thumbnail> thumbnails = Collections.emptyList();
    /** Download URLs announced as sources. */
    public List<String> sources = Collections.emptyList();
    /** Stateless file sharing id, so sources attached later (XEP-0447 attach) can be matched. */
    public String sfsId;

    public static class Thumbnail {
        public String uri;
        public String mediaType;
        public Integer width;
        public Integer height;

        public Thumbnail(final String uri, final String mediaType, final Integer width, final Integer height) {
            this.uri = uri;
            this.mediaType = mediaType;
            this.width = width;
            this.height = height;
        }

        /** The BlurHash string, when this thumbnail is a blurhash: URI. */
        public String blurhash() {
            if (uri != null && uri.startsWith("blurhash:")) {
                return android.net.Uri.decode(uri.substring("blurhash:".length()));
            }
            return null;
        }
    }

    /** The first BlurHash among the thumbnails, if any. */
    public String blurhash() {
        if (thumbnails == null) return null;
        for (final Thumbnail t : thumbnails) {
            final String hash = t.blurhash();
            if (hash != null) return hash;
        }
        return null;
    }

    /** The first small inline (data: URI) thumbnail, if any. */
    public Thumbnail inlineThumbnail() {
        if (thumbnails == null) return null;
        for (final Thumbnail t : thumbnails) {
            if (t.uri != null && t.uri.startsWith("data:")) return t;
        }
        return null;
    }

    @NonNull
    @Override
    public String toString() {
        return Services.GSON.toJson(this);
    }

    public static FileMetadata fromString(final String asString) {
        if (Strings.isNullOrEmpty(asString)) {
            return null;
        }
        try {
            return Services.GSON.fromJson(asString, FileMetadata.class);
        } catch (final IllegalArgumentException | JsonSyntaxException e) {
            Log.e(Config.LOGTAG, "could not restore file metadata", e);
            return null;
        }
    }
}
