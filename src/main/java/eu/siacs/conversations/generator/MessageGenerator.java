package eu.siacs.conversations.generator;

import eu.siacs.conversations.entities.Mention;
import im.conversations.android.xmpp.model.reference.Reference;
import im.conversations.android.xmpp.model.reply.Reply;
import im.conversations.android.xmpp.model.spoiler.Spoiler;

import eu.siacs.conversations.crypto.axolotl.AxolotlService;
import eu.siacs.conversations.crypto.axolotl.XmppAxolotlMessage;
import eu.siacs.conversations.entities.Account;
import eu.siacs.conversations.entities.Conversation;
import eu.siacs.conversations.entities.Conversational;
import eu.siacs.conversations.entities.Message;
import eu.siacs.conversations.services.XmppConnectionService;
import eu.siacs.conversations.xml.Namespace;
import eu.siacs.conversations.xmpp.Jid;
import im.conversations.android.xmpp.model.correction.Replace;
import im.conversations.android.xmpp.model.fallback.Body;
import im.conversations.android.xmpp.model.fallback.Fallback;
import im.conversations.android.xmpp.model.file.File;
import im.conversations.android.xmpp.model.hints.Store;
import im.conversations.android.xmpp.model.markers.Markable;
import im.conversations.android.xmpp.model.oob.OutOfBandData;
import im.conversations.android.xmpp.model.sfs.FileSharing;
import im.conversations.android.xmpp.model.sfs.Sources;
import im.conversations.android.xmpp.model.unique.OriginId;
import im.conversations.android.xmpp.model.url.UrlData;

public class MessageGenerator extends AbstractGenerator {
    private static final String OMEMO_FALLBACK_MESSAGE =
            "I sent you an OMEMO encrypted message but your client doesn’t seem to support that."
                    + " Find more information on https://conversations.im/omemo";
    private static final String PGP_FALLBACK_MESSAGE =
            "I sent you a PGP encrypted message but your client doesn’t seem to support that.";

    public MessageGenerator(XmppConnectionService service) {
        super(service);
    }

    private im.conversations.android.xmpp.model.stanza.Message preparePacket(
            final Message message) {
        Conversation conversation = (Conversation) message.getConversation();
        Account account = conversation.getAccount();
        im.conversations.android.xmpp.model.stanza.Message packet =
                new im.conversations.android.xmpp.model.stanza.Message();
        final boolean isWithSelf = conversation.getContact().isSelf();
        if (conversation.getMode() == Conversation.MODE_SINGLE) {
            packet.setTo(message.getCounterpart());
            packet.setType(im.conversations.android.xmpp.model.stanza.Message.Type.CHAT);
            if (!isWithSelf) {
                packet.addChild("request", "urn:xmpp:receipts");
            }
        } else if (message.isPrivateMessage()) {
            packet.setTo(message.getCounterpart());
            packet.setType(im.conversations.android.xmpp.model.stanza.Message.Type.CHAT);
            packet.addChild("x", "http://jabber.org/protocol/muc#user");
            packet.addChild("request", "urn:xmpp:receipts");
        } else {
            packet.setTo(message.getCounterpart().asBareJid());
            packet.setType(im.conversations.android.xmpp.model.stanza.Message.Type.GROUPCHAT);
        }
        if (conversation.isSingleOrPrivateAndNonAnonymous() && !message.isPrivateMessage()) {
            packet.addExtension(new Markable());
        }
        packet.setFrom(account.getJid());
        packet.setId(message.getUuid());
        if (conversation.getMode() == Conversational.MODE_MULTI
                && !message.isPrivateMessage()
                && !conversation.getMucOptions().stableId()) {
            packet.addExtension(new OriginId(message.getUuid()));
        }
        if (message.edited()) {
            packet.addExtension(new Replace(message.getMessageId()));
        }
        if (message.getReplyToId() != null) {
            packet.addExtension(new Reply(message.getReplyToJid(), message.getReplyToId()));
        }
        if (message.getSpoiler() != null) {
            packet.addExtension(new Spoiler(message.getSpoiler()));
        }
        return packet;
    }

    /**
     * The XEP-0428 fallback quote ("> original\n") older clients show for a XEP-0461 reply, or
     * null when the original message is unknown.
     */
    private static String replyQuote(final Message message) {
        final var id = message.getReplyToId();
        if (id == null || !(message.getConversation() instanceof Conversation conversation)) {
            return null;
        }
        Message original = conversation.findMessageWithServerMsgId(id);
        if (original == null) {
            original = conversation.findMessageWithUuidOrRemoteId(id, null, null);
        }
        if (original == null || original.isFileOrImage() || original.getBody() == null) {
            return null;
        }
        final var quote = new StringBuilder();
        for (final String line : original.getBody().split("\n")) {
            if (line.startsWith(">")) {
                continue; // don't nest earlier quotes
            }
            quote.append("> ").append(line).append('\n');
        }
        return quote.length() == 0 ? null : quote.toString();
    }

    /** XEP-0372 mention references, shifted by the length (in code points) of a prefix. */
    private static void addMentions(
            final im.conversations.android.xmpp.model.stanza.Message packet,
            final Message message,
            final int shift) {
        for (final Mention mention : message.getMentions()) {
            packet.addExtension(
                    Reference.mention(mention.begin + shift, mention.end + shift, mention.uri));
        }
    }

