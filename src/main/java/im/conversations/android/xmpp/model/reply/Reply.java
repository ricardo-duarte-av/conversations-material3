package im.conversations.android.xmpp.model.reply;

import com.google.common.base.Strings;
import eu.siacs.conversations.xmpp.Jid;
import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0461 message reply: which message (by id) and whose message (by JID) this answers. */
@XmlElement
public class Reply extends Extension {

    public Reply() {
        super(Reply.class);
    }

    public Reply(final Jid to, final String id) {
        this();
        if (to != null) {
            this.setAttribute("to", to);
        }
        this.setAttribute("id", id);
    }

    public String getId() {
        return Strings.emptyToNull(this.getAttribute("id"));
    }

    public Jid getTo() {
        return Jid.Invalid.getNullForInvalid(this.getAttributeAsJid("to"));
    }
}
