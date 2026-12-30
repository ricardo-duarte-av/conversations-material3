package im.conversations.android.xmpp.model.ox;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0373 signed and encrypted content element. */
@XmlElement(name = "signcrypt")
public class SignCrypt extends Extension {

    public SignCrypt() {
        super(SignCrypt.class);
    }
}
