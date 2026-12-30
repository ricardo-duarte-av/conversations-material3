package im.conversations.android.xmpp.model.spoiler;

import com.google.common.base.Strings;
import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0382 spoiler: the body is hidden until revealed; the content is an optional hint. */
@XmlElement
public class Spoiler extends Extension {

    public Spoiler() {
        super(Spoiler.class);
    }

    public Spoiler(final String hint) {
        this();
        if (!Strings.isNullOrEmpty(hint)) {
            this.setContent(hint);
        }
    }

    public String getHint() {
        return Strings.nullToEmpty(this.getContent()).trim();
    }
}
