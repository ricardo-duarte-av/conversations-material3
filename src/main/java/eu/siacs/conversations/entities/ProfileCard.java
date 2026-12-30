package eu.siacs.conversations.entities;

import com.google.common.base.Strings;
import eu.siacs.conversations.xml.Element;
import eu.siacs.conversations.xml.Namespace;
import im.conversations.android.xmpp.model.vcard.VCard;
import im.conversations.android.xmpp.model.vcard4.VCard4;

/**
 * The editable profile fields, read from and written to both XEP-0054 vCard-temp and XEP-0292
 * vCard4. The photo is not part of it: avatars go through XEP-0084 / XEP-0153.
 */
public class ProfileCard {

    public String fullName;
    public String nickname;
    public String organisation;
    public String title;
    public String email;
    public String phone;
    public String url;
    public String note;
    public String birthday;

    public boolean isEmpty() {
        for (final String value :
                new String[] {fullName, nickname, organisation, title, email, phone, url, note, birthday}) {
            if (!Strings.isNullOrEmpty(value)) {
                return false;
            }
        }
        return true;
    }

    /** Fills empty fields of this card from [other]. */
    public ProfileCard mergeMissing(final ProfileCard other) {
        if (other == null) {
            return this;
        }
        fullName = first(fullName, other.fullName);
        nickname = first(nickname, other.nickname);
        organisation = first(organisation, other.organisation);
        title = first(title, other.title);
        email = first(email, other.email);
        phone = first(phone, other.phone);
        url = first(url, other.url);
        note = first(note, other.note);
        birthday = first(birthday, other.birthday);
        return this;
    }

    // ---- vCard-temp (XEP-0054) ------------------------------------------------------------------

    public static ProfileCard fromVCardTemp(final VCard vCard) {
        final var card = new ProfileCard();
        if (vCard == null) {
            return card;
        }
        card.fullName = text(vCard.findChild("FN"));
        card.nickname = text(vCard.findChild("NICKNAME"));
        final var org = vCard.findChild("ORG");
        card.organisation = org == null ? null : text(org.findChild("ORGNAME"));
        card.title = text(vCard.findChild("TITLE"));
        final var email = vCard.findChild("EMAIL");
        card.email = email == null ? null : text(email.findChild("USERID"));
        final var tel = vCard.findChild("TEL");
        card.phone = tel == null ? null : text(tel.findChild("NUMBER"));
        card.url = text(vCard.findChild("URL"));
        card.note = text(vCard.findChild("DESC"));
        card.birthday = text(vCard.findChild("BDAY"));
        return card;
    }

    /** Writes the fields into an existing vCard-temp, keeping everything else (e.g. PHOTO). */
    public void applyTo(final VCard vCard) {
        replace(vCard, "FN", fullName);
        replace(vCard, "NICKNAME", nickname);
        replaceNested(vCard, "ORG", "ORGNAME", organisation);
        replace(vCard, "TITLE", title);
        replaceNested(vCard, "EMAIL", "USERID", email);
        replaceNested(vCard, "TEL", "NUMBER", phone);
        replace(vCard, "URL", url);
        replace(vCard, "DESC", note);
        replace(vCard, "BDAY", birthday);
    }

    // ---- vCard4 (XEP-0292) ----------------------------------------------------------------------

    public static ProfileCard fromVCard4(final VCard4 vCard) {
        final var card = new ProfileCard();
        if (vCard == null) {
            return card;
        }
        card.fullName = value(vCard, "fn", "text");
        card.nickname = value(vCard, "nickname", "text");
        card.organisation = value(vCard, "org", "text");
        card.title = value(vCard, "title", "text");
        card.email = value(vCard, "email", "text");
        final var tel = value(vCard, "tel", "uri");
        card.phone = tel == null ? value(vCard, "tel", "text") : tel.replaceFirst("^tel:", "");
        card.url = value(vCard, "url", "uri");
        card.note = value(vCard, "note", "text");
        card.birthday = value(vCard, "bday", "date");
        return card;
    }

    public VCard4 toVCard4() {
        final var vCard = new VCard4();
        property(vCard, "fn", "text", fullName);
        property(vCard, "nickname", "text", nickname);
        property(vCard, "org", "text", organisation);
        property(vCard, "title", "text", title);
        property(vCard, "email", "text", email);
        property(vCard, "tel", "uri", Strings.isNullOrEmpty(phone) ? null : "tel:" + phone.replace(" ", ""));
        property(vCard, "url", "uri", url);
        property(vCard, "note", "text", note);
        property(vCard, "bday", "date", birthday);
        return vCard;
    }

    // ---- helpers --------------------------------------------------------------------------------

    private static String first(final String a, final String b) {
        return Strings.isNullOrEmpty(a) ? Strings.emptyToNull(b) : a;
    }

    private static String text(final Element element) {
        if (element == null) {
            return null;
        }
        return Strings.emptyToNull(Strings.nullToEmpty(element.getContent()).trim());
    }

    private static void replace(final Element parent, final String name, final String value) {
        final var existing = parent.findChild(name);
        if (existing != null) {
            parent.getChildren().remove(existing);
        }
        if (!Strings.isNullOrEmpty(value)) {
            parent.addChild(name).setContent(value);
        }
    }

    private static void replaceNested(final Element parent, final String name, final String child, final String value) {
        final var existing = parent.findChild(name);
        if (existing != null) {
            parent.getChildren().remove(existing);
        }
        if (!Strings.isNullOrEmpty(value)) {
            parent.addChild(name).addChild(child).setContent(value);
        }
    }

    private static String value(final Element vCard, final String property, final String type) {
        final var element = vCard.findChild(property, Namespace.VCARD4);
        return element == null ? null : text(element.findChild(type, Namespace.VCARD4));
    }

    private static void property(final Element vCard, final String property, final String type, final String value) {
        if (!Strings.isNullOrEmpty(value)) {
            vCard.addChild(property, Namespace.VCARD4).addChild(type, Namespace.VCARD4).setContent(value);
        }
    }
}
