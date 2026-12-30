package im.conversations.android.xmpp.model.ox;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0373 public key metadata list. */
@XmlElement(name = "public-keys-list")
public class PublicKeysList extends Extension {

    public PublicKeysList() {
        super(PublicKeysList.class);
    }
}
