package im.conversations.android.xmpp.model.omemo2;

import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;
import java.util.LinkedHashSet;
import java.util.Set;

/** XEP-0384 device list, the "current" item of urn:xmpp:omemo:2:devices. */
@XmlElement(name = "devices")
public class Devices extends Extension {

    public Devices() {
        super(Devices.class);
    }

    public Set<Integer> getDeviceIds() {
        final Set<Integer> ids = new LinkedHashSet<>();
        for (final var child : getChildren()) {
            if ("device".equals(child.getName())) {
                final var id = child.getOptionalIntAttribute("id");
                if (id.isPresent() && id.get() > 0) {
                    ids.add(id.get());
                }
            }
        }
        return ids;
    }

    public static Devices of(final Set<Integer> ids) {
        final Devices devices = new Devices();
        for (final Integer id : ids) {
            devices.addChild("device").setAttribute("id", String.valueOf(id));
        }
        return devices;
    }
}
