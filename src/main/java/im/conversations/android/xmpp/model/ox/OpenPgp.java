package im.conversations.android.xmpp.model.ox;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0374 message element, base64 of a signed and encrypted OpenPGP message. */
@XmlElement(name = "openpgp")
public class OpenPgp extends Extension {

    public OpenPgp() {
        super(OpenPgp.class);
    }
}
