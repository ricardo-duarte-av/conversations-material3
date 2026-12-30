package eu.siacs.conversations.xmpp.manager;

import android.content.Context;
import android.util.Log;
import com.google.common.base.Strings;
import com.google.common.io.BaseEncoding;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.MoreExecutors;
import eu.siacs.conversations.Config;
import eu.siacs.conversations.crypto.omemo2.Omemo2Crypto;
import eu.siacs.conversations.crypto.ox.OxCrypto;
import eu.siacs.conversations.entities.Conversation;
import eu.siacs.conversations.entities.Message;
import eu.siacs.conversations.xml.Element;
import eu.siacs.conversations.xml.Namespace;
import eu.siacs.conversations.xml.Tag;
import eu.siacs.conversations.xml.XmlReader;
import eu.siacs.conversations.xmpp.Jid;
import eu.siacs.conversations.xmpp.XmppConnection;
import im.conversations.android.xmpp.NodeConfiguration;
import im.conversations.android.xmpp.StreamElementWriter;
import im.conversations.android.xmpp.model.ox.OpenPgp;
import im.conversations.android.xmpp.model.ox.PubKey;
import im.conversations.android.xmpp.model.ox.PublicKeysList;
import im.conversations.android.xmpp.model.ox.SecretKey;
import im.conversations.android.xmpp.model.ox.SignCrypt;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.bouncycastle.openpgp.api.OpenPGPCertificate;
import org.bouncycastle.openpgp.api.OpenPGPKey;

/**
 * XEP-0373 / XEP-0374 OpenPGP for XMPP Instant Messaging. Keys are trusted on first use and
 * pinned per contact; a changed key is refused until the user resets it.
 */
public class OxManager extends AbstractManager {

    private static final String OWN_KEY = "ox:key";
    private static final String CERT_PREFIX = "ox:cert:";
    private static final String CHANGED_PREFIX = "ox:changed:";
    private static final long FETCH_TIMEOUT_SECONDS = 15;
    private static final int RPAD_MAX = 200;

    private final Map<String, OpenPgp> prepared = new ConcurrentHashMap<>();
    private volatile OpenPGPKey key;

    public OxManager(final Context context, final XmppConnection connection) {
        super(context, connection);
    }

    // ---- own key ----------------------------------------------------------------------------

    private synchronized OpenPGPKey key() {
        if (key != null) {
            return key;
        }
        final byte[] stored = getDatabase().getOmemo2(getAccount(), OWN_KEY);
        try {
            if (stored != null) {
                key = OxCrypto.parseKey(stored);
                return key;
            }
            final OpenPGPKey fresh = OxCrypto.generate(getAccount().getJid().asBareJid().toString());
            getDatabase().putOmemo2(getAccount(), OWN_KEY, OxCrypto.encode(fresh));
            key = fresh;
            return key;
        } catch (final Exception e) {
            throw new IllegalStateException("OpenPGP key unavailable", e);
        }
    }

    /** Our OpenPGP fingerprint, creating the key if needed. */
    public String getOwnFingerprint() {
        return OxCrypto.fingerprint(OxCrypto.certificate(key()));
    }

    /** Publishes our public key and the key list (XEP-0373 §4.1). */
    public void publish() {
        final OpenPGPCertificate certificate;
        try {
            certificate = OxCrypto.certificate(key());
        } catch (final RuntimeException e) {
            Log.w(Config.LOGTAG, getAccount().getJid().asBareJid() + ": no OpenPGP key", e);
            return;
        }
        final String fingerprint = OxCrypto.fingerprint(certificate);
        final String date = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        final PubKey pubKey = new PubKey();
        pubKey.setAttribute("date", date);
        try {
            pubKey.addChild("data").setContent(BaseEncoding.base64().encode(OxCrypto.encode(certificate)));
        } catch (final Exception e) {
            Log.w(Config.LOGTAG, "could not encode OpenPGP certificate", e);
            return;
        }
        final Jid self = getAccount().getJid().asBareJid();
        final var pubSub = getManager(PubSubManager.class);
        final var keyFuture =
                pubSub.publish(self, pubKey, date, Namespace.OPENPGP_PUBLIC_KEYS + ":" + fingerprint, NodeConfiguration.OPEN);
        Futures.addCallback(
                keyFuture,
                new FutureCallback<>() {
                    @Override
                    public void onSuccess(final Void result) {
                        final PublicKeysList list = new PublicKeysList();
                        list.addChild("pubkey-metadata")
                                .setAttribute("v4-fingerprint", fingerprint)
                                .setAttribute("date", date);
                        pubSub.publish(self, list, "current", Namespace.OPENPGP_PUBLIC_KEYS, NodeConfiguration.OPEN);
                    }

                    @Override
                    public void onFailure(final Throwable t) {
                        Log.d(Config.LOGTAG, self + ": could not publish OpenPGP key", t);
                    }
                },
                MoreExecutors.directExecutor());
    }

