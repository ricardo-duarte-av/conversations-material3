package im.conversations.android.xmpp.model.sfs;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

@XmlElement
public class FileSharing extends Extension {

    public FileSharing() {
        super(FileSharing.class);
    }

    public void setDisposition(final Disposition disposition) {
        this.setAttribute("disposition", disposition);
    }

    public enum Disposition {
        ATTACHMENT,
        INLINE
    }

    public im.conversations.android.xmpp.model.file.File getFile() {
        return this.getExtension(im.conversations.android.xmpp.model.file.File.class);
    }

    public Sources getSources() {
        return this.getExtension(Sources.class);
    }

    /** Lets sources sent later (XEP-0447 §4.2) be matched to this file. */
    public String getId() {
        return this.getAttribute("id");
    }

    public void setId(final String id) {
        this.setAttribute("id", id);
    }
}
