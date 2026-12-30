package im.conversations.android.xmpp.model.thumbs;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

/** XEP-0264 thumbnail: a URI (blurhash:, data:, http(s):, cid:) with optional type and size. */
@XmlElement
public class Thumbnail extends Extension {

    public Thumbnail() {
        super(Thumbnail.class);
    }

    public Thumbnail(final String uri, final String mediaType, final int width, final int height) {
        this();
        this.setAttribute("uri", uri);
        if (mediaType != null) {
            this.setAttribute("media-type", mediaType);
        }
        if (width > 0 && height > 0) {
            this.setAttribute("width", width);
            this.setAttribute("height", height);
        }
    }

    public String getUri() {
        return this.getAttribute("uri");
    }

    public String getMediaType() {
        return this.getAttribute("media-type");
    }

    public Integer getWidth() {
        return this.getOptionalIntAttribute("width").orNull();
    }

    public Integer getHeight() {
        return this.getOptionalIntAttribute("height").orNull();
    }
}