    // ---- contacts' keys ---------------------------------------------------------------------

    /** The pinned certificate of [address], fetched and pinned on first use. Blocks on network. */
    public OpenPGPCertificate certificate(final Jid address) {
        final Jid bare = address.asBareJid();
        final byte[] pinned = getDatabase().getOmemo2(getAccount(), CERT_PREFIX + bare);
        if (pinned != null) {
            try {
                return OxCrypto.parseCertificate(pinned);
            } catch (final Exception e) {
                getDatabase().deleteOmemo2(getAccount(), CERT_PREFIX + bare);
            }
        }
        try {
            final var pubSub = getManager(PubSubManager.class);
            final PublicKeysList list =
                    pubSub.fetchMostRecentItem(bare, Namespace.OPENPGP_PUBLIC_KEYS, PublicKeysList.class)
                            .get(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (list == null) {
                return null;
            }
            String fingerprint = null;
            for (final Element metadata : list.getChildren()) {
                if ("pubkey-metadata".equals(metadata.getName())) {
                    fingerprint = metadata.getAttribute("v4-fingerprint");
                }
            }
            if (Strings.isNullOrEmpty(fingerprint)) {
                return null;
            }
            final PubKey pubKey =
                    pubSub.fetchMostRecentItem(bare, Namespace.OPENPGP_PUBLIC_KEYS + ":" + fingerprint, PubKey.class)
                            .get(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            final String data = pubKey == null ? null : pubKey.findChildContent("data");
            if (data == null) {
                return null;
            }
            final byte[] encoded = BaseEncoding.base64().decode(data.replaceAll("\\s", ""));
            final OpenPGPCertificate certificate = OxCrypto.parseCertificate(encoded);
            if (!fingerprint.equalsIgnoreCase(OxCrypto.fingerprint(certificate))) {
                Log.w(Config.LOGTAG, bare + ": OpenPGP key does not match its announced fingerprint");
                return null;
            }
            getDatabase().putOmemo2(getAccount(), CERT_PREFIX + bare, encoded);
            return certificate;
        } catch (final Exception e) {
            Log.d(Config.LOGTAG, getAccount().getJid().asBareJid() + ": no OpenPGP key for " + bare + ": " + e.getMessage());
            return null;
        }
    }

    /** The pinned fingerprint of [address], if any (no network). */
    public String pinnedFingerprint(final Jid address) {
        final byte[] pinned = getDatabase().getOmemo2(getAccount(), CERT_PREFIX + address.asBareJid());
        if (pinned == null) {
            return null;
        }
        try {
            return OxCrypto.fingerprint(OxCrypto.parseCertificate(pinned));
        } catch (final Exception e) {
            return null;
        }
    }

    /** Forgets the pinned key of [address]; the next message fetches it again. */
    public void resetPinnedKey(final Jid address) {
        getDatabase().deleteOmemo2(getAccount(), CERT_PREFIX + address.asBareJid());
        getDatabase().deleteOmemo2(getAccount(), CHANGED_PREFIX + address.asBareJid());
    }

    /** The fingerprint [address] currently announces in its public key list. Blocks on network. */
    public String announcedFingerprint(final Jid address) {
        try {
            final PublicKeysList list =
                    getManager(PubSubManager.class)
                            .fetchMostRecentItem(address.asBareJid(), Namespace.OPENPGP_PUBLIC_KEYS, PublicKeysList.class)
                            .get(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (list == null) {
                return null;
            }
            String fingerprint = null;
            for (final Element metadata : list.getChildren()) {
                if ("pubkey-metadata".equals(metadata.getName()) && metadata.getAttribute("v4-fingerprint") != null) {
                    fingerprint = metadata.getAttribute("v4-fingerprint");
                }
            }
            return fingerprint == null ? null : fingerprint.toUpperCase(java.util.Locale.ROOT);
        } catch (final Exception e) {
            return null;
        }
    }

    /**
     * Compares the pinned key of [address] with the one it announces now. A different one is
     * remembered as a key change, which the UI shows until the user accepts or dismisses it.
     * Returns the new fingerprint, or null when nothing changed. Blocks on network.
     */
    public String checkForKeyChange(final Jid address) {
        final Jid bare = address.asBareJid();
        final String pinned = pinnedFingerprint(bare);
        final String announced = announcedFingerprint(bare);
        if (pinned == null || announced == null || pinned.equalsIgnoreCase(announced)) {
            getDatabase().deleteOmemo2(getAccount(), CHANGED_PREFIX + bare);
            return null;
        }
        getDatabase().putOmemo2(getAccount(), CHANGED_PREFIX + bare, announced.getBytes(StandardCharsets.UTF_8));
        return announced;
    }

    /** The new fingerprint [address] switched to, if a key change is pending (no network). */
    public String changedFingerprint(final Jid address) {
        final byte[] changed = getDatabase().getOmemo2(getAccount(), CHANGED_PREFIX + address.asBareJid());
        return changed == null ? null : new String(changed, StandardCharsets.UTF_8);
    }

    /** Trusts the key [address] announces now in place of the pinned one. Blocks on network. */
    public String acceptNewKey(final Jid address) {
        resetPinnedKey(address);
        final OpenPGPCertificate certificate = certificate(address);
        return certificate == null ? null : OxCrypto.fingerprint(certificate);
    }

    // ---- secret key backup (XEP-0373 §5) ----------------------------------------------------

    /**
     * Encrypts our secret key with a fresh backup code and stores it in a private PEP node.
     * Returns the code the user must write down. Blocks on network.
     */
    public String createBackup() throws Exception {
        final String code = OxCrypto.newBackupCode();
        final byte[] encrypted = OxCrypto.encryptWithPassphrase(OxCrypto.encodeSecret(key()), code);
        final SecretKey secretKey = new SecretKey();
        secretKey.setContent(BaseEncoding.base64().encode(encrypted));
        getManager(PubSubManager.class)
                .publish(
                        getAccount().getJid().asBareJid(),
                        secretKey,
                        "current",
                        Namespace.OPENPGP_SECRET_KEY,
                        NodeConfiguration.WHITELIST)
                .get(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return code;
    }

    /** Whether a secret key backup exists on our server. Blocks on network. */
    public boolean hasBackup() {
        return fetchBackup() != null;
    }

    private byte[] fetchBackup() {
        try {
            final SecretKey secretKey =
                    getManager(PubSubManager.class)
                            .fetchMostRecentItem(getAccount().getJid().asBareJid(), Namespace.OPENPGP_SECRET_KEY, SecretKey.class)
                            .get(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            final String content = secretKey == null ? null : secretKey.getContent();
            return content == null ? null : BaseEncoding.base64().decode(content.replaceAll("\\s", ""));
        } catch (final Exception e) {
            return null;
        }
    }

    /**
     * Replaces our key with the one in the server backup, decrypted with [code]. Returns its
     * fingerprint. Blocks on network; throws when there is no backup or the code is wrong.
     */
    public String restoreBackup(final String code) throws Exception {
        final byte[] backup = fetchBackup();
        if (backup == null) {
            throw new IllegalStateException("No backup on the server");
        }
        final byte[] secret = OxCrypto.decryptWithPassphrase(backup, OxCrypto.normalizeBackupCode(code));
        final OpenPGPKey restored = OxCrypto.parseKey(secret);
        synchronized (this) {
            getDatabase().putOmemo2(getAccount(), OWN_KEY, OxCrypto.encode(restored));
            key = restored;
        }
        publish();
        return OxCrypto.fingerprint(OxCrypto.certificate(restored));
    }

    // ---- sending ----------------------------------------------------------------------------

    /** The &lt;openpgp/&gt; element for [message], or null when a recipient has no key. Off the main thread. */
    public OpenPgp encrypt(final Message message) {
        if (!(message.getConversation() instanceof Conversation conversation)) {
            return null;
        }
        final List<Jid> recipients = new ArrayList<>();
        if (conversation.getMode() == Conversation.MODE_MULTI) {
            recipients.addAll(conversation.getMucOptions().getMembers());
        } else {
            recipients.add(conversation.getAddress().asBareJid());
        }
        final List<OpenPGPCertificate> certificates = new ArrayList<>();
        for (final Jid recipient : recipients) {
            final OpenPGPCertificate certificate = certificate(recipient);
            if (certificate == null) {
                return null;
            }
            certificates.add(certificate);
        }
        final String content = message.hasFileOnRemoteHost() ? message.getFileParams().url : message.getBody();
        final SignCrypt signCrypt = new SignCrypt();
        for (final Jid recipient : recipients) {
            signCrypt.addChild("to").setAttribute("jid", recipient.toString());
        }
        signCrypt.addChild("time").setAttribute("stamp", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        signCrypt.addChild("rpad").setContent(padding());
        signCrypt.addChild("payload").addChild("body", Namespace.JABBER_CLIENT).setContent(content);
        final byte[] plaintext = StreamElementWriter.asStringUnchecked(signCrypt).getBytes(StandardCharsets.UTF_8);
        final OpenPgp element = new OpenPgp();
        element.setContent(BaseEncoding.base64().encode(OxCrypto.signAndEncrypt(plaintext, key(), certificates)));
        return element;
    }

    public void putPrepared(final String uuid, final OpenPgp element) {
        prepared.put(uuid, element);
    }

    public OpenPgp takePrepared(final String uuid) {
        return prepared.remove(uuid);
    }

    private static String padding() {
        final byte[] random = Omemo2Crypto.random(RPAD_MAX);
        final int length = (random[0] & 0xff) % RPAD_MAX + 1;
        return BaseEncoding.base64Url().omitPadding().encode(random).substring(0, length);
    }

    // ---- receiving --------------------------------------------------------------------------

    /** A decrypted XEP-0374 message. */
    public record Decrypted(String body, String fingerprint, boolean verified) {}

    /** Decrypts and verifies an incoming &lt;openpgp/&gt; from [sender]. Blocks on network for unknown keys. */
    public Decrypted decrypt(final OpenPgp element, final Jid sender) {
        final String content = element.getContent();
        if (content == null) {
            throw new IllegalArgumentException("Empty openpgp element");
        }
        final Jid bare = sender.asBareJid();
        final boolean self = bare.equals(getAccount().getJid().asBareJid());
        final OpenPGPCertificate senderCertificate = self ? OxCrypto.certificate(key()) : certificate(bare);
        final List<OpenPGPCertificate> senders = new ArrayList<>();
        if (senderCertificate != null) {
            senders.add(senderCertificate);
        }
        final var opened =
                OxCrypto.decryptAndVerify(BaseEncoding.base64().decode(content.replaceAll("\\s", "")), key(), senders);
        if (!self && senderCertificate != null && !opened.getVerified()) {
            // signed by a key we have not pinned: the contact may have switched keys
            checkForKeyChange(bare);
        }
        final Element signCrypt = parse(opened.getPlaintext());
        if (signCrypt == null || !"signcrypt".equals(signCrypt.getName())) {
            throw new IllegalArgumentException("Not a signcrypt element");
        }
        final Element payload = signCrypt.findChild("payload");
        final Element body = payload == null ? null : payload.findChild("body");
        return new Decrypted(
                body == null ? null : body.getContent(),
                senderCertificate == null ? null : OxCrypto.fingerprint(senderCertificate),
                opened.getVerified());
    }

    private static Element parse(final byte[] xml) {
        try (final XmlReader reader = new XmlReader()) {
            reader.setInputStream(new ByteArrayInputStream(xml));
            final Tag tag = reader.readTag();
            return tag instanceof Tag.Start start ? reader.readElement(start) : null;
        } catch (final Exception e) {
            throw new IllegalArgumentException("Could not parse signcrypt", e);
        }
    }
}
