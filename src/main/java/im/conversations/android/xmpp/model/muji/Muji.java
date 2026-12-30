package im.conversations.android.xmpp.model.muji;

import eu.siacs.conversations.xml.Element;
import eu.siacs.conversations.xml.Namespace;
import eu.siacs.conversations.xmpp.jingle.Media;
import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;
import java.util.EnumSet;
import java.util.Set;

/** XEP-0272 Muji presence payload: either preparing, or the contents a participant sends. */
@XmlElement(name = "muji")
public class Muji extends Extension {

    public Muji() {
        super(Muji.class);
    }

    public static Muji preparing() {
        final Muji muji = new Muji();
        muji.addChild("preparing");
        return muji;
    }

    public static Muji of(final Set<Media> media) {
        final Muji muji = new Muji();
        for (final Media m : media) {
            final String name = m == Media.VIDEO ? "video" : "audio";
            muji.addChild("content")
                    .setAttribute("creator", "initiator")
                    .setAttribute("name", name)
                    .addChild("description", Namespace.JINGLE_APPS_RTP)
                    .setAttribute("media", name);
        }
        return muji;
    }

    public boolean isPreparing() {
        return hasChild("preparing");
    }

    public Set<Media> getMedia() {
        final Set<Media> media = EnumSet.noneOf(Media.class);
        for (final Element content : getChildren()) {
            if (!"content".equals(content.getName())) {
                continue;
            }
            final Element description = content.findChild("description");
            final String type = description == null ? content.getAttribute("name") : description.getAttribute("media");
            if ("video".equals(type)) {
                media.add(Media.VIDEO);
            } else if ("audio".equals(type)) {
                media.add(Media.AUDIO);
            }
        }
        return media;
    }
}
