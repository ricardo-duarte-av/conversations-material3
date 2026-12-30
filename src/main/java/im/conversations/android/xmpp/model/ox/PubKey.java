package im.conversations.android.xmpp.model.ox;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0373 public key data item. */
@XmlElement(name = "pubkey")
public class PubKey extends Extension {

    public PubKey() {
        super(PubKey.class);
    }
}
