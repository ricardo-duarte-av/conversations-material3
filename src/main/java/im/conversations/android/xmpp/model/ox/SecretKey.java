package im.conversations.android.xmpp.model.ox;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0373 §5 secret key backup: base64 of the secret key encrypted with a backup code. */
@XmlElement(name = "secretkey")
public class SecretKey extends Extension {

    public SecretKey() {
        super(SecretKey.class);
    }
}
