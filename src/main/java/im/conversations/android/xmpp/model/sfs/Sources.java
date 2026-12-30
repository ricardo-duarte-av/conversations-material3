package im.conversations.android.xmpp.model.sfs;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

@XmlElement
public class Sources extends Extension {
    public Sources() {
        super(Sources.class);
    }

    /** The http(s) download locations among the sources. */
    public java.util.List<String> getUrls() {
        final var urls = new java.util.ArrayList<String>();
        for (final var url : this.getExtensions(im.conversations.android.xmpp.model.url.UrlData.class)) {
            final var target = url.getTarget();
            if (target != null) {
                urls.add(target);
            }
        }
        return urls;
    }

    /** For sources sent on their own: the id of the file sharing they belong to. */
    public String getId() {
        return this.getAttribute("id");
    }
}
