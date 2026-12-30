package eu.siacs.conversations.xmpp.manager;

import android.util.Log;
import com.google.common.collect.Collections2;
import com.google.common.collect.ImmutableSet;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;
import eu.siacs.conversations.Config;
import eu.siacs.conversations.entities.Conversation;
import eu.siacs.conversations.entities.Conversational;
import im.conversations.android.xmpp.model.fallback.Body;
import im.conversations.android.xmpp.model.fallback.Fallback;
import im.conversations.android.xmpp.model.hints.Store;
import im.conversations.android.xmpp.model.occupant.OccupantId;
import eu.siacs.conversations.services.XmppConnectionService;
import eu.siacs.conversations.xmpp.Jid;
import eu.siacs.conversations.xmpp.XmppConnection;
import im.conversations.android.xmpp.model.moderation.Moderate;
import im.conversations.android.xmpp.model.retraction.Retract;
import im.conversations.android.xmpp.model.stanza.Iq;
import im.conversations.android.xmpp.model.stanza.Message;
import java.util.Collection;
import java.util.List;

public class ModerationManager extends AbstractManager {

    private final XmppConnectionService service;

    public ModerationManager(final XmppConnectionService service, final XmppConnection connection) {
        super(service.getApplicationContext(), connection);
        this.service = service;
    }

    public ListenableFuture<Void> moderate(final eu.siacs.conversations.entities.Message message) {
        final var serverMsgId = message.getServerMsgId();
        final var previous = message.getEditedServerMessageIds();
        if (!previous.isEmpty()) {
            Log.d(
                    Config.LOGTAG,
                    getAccount().getJid()
                            + ": requesting deletion of previous stanza-ids: "
                            + previous);
        }
        final var serverMsgIds =
                new ImmutableSet.Builder<String>().add(serverMsgId).addAll(previous).build();
        final var conversation = message.getConversation();
        final var address = conversation.getAddress().asBareJid();
        final var future = moderate(address, serverMsgIds);
        return Futures.transform(
                future,
                result -> {
                    if (message.getConversation() instanceof Conversation c) {
                        c.remove(message);
                        if (getDatabase().deleteMessage(message.getUuid())) {
                            Log.d(Config.LOGTAG, "deleted local copy of moderated message");
                            deleteAssociatedFile(message);
                        }
                        this.service.updateConversationUi();
                        return null;
                    } else {
                        throw new IllegalStateException("Message was not part of conversation");
                    }
                },
                MoreExecutors.directExecutor());
    }

    private ListenableFuture<List<Iq>> moderate(final Jid address, final Collection<String> ids) {
        final var futures =
                Collections2.transform(
                        ids,
                        id -> {
                            final var iq = new Iq(Iq.Type.SET);
                            iq.setTo(address);
                            final var moderate = iq.addExtension(new Moderate(id));
                            moderate.addExtension(new Retract());
                            return this.connection.sendIqPacket(iq);
                        });
        return Futures.allAsList(futures);
    }

    public void handleRetraction(final Message message) {
        final var account = getAccount();
        final var from = Jid.Invalid.getNullForInvalid(message.getFrom());
        if (from == null || from.isFullJid() || message.getType() != Message.Type.GROUPCHAT) {
            Log.d(
                    Config.LOGTAG,
                    "received retraction from "
                            + from
                            + " but retractions are only supported in MUC");
            return;
        }
        final var mucOptions = getManager(MultiUserChatManager.class).getState(from.asBareJid());
        if (mucOptions == null) {
            Log.d(
                    Config.LOGTAG,
                    account.getJid().asBareJid() + ": received retraction in MUC w/o state");
            return;
        }
        if (mucOptions.isPrivateAndNonAnonymous()) {
            Log.d(
                    Config.LOGTAG,
                    account.getJid().asBareJid()
                            + ": retractions are only supported in public channels");
            return;
        }
        final var retraction = message.getExtension(Retract.class);
        final var stanzaId = retraction == null ? null : retraction.getId();
        if (stanzaId == null) {
            Log.d(Config.LOGTAG, "retraction was missing stanza-id");
            return;
        }
        final var conversation = mucOptions.getConversation();
        final eu.siacs.conversations.entities.Message retractedMessage;
        final var inMemoryMessage = conversation.findMessageWithServerMsgId(stanzaId);
        if (inMemoryMessage != null) {
            retractedMessage = inMemoryMessage;
        } else {
            retractedMessage = getDatabase().getMessageWithServerMsgId(conversation, stanzaId);
        }
        if (retractedMessage == null) {
            Log.d(Config.LOGTAG, "received retraction for " + stanzaId + ". Message not found.");
            return;
        }
        final var moderated = retraction.getModerated();
        final var by = moderated == null ? null : moderated.getBy();
        conversation.remove(retractedMessage);
        this.service.getNotificationService().clear(retractedMessage);
        if (getDatabase().deleteMessage(retractedMessage.getUuid())) {
            Log.d(
                    Config.LOGTAG,
                    "received retraction for " + stanzaId + " in " + from + " by " + by);
            deleteAssociatedFile(retractedMessage);
        }
        this.service.updateConversationUi();
    }

    private static final String RETRACTION_FALLBACK =
            "This person attempted to retract a previous message, but it's unsupported by your"
                    + " client.";

