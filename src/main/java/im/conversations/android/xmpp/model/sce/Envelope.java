package im.conversations.android.xmpp.model.sce;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0420 Stanza Content Encryption envelope. */
@XmlElement(name = "envelope")
public class Envelope extends Extension {

    public Envelope() {
        super(Envelope.class);
    }
}
