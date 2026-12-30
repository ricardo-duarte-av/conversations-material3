package im.conversations.android.xmpp.model.reference;

import com.google.common.base.Strings;
import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0372 reference; Conversations uses type="mention" for @-mentions. */
@XmlElement
public class Reference extends Extension {

    public static final String TYPE_MENTION = "mention";

    public Reference() {
        super(Reference.class);
    }

    public static Reference mention(final int begin, final int end, final String uri) {
        final var reference = new Reference();
        reference.setAttribute("type", TYPE_MENTION);
        reference.setAttribute("begin", begin);
        reference.setAttribute("end", end);
        reference.setAttribute("uri", uri);
        return reference;
    }

    public String getType() {
        return Strings.nullToEmpty(this.getAttribute("type"));
    }

    public String getUri() {
        return this.getAttribute("uri");
    }

    public int getBegin() {
        return this.getOptionalIntAttribute("begin").or(-1);
    }

    public int getEnd() {
        return this.getOptionalIntAttribute("end").or(-1);
    }
}
