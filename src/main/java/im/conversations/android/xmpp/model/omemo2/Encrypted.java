package im.conversations.android.xmpp.model.omemo2;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0384 &lt;encrypted xmlns='urn:xmpp:omemo:2'/&gt;: a header with keys, and a payload. */
@XmlElement(name = "encrypted")
public class Encrypted extends Extension {

    public Encrypted() {
        super(Encrypted.class);
    }
}
