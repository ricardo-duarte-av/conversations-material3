package im.conversations.android.xmpp.model.file;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;

@XmlElement
public class File extends Extension {
    public File() {
        super(File.class);
    }

    public File setFileName(final String name) {
        this.addExtension(new Name(name));
        return this;
    }

    public File setFileSize(final Long size) {
        this.addExtension(new Size(size));
        return this;
    }

    public File setMediaType(final String mediaType) {
        if (mediaType != null) {
            this.addExtension(new MediaType(mediaType));
        }
        return this;
    }

    public void setDimensions(int width, int height) {
        this.addExtension(new Width(width));
        this.addExtension(new Height(height));
    }

    public File setLength(final long milliseconds) {
        this.addExtension(new Length(milliseconds));
        return this;
    }

    public String getFileName() {
        return content(Name.class);
    }

    public String getMediaType() {
        return content(MediaType.class);
    }

    public String getDesc() {
        return content(Desc.class);
    }

    public Long getSize() {
        return asLong(content(Size.class));
    }

    public Integer getWidth() {
        final Long value = asLong(content(Width.class));
        return value == null ? null : value.intValue();
    }

    public Integer getHeight() {
        final Long value = asLong(content(Height.class));
        return value == null ? null : value.intValue();
    }

    public Long getLength() {
        return asLong(content(Length.class));
    }

    public java.util.Collection<im.conversations.android.xmpp.model.Hash> getHashes() {
        return this.getExtensions(im.conversations.android.xmpp.model.Hash.class);
    }

    public java.util.Collection<im.conversations.android.xmpp.model.thumbs.Thumbnail> getThumbnails() {
        return this.getExtensions(im.conversations.android.xmpp.model.thumbs.Thumbnail.class);
    }

    private String content(final Class<? extends Extension> clazz) {
        final var extension = this.getExtension(clazz);
        return extension == null ? null : extension.getContent();
    }

    private static Long asLong(final String value) {
        return value == null ? null : com.google.common.primitives.Longs.tryParse(value.trim());
    }
}
