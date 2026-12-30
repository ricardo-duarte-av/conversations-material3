package im.conversations.android.xmpp.model.omemo2;

import com.google.common.io.BaseEncoding;
import im.conversations.android.annotation.XmlElement;
import im.conversations.android.xmpp.model.Extension;
import java.util.LinkedHashMap;
import java.util.Map;

/** XEP-0384 bundle, one item per device on urn:xmpp:omemo:2:bundles. */
@XmlElement(name = "bundle")
public class Bundle extends Extension {

    public Bundle() {
        super(Bundle.class);
    }

    private static byte[] decode(final String value) {
        if (value == null) {
            return null;
        }
        try {
            return BaseEncoding.base64().decode(value.replaceAll("\\s", ""));
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }

    public byte[] getIdentityKey() {
        return decode(findChildContent("ik"));
    }

    public byte[] getSignedPreKey() {
        final var spk = findChild("spk");
        return spk == null ? null : decode(spk.getContent());
    }

    public int getSignedPreKeyId() {
        final var spk = findChild("spk");
        return spk == null ? -1 : spk.getOptionalIntAttribute("id").or(-1);
    }

    public byte[] getSignature() {
        return decode(findChildContent("spks"));
    }

    public Map<Integer, byte[]> getPreKeys() {
        final Map<Integer, byte[]> preKeys = new LinkedHashMap<>();
        final var container = findChild("prekeys");
        if (container == null) {
            return preKeys;
        }
        for (final var pk : container.getChildren()) {
            final var id = pk.getOptionalIntAttribute("id");
            final byte[] key = decode(pk.getContent());
            if ("pk".equals(pk.getName()) && id.isPresent() && key != null && key.length == 32) {
                preKeys.put(id.get(), key);
            }
        }
        return preKeys;
    }

    public static Bundle of(
            final byte[] identityKey,
            final int signedPreKeyId,
            final byte[] signedPreKey,
            final byte[] signature,
            final Map<Integer, byte[]> preKeys) {
        final Bundle bundle = new Bundle();
        final var b64 = BaseEncoding.base64();
        bundle.addChild("spk").setAttribute("id", String.valueOf(signedPreKeyId)).setContent(b64.encode(signedPreKey));
        bundle.addChild("spks").setContent(b64.encode(signature));
        bundle.addChild("ik").setContent(b64.encode(identityKey));
        final var container = bundle.addChild("prekeys");
        for (final var entry : preKeys.entrySet()) {
            container.addChild("pk").setAttribute("id", String.valueOf(entry.getKey())).setContent(b64.encode(entry.getValue()));
        }
        return bundle;
    }
}