    /**
     * XEP-0424: retracts one of our own messages for everyone. In group chats the message is
     * referenced by its stanza-id, otherwise by the id we sent it with.
     */
    public boolean retract(final eu.siacs.conversations.entities.Message message) {
        if (!(message.getConversation() instanceof Conversation conversation)
                || message.getStatus() == eu.siacs.conversations.entities.Message.STATUS_RECEIVED) {
            return false;
        }
        final boolean groupChat =
                conversation.getMode() == Conversational.MODE_MULTI && !message.isPrivateMessage();
        final String id = groupChat ? message.getServerMsgId() : message.getUuid();
        if (id == null) {
            return false;
        }
        final var packet = new Message();
        packet.setId(java.util.UUID.randomUUID().toString());
        if (groupChat) {
            packet.setTo(conversation.getAddress().asBareJid());
            packet.setType(Message.Type.GROUPCHAT);
        } else {
            packet.setTo(message.getCounterpart());
            packet.setType(Message.Type.CHAT);
        }
        final var retract = packet.addExtension(new Retract());
        retract.setAttribute("id", id);
        packet.addExtension(new Fallback(Retract.class, new Body()));
        packet.setBody(RETRACTION_FALLBACK);
        packet.addExtension(new Store());
        this.connection.sendMessagePacket(packet);
        applyRetraction(conversation, message);
        return true;
    }

    /** XEP-0424: the author of a message (or one of our other devices) retracted it. */
    public void handleUserRetraction(
            final Message packet,
            final Jid counterpart,
            final boolean outgoing,
            final MessageArchiveManager.Query query) {
        final var retract = packet.getExtension(Retract.class);
        final var id = retract == null ? null : retract.getId();
        if (id == null || counterpart == null) {
            return;
        }
        final var conversation = this.service.find(getAccount(), counterpart.asBareJid());
        if (conversation == null) {
            return;
        }
        final eu.siacs.conversations.entities.Message target;
        if (packet.getType() == Message.Type.GROUPCHAT
                && conversation.getMode() == Conversational.MODE_MULTI) {
            final var inMemory = conversation.findMessageWithServerMsgId(id);
            target = inMemory != null ? inMemory : getDatabase().getMessageWithServerMsgId(conversation, id);
            final var mucOptions = getManager(MultiUserChatManager.class).getOrCreateState(conversation);
            final var occupant = mucOptions.occupantId() ? packet.getOnlyExtension(OccupantId.class) : null;
            if (target == null
                    || occupant == null
                    || occupant.getId() == null
                    || !occupant.getId().equals(target.getOccupantId())) {
                Log.d(Config.LOGTAG, "group chat retraction for " + id + " did not pass validation");
                return;
            }
        } else {
            final var inMemory = conversation.findMessageWithUuidOrRemoteId(id, null, null);
            target = inMemory != null ? inMemory : getDatabase().getMessageWithUuidOrRemoteId(conversation, id);
            if (target == null) {
                Log.d(Config.LOGTAG, "retraction for unknown message " + id);
                return;
            }
            final boolean targetIsOurs =
                    target.getStatus() != eu.siacs.conversations.entities.Message.STATUS_RECEIVED;
            if (targetIsOurs != outgoing) {
                Log.d(Config.LOGTAG, "retraction for " + id + " was not sent by its author");
                return;
            }
        }
        applyRetraction(conversation, target);
    }

    /** Turns the message into a tombstone: no text, no file, no reactions. */
    private void applyRetraction(
            final Conversation conversation, final eu.siacs.conversations.entities.Message message) {
        message.setRetracted(true);
        message.setBody("");
        message.setReactions(java.util.Collections.emptyList());
        message.setSpoiler(null);
        message.setMentions(null);
        final boolean hadFile = message.isFileOrImage();
        final var storage = message.getRelativeFilePath();
        message.setOob(false);
        message.setType(eu.siacs.conversations.entities.Message.TYPE_TEXT);
        message.setRelativeFilePath(null);
        message.resetFileParams();
        getDatabase().updateMessage(message, true);
        if (hadFile && storage != null) {
            final var file = storage.file();
            if (getDatabase().getMessagesWithFile(file).isEmpty() && file.exists()) {
                synchronized (service.FILENAMES_TO_IGNORE_DELETION) {
                    service.FILENAMES_TO_IGNORE_DELETION.add(file.getAbsolutePath());
                }
                if (!file.delete()) {
                    Log.d(Config.LOGTAG, "could not delete file of retracted message");
                }
            }
        }
        this.service.getNotificationService().clear(message);
        this.service.updateConversationUi();
        Log.d(Config.LOGTAG, getAccount().getJid().asBareJid() + ": retracted " + message.getUuid() + " in " + conversation.getAddress());
    }

    private void deleteAssociatedFile(final eu.siacs.conversations.entities.Message message) {
        if (message.isFileOrImage()) {
            final var storageLocation = message.getRelativeFilePath();
            if (storageLocation == null) {
                return;
            }
            final var file = storageLocation.file();
            // since the retracted message has already been deleted this should come up
            // empty for files that are not used elsewhere
            final var messagesWithFile = getDatabase().getMessagesWithFile(file);
            if (messagesWithFile.isEmpty() && file.exists()) {
                synchronized (service.FILENAMES_TO_IGNORE_DELETION) {
                    service.FILENAMES_TO_IGNORE_DELETION.add(file.getAbsolutePath());
                }
                if (file.delete()) {
                    Log.d(Config.LOGTAG, "deleted associated file");
                }
            }
        }
    }
}
