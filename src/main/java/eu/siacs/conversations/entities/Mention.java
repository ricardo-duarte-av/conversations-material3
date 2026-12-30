package eu.siacs.conversations.entities;

import android.util.Log;
import com.google.common.base.Strings;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;
import eu.siacs.conversations.Config;
import im.conversations.android.json.Services;
import java.util.Collections;
import java.util.List;

/**
 * A XEP-0372 mention reference: the [begin, end) range of the body that names someone, and the
 * xmpp: URI of whom it names (a bare JID, or room@service/nick in a group chat).
 */
public class Mention {

    public final int begin;
    public final int end;
    public final String uri;

    public Mention(final int begin, final int end, final String uri) {
        this.begin = begin;
        this.end = end;
        this.uri = uri;
    }

    public static String toString(final List<Mention> mentions) {
        return (mentions == null || mentions.isEmpty()) ? null : Services.GSON.toJson(mentions);
    }

    public static List<Mention> fromString(final String asString) {
        if (Strings.isNullOrEmpty(asString)) {
            return Collections.emptyList();
        }
        try {
            final List<Mention> list =
                    Services.GSON.fromJson(asString, new TypeToken<List<Mention>>() {}.getType());
            return list == null ? Collections.emptyList() : list;
        } catch (final IllegalArgumentException | JsonSyntaxException e) {
            Log.e(Config.LOGTAG, "could not restore mentions", e);
            return Collections.emptyList();
        }
    }
}
