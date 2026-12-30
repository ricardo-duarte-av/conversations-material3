package im.conversations.android.xmpp.model.vcard4;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0292 vCard4 (RFC 6351 xCard), published on the urn:xmpp:vcard4 PEP node. */
@XmlElement(name = "vcard")
public class VCard4 extends Extension {

    public VCard4() {
        super(VCard4.class);
    }
}