    public im.conversations.android.xmpp.model.stanza.Message generateAxolotlChat(
            Message message, XmppAxolotlMessage axolotlMessage) {
        im.conversations.android.xmpp.model.stanza.Message packet = preparePacket(message);
        if (axolotlMessage == null) {
            return null;
        }
        packet.setAxolotlMessage(axolotlMessage.toElement());
        packet.setBody(OMEMO_FALLBACK_MESSAGE);
        addMentions(packet, message, 0);
        packet.addExtension(new Store());
        packet.addChild("encryption", "urn:xmpp:eme:0")
                .setAttribute("name", "OMEMO")
                .setAttribute("namespace", AxolotlService.PEP_PREFIX);
        return packet;
    }

    /** XEP-0374: OpenPGP for XMPP Instant Messaging, with a plain text hint for other clients. */
    public im.conversations.android.xmpp.model.stanza.Message generateOxChat(
            final Message message, final im.conversations.android.xmpp.model.ox.OpenPgp openPgp) {
        final im.conversations.android.xmpp.model.stanza.Message packet = preparePacket(message);
        packet.addExtension(openPgp);
        packet.setBody("This message is encrypted with OpenPGP for XMPP (OX), which your client does not support.");
        packet.addExtension(new Store());
        packet.addChild("encryption", "urn:xmpp:eme:0")
                .setAttribute("name", "OpenPGP for XMPP")
                .setAttribute("namespace", Namespace.OPENPGP);
        return packet;
    }

    /** XEP-0384 OMEMO 2: the body lives in the encrypted SCE envelope only. */
    public im.conversations.android.xmpp.model.stanza.Message generateOmemo2Chat(
            final Message message, final im.conversations.android.xmpp.model.omemo2.Encrypted encrypted) {
        final im.conversations.android.xmpp.model.stanza.Message packet = preparePacket(message);
        packet.addExtension(encrypted);
        addMentions(packet, message, 0);
        packet.addExtension(new Store());
        packet.addChild("encryption", "urn:xmpp:eme:0")
                .setAttribute("name", "OMEMO 2")
                .setAttribute("namespace", Namespace.OMEMO2);
        return packet;
    }

    public im.conversations.android.xmpp.model.stanza.Message generateKeyTransportMessage(
            Jid to, XmppAxolotlMessage axolotlMessage) {
        im.conversations.android.xmpp.model.stanza.Message packet =
                new im.conversations.android.xmpp.model.stanza.Message();
        packet.setType(im.conversations.android.xmpp.model.stanza.Message.Type.CHAT);
        packet.setTo(to);
        packet.setAxolotlMessage(axolotlMessage.toElement());
        packet.addChild(new Store());
        return packet;
    }

    public im.conversations.android.xmpp.model.stanza.Message generateChat(final Message message) {
        final im.conversations.android.xmpp.model.stanza.Message packet = preparePacket(message);
        final String content;
        if (message.hasFileOnRemoteHost()) {
            final Message.FileParams fileParams = message.getFileParams();
            content = fileParams.url;
            packet.addExtension(new OutOfBandData(fileParams.url));
            final var fileSharing = packet.addExtension(new FileSharing());
            fileSharing.setDisposition(FileSharing.Disposition.INLINE);
            final var fileMetadata = fileSharing.addExtension(new File());
            final var relativeFilePath = message.getRelativeFilePath();
            final var height = fileParams.height;
            final var width = fileParams.width;
            final var mime = message.getMimeType();
            if (mime != null) {
                fileMetadata.setMediaType(mime);
            }
            if (relativeFilePath != null) {
                fileMetadata.setFileName(relativeFilePath.file().getName());
            }
            fileMetadata.setFileSize(fileParams.size);
            if (height > 0 && width > 0) {
                fileMetadata.setDimensions(width, height);
            }
            if (fileParams.runtime > 0) {
                fileMetadata.setLength(fileParams.runtime);
            }
            final var blurhash = Thumbnails.blurhash(message);
            if (blurhash != null) {
                fileMetadata.addExtension(
                        new im.conversations.android.xmpp.model.thumbs.Thumbnail(
                                "blurhash:" + android.net.Uri.encode(blurhash), null, width, height));
            }
            fileSharing.addExtension(new Sources()).addExtension(new UrlData(fileParams.url));
            packet.addExtension(new Fallback(FileSharing.class, new Body()));
        } else {
            final var quote = replyQuote(message);
            if (quote != null) {
                content = quote + message.getBody();
                final int quoteLength = quote.codePointCount(0, quote.length());
                final var range = new Body();
                range.setRange(0, quoteLength);
                packet.addExtension(new Fallback(Reply.class, range));
                addMentions(packet, message, quoteLength);
            } else {
                content = message.getBody();
                addMentions(packet, message, 0);
            }
        }
        packet.setBody(content);
        return packet;
    }

    public im.conversations.android.xmpp.model.stanza.Message generatePgpChat(Message message) {
        final im.conversations.android.xmpp.model.stanza.Message packet = preparePacket(message);
        if (message.hasFileOnRemoteHost()) {
            Message.FileParams fileParams = message.getFileParams();
            final String url = fileParams.url;
            packet.setBody(url);
            packet.addChild("x", Namespace.OOB).addChild("url").setContent(url);
        } else {
            packet.setBody(PGP_FALLBACK_MESSAGE);
            if (message.getEncryption() == Message.ENCRYPTION_DECRYPTED) {
                packet.addChild("x", "jabber:x:encrypted").setContent(message.getEncryptedBody());
            } else if (message.getEncryption() == Message.ENCRYPTION_PGP) {
                packet.addChild("x", "jabber:x:encrypted").setContent(message.getBody());
            }
            packet.addChild("encryption", "urn:xmpp:eme:0")
                    .setAttribute("namespace", "jabber:x:encrypted");
        }
        return packet;
    }
}
