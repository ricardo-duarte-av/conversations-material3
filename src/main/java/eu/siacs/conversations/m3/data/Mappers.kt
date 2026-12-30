package eu.siacs.conversations.m3.data

import android.content.Context
import android.text.format.DateFormat
import eu.siacs.conversations.R
import eu.siacs.conversations.crypto.axolotl.FingerprintStatus
import eu.siacs.conversations.entities.Account
import eu.siacs.conversations.entities.Contact
import eu.siacs.conversations.entities.Conversation
import eu.siacs.conversations.entities.Conversational
import eu.siacs.conversations.entities.Message
import eu.siacs.conversations.entities.Transferable
import eu.siacs.conversations.m3.model.AccountItem
import eu.siacs.conversations.m3.model.Attachment
import eu.siacs.conversations.m3.model.AvatarKey
import eu.siacs.conversations.m3.model.ChatHeader
import eu.siacs.conversations.m3.model.GroupJoin
import eu.siacs.conversations.m3.model.JoinAction
import eu.siacs.conversations.m3.model.ReplyPreview
import eu.siacs.conversations.m3.model.ChatSummary
import eu.siacs.conversations.m3.model.ContactItem
import eu.siacs.conversations.m3.model.ContactProfile
import eu.siacs.conversations.m3.model.Delivery
import eu.siacs.conversations.m3.model.Encryption
import eu.siacs.conversations.m3.model.Fingerprint
import eu.siacs.conversations.m3.model.MessageItem
import eu.siacs.conversations.m3.model.MessageKind
import eu.siacs.conversations.m3.model.Presence
import eu.siacs.conversations.m3.model.Reaction
import eu.siacs.conversations.services.XmppConnectionService
import eu.siacs.conversations.utils.CryptoHelper
import eu.siacs.conversations.utils.MessageUtils
import eu.siacs.conversations.utils.UIHelper
import eu.siacs.conversations.xmpp.manager.ChatStateManager
import im.conversations.android.xmpp.model.state.Composing
import java.util.Calendar
import java.util.Date

private typealias Availability = im.conversations.android.xmpp.model.stanza.Presence.Availability

object Mappers {

    fun presenceOf(availability: Availability?): Presence =
        when (availability) {
            Availability.CHAT, Availability.ONLINE -> Presence.ONLINE
            Availability.AWAY, Availability.XA -> Presence.AWAY
            Availability.DND -> Presence.BUSY
            Availability.OFFLINE -> Presence.OFFLINE
            null -> Presence.NONE
        }

    fun deliveryOf(message: Message?): Delivery {
        if (message == null || message.status == Message.STATUS_RECEIVED) return Delivery.NONE
        return when (message.status) {
            Message.STATUS_UNSEND, Message.STATUS_WAITING, Message.STATUS_OFFERED -> Delivery.PENDING
            Message.STATUS_SEND -> Delivery.SENT
            Message.STATUS_SEND_RECEIVED -> Delivery.RECEIVED
            Message.STATUS_SEND_DISPLAYED -> Delivery.READ
            Message.STATUS_SEND_FAILED -> Delivery.FAILED
            else -> Delivery.NONE
        }
    }

    private fun isTyping(conversation: Conversation): Boolean =
        try {
            if (conversation.mode == Conversational.MODE_SINGLE) {
                conversation.account.xmppConnection
                    .getManager(ChatStateManager::class.java)
                    .getIncoming(conversation.address) == Composing::class.java
            } else {
                false
            }
        } catch (_: RuntimeException) {
            false
        }

    fun chatSummary(context: Context, conversation: Conversation, showAccount: Boolean): ChatSummary {
        val latest: Message? = conversation.latestMessage
        val draft = conversation.draft?.message()
        val previewText: String
        val previewIsStatus: Boolean
        if (!draft.isNullOrBlank()) {
            previewText = draft
            previewIsStatus = false
        } else if (latest != null) {
            val pair = UIHelper.getMessagePreview(context, latest)
            previewText = pair.first.toString()
            previewIsStatus = pair.second == true
        } else {
            previewText = ""
            previewIsStatus = false
        }
        val timestamp = latest?.timeSent ?: conversation.created
        val isGroup = conversation.mode == Conversational.MODE_MULTI
        // an empty conversation's latest message is a placeholder: no clock for it
        val placeholder = latest == null || (latest.body.isNullOrEmpty() && !latest.isFileOrImage && latest.type == Message.TYPE_TEXT)
        val join = if (isGroup && draft.isNullOrBlank()) groupJoin(conversation) else null
        return ChatSummary(
            uuid = conversation.uuid,
            title = conversation.name.toString(),
            preview = join?.let { context.getString(it.message) } ?: previewText,
            previewIsStatus = join != null || previewIsStatus,
            outgoing = latest != null && latest.status != Message.STATUS_RECEIVED,
            timestamp = timestamp,
            timeLabel = UIHelper.readableTimeDifference(context, timestamp),
            unread = conversation.unreadCount(),
            isGroup = isGroup,
            muted = conversation.isMuted,
            pinned = conversation.isPinnedOnTop,
            typing = isTyping(conversation),
            hasDraft = !draft.isNullOrBlank(),
            delivery = if (join != null || placeholder) Delivery.NONE else deliveryOf(latest),
            avatar = AvatarKey.OfConversation(conversation.uuid),
            avatarColor = conversation.avatarBackgroundColor,
            accountLabel = if (showAccount) conversation.account.jid.asBareJid().toString() else null,
            presence = if (isGroup) Presence.NONE else presenceOf(conversation.contact.shownStatus),
        )
    }

    fun chatList(context: Context, service: XmppConnectionService): List<ChatSummary> {
        val list = ArrayList<Conversation>()
        service.populateWithOrderedConversations(list)
        val showAccount = service.accounts.count { it.isEnabled } > 1
        return list.map { chatSummary(context, it, showAccount) }
    }

    fun chatHeader(context: Context, conversation: Conversation): ChatHeader {
        val isGroup = conversation.mode == Conversational.MODE_MULTI
        val subtitle: String? =
            if (isGroup) {
                val users = conversation.mucOptions.users.size + 1
                context.resources.getQuantityString(R.plurals.x_participants, users, users)
            } else if (isTyping(conversation)) {
                context.getString(R.string.contact_is_typing, conversation.name)
            } else {
                conversation.address.asBareJid().toString()
            }
        val encryption =
            when (conversation.nextEncryption) {
                Message.ENCRYPTION_AXOLOTL -> Encryption.OMEMO
                Message.ENCRYPTION_OX -> Encryption.OX
                Message.ENCRYPTION_PGP, Message.ENCRYPTION_DECRYPTED -> Encryption.PGP
                else -> Encryption.NONE
            }
        return ChatHeader(
            uuid = conversation.uuid,
            title = conversation.name.toString(),
            subtitle = subtitle,
            isGroup = isGroup,
            avatar = AvatarKey.OfConversation(conversation.uuid),
            avatarColor = conversation.avatarBackgroundColor,
            encryption = encryption,
            canCall = !isGroup || conversation.mucOptions.online(),
            muted = conversation.isMuted,
            pinned = conversation.isPinnedOnTop,
            draft = conversation.draft?.message().orEmpty(),
            typing = isTyping(conversation),
            accountJid = conversation.account.jid.asBareJid().toString(),
            address = conversation.address.asBareJid().toString(),
            blocked = conversation.isBlocked,
            groupCallCount = if (isGroup) groupCallCount(conversation) else 0,
            inGroupCall = isGroup && groupCall(conversation) != null,
            voiceless =
                isGroup && conversation.mucOptions.online() &&
                    conversation.mucOptions.self.role == im.conversations.android.xmpp.model.muc.Role.VISITOR,
            oxKeyChanged = !isGroup && encryption == Encryption.OX && oxKeyChanged(conversation),
            join = if (isGroup) groupJoin(conversation) else null,
        )
    }

    /** Mirrors the legacy join snackbar: null when joined or when the account itself is offline. */
    fun groupJoin(conversation: Conversation): GroupJoin? {
        val muc = conversation.mucOptions
        if (muc.online() || conversation.account.status != eu.siacs.conversations.entities.Account.State.ONLINE) return null
        val hasHistory = conversation.receivedMessagesCount() > 0
        val retryOrLeave = if (hasHistory) JoinAction.RETRY else JoinAction.LEAVE
        return when (muc.error) {
            eu.siacs.conversations.entities.MucOptions.Error.NONE, eu.siacs.conversations.entities.MucOptions.Error.NO_RESPONSE, null ->
                GroupJoin(false, R.string.joining_conference, null)
            eu.siacs.conversations.entities.MucOptions.Error.NICK_IN_USE -> GroupJoin(true, R.string.nick_in_use, JoinAction.RETRY)
            eu.siacs.conversations.entities.MucOptions.Error.INVALID_NICK -> GroupJoin(true, R.string.invalid_muc_nick, JoinAction.RETRY)
            eu.siacs.conversations.entities.MucOptions.Error.SERVER_NOT_FOUND -> GroupJoin(true, R.string.remote_server_not_found, retryOrLeave)
            eu.siacs.conversations.entities.MucOptions.Error.REMOTE_SERVER_TIMEOUT -> GroupJoin(true, R.string.remote_server_timeout, retryOrLeave)
            eu.siacs.conversations.entities.MucOptions.Error.PASSWORD_REQUIRED -> GroupJoin(true, R.string.conference_requires_password, JoinAction.PASSWORD)
            eu.siacs.conversations.entities.MucOptions.Error.BANNED -> GroupJoin(true, R.string.conference_banned, JoinAction.LEAVE)
            eu.siacs.conversations.entities.MucOptions.Error.MEMBERS_ONLY -> GroupJoin(true, R.string.conference_members_only, JoinAction.LEAVE)
            eu.siacs.conversations.entities.MucOptions.Error.RESOURCE_CONSTRAINT -> GroupJoin(true, R.string.conference_resource_constraint, JoinAction.RETRY)
            eu.siacs.conversations.entities.MucOptions.Error.KICKED -> GroupJoin(true, R.string.conference_kicked, JoinAction.RETRY)
            eu.siacs.conversations.entities.MucOptions.Error.TECHNICAL_PROBLEMS -> GroupJoin(true, R.string.conference_technical_problems, JoinAction.RETRY)
            eu.siacs.conversations.entities.MucOptions.Error.UNKNOWN -> GroupJoin(true, R.string.conference_unknown_error, JoinAction.RETRY)
            eu.siacs.conversations.entities.MucOptions.Error.SHUTDOWN -> GroupJoin(true, R.string.conference_shutdown, JoinAction.RETRY)
            eu.siacs.conversations.entities.MucOptions.Error.DESTROYED -> GroupJoin(true, R.string.conference_destroyed, JoinAction.LEAVE)
            eu.siacs.conversations.entities.MucOptions.Error.NON_ANONYMOUS ->
                GroupJoin(true, R.string.group_chat_will_make_your_jabber_id_public, JoinAction.ACCEPT)
        }
    }

    private fun oxKeyChanged(conversation: Conversation): Boolean =
        runCatching {
            conversation.account.xmppConnection
                ?.getManager(eu.siacs.conversations.xmpp.manager.OxManager::class.java)
                ?.changedFingerprint(conversation.address) != null
        }.getOrDefault(false)

    private fun kindOf(message: Message): MessageKind {
        val transferable = message.transferable
        val encryption = message.encryption
        if (message.type == Message.TYPE_STATUS) return MessageKind.STATUS
        if (message.type == Message.TYPE_RTP_SESSION) return MessageKind.CALL
        val unInitiated = MessageUtils.unInitiatedButKnownSize(message)
        if (unInitiated || message.isDeleted ||
            (transferable != null && transferable.status != Transferable.STATUS_UPLOADING)
        ) {
            return if (unInitiated ||
                transferable?.status == Transferable.STATUS_OFFER ||
                transferable?.status == Transferable.STATUS_OFFER_CHECK_FILESIZE
            ) {
                MessageKind.DOWNLOAD
            } else {
                MessageKind.INFO
            }
        }
        if (message.isFileOrImage &&
            encryption != Message.ENCRYPTION_PGP &&
            encryption != Message.ENCRYPTION_DECRYPTION_FAILED
        ) {
            val params = message.fileParams
            val mime = message.mimeType.orEmpty()
            return when {
                params.width > 0 && params.height > 0 ->
                    if (mime.startsWith("video/")) MessageKind.VIDEO else MessageKind.IMAGE
                params.runtime > 0 -> MessageKind.AUDIO
                else -> MessageKind.FILE
            }
        }
        if (encryption == Message.ENCRYPTION_PGP ||
            encryption == Message.ENCRYPTION_DECRYPTION_FAILED ||
            encryption == Message.ENCRYPTION_AXOLOTL_NOT_FOR_THIS_DEVICE ||
            encryption == Message.ENCRYPTION_AXOLOTL_FAILED ||
            encryption == Message.ENCRYPTION_OX_FAILED
        ) {
            return MessageKind.INFO
        }
        return when {
            message.isGeoUri -> MessageKind.LOCATION
            message.bodyIsOnlyEmojis() && message.type != Message.TYPE_PRIVATE -> MessageKind.EMOJI
            message.treatAsDownloadable() -> MessageKind.DOWNLOAD
            else -> MessageKind.TEXT
        }
    }

    private fun bodyOf(context: Context, message: Message, kind: MessageKind): String =
        when (kind) {
            MessageKind.INFO ->
                when (message.encryption) {
                    Message.ENCRYPTION_PGP -> context.getString(R.string.pgp_message)
                    Message.ENCRYPTION_DECRYPTION_FAILED -> context.getString(R.string.decryption_failed)
                    Message.ENCRYPTION_AXOLOTL_NOT_FOR_THIS_DEVICE ->
                        context.getString(R.string.not_encrypted_for_this_device)
                    Message.ENCRYPTION_AXOLOTL_FAILED -> context.getString(R.string.omemo_decryption_failed)
                    Message.ENCRYPTION_OX_FAILED -> context.getString(R.string.m3_ox_decryption_failed)
                    else -> UIHelper.getMessagePreview(context, message).first.toString()
                }
            MessageKind.DOWNLOAD ->
                context.getString(
                    R.string.download_x_file,
                    UIHelper.getFileDescriptionString(context, message),
                )
            MessageKind.CALL, MessageKind.STATUS ->
                UIHelper.getMessagePreview(context, message).first.toString()
            MessageKind.EMOJI -> message.body.trim()
            else -> message.body.orEmpty()
        }

    private fun attachmentOf(service: XmppConnectionService, message: Message, kind: MessageKind): Attachment? {
        if (kind !in setOf(MessageKind.IMAGE, MessageKind.VIDEO, MessageKind.AUDIO, MessageKind.FILE, MessageKind.DOWNLOAD)) {
            return null
        }
        val params = message.fileParams
        val file = if (kind == MessageKind.DOWNLOAD) null else service.fileBackend.getFile(message)
        val metadata = message.fileMetadata
        return Attachment(
            path = file?.absolutePath,
            mime = message.mimeType ?: metadata?.mediaType,
            width = params.width.takeIf { it > 0 } ?: metadata?.width ?: 0,
            height = params.height.takeIf { it > 0 } ?: metadata?.height ?: 0,
            sizeLabel = (params.size ?: metadata?.size)?.let { UIHelper.filesizeToString(it) },
            durationMs = params.runtime.takeIf { it > 0 } ?: metadata?.length?.toInt() ?: 0,
            name = file?.name ?: metadata?.name,
            blurhash = metadata?.blurhash(),
        )
    }

    private fun verified(message: Message): Boolean {
        if (message.encryption != Message.ENCRYPTION_AXOLOTL) return false
        val fingerprint = message.fingerprint ?: return false
        val status: FingerprintStatus? =
            message.conversation.account.axolotlService.getFingerprintTrust(fingerprint)
        return status?.isVerified == true
    }

    fun searchHit(context: Context, service: XmppConnectionService, message: Message): eu.siacs.conversations.m3.model.SearchHit {
        val conversational = message.conversation
        val conversation = service.findConversationByUuid(conversational.uuid)
        val isGroup = conversational.mode == Conversational.MODE_MULTI
        val outgoing = message.status != Message.STATUS_RECEIVED
        val title =
            conversation?.name?.toString()
                ?: conversational.contact?.displayName
                ?: conversational.address.asBareJid().toString()
        return eu.siacs.conversations.m3.model.SearchHit(
            conversationUuid = conversational.uuid,
            messageUuid = message.uuid,
            title = title,
            sender =
                when {
                    outgoing -> context.getString(R.string.me)
                    isGroup -> UIHelper.getMessageDisplayName(message)
                    else -> null
                },
            body = message.body.orEmpty().replace('\n', ' '),
            time = message.timeSent,
            outgoing = outgoing,
            isGroup = isGroup,
            avatar = AvatarKey.OfConversation(conversational.uuid),
            avatarColor = conversation?.avatarBackgroundColor ?: message.avatarBackgroundColor,
        )
    }

    fun messageItem(context: Context, service: XmppConnectionService, message: Message): MessageItem {
        val kind = kindOf(message)
        val isGroup = message.conversation.mode == Conversational.MODE_MULTI
        val outgoing = message.status != Message.STATUS_RECEIVED
        val sender = if (isGroup && !outgoing) UIHelper.getMessageDisplayName(message) else null
        val aggregated = message.aggregatedReactions
        val reactions =
            aggregated.reactions.map { entry ->
                Reaction(entry.key, entry.value, aggregated.ourReactions.contains(entry.key))
            }
        val transferable = message.transferable
        val progress =
            if (transferable != null &&
                (transferable.status == Transferable.STATUS_DOWNLOADING || transferable.status == Transferable.STATUS_UPLOADING)
            ) {
                transferable.progress
            } else {
                null
            }
        return MessageItem(
            uuid = message.uuid,
            kind = kind,
            outgoing = outgoing,
            body = bodyOf(context, message, kind),
            sender = sender,
            senderColor = message.avatarBackgroundColor,
            senderAvatar =
                if (isGroup && !outgoing) {
                    AvatarKey.OfMessageSender(message.conversationUuid, message.uuid)
                } else {
                    null
                },
            timestamp = message.timeSent,
            timeLabel = DateFormat.getTimeFormat(context).format(Date(message.timeSent)),
            senderAddress = if (isGroup && !outgoing) senderRealAddress(message) else null,
            senderNick = if (isGroup && !outgoing) message.counterpart?.resource else null,
            delivery = deliveryOf(message),
            encrypted = message.encryption != Message.ENCRYPTION_NONE,
            verified = verified(message),
            edited = message.edited(),
            attachment = attachmentOf(service, message, kind),
            progress = progress,
            reactions = reactions,
            error = if (message.status == Message.STATUS_SEND_FAILED) sendError(context, message.errorMessage) else null,
            correctable = outgoing && message.isEditable && !message.isRetracted,
            replyTo = replyPreview(context, message),
            retracted = message.isRetracted,
            retractable = outgoing && !message.isRetracted && message.status != Message.STATUS_SEND_FAILED &&
                (!isGroup || message.serverMsgId != null),
            spoiler = message.spoiler,
            mentions = mentionRanges(message),
            mentionsMe = mentionsMe(message),
        )
    }

    /** Finds the original of a XEP-0461 reply among loaded messages. */
    private fun replyPreview(context: Context, message: Message): ReplyPreview? {
        val id = message.replyToId ?: return null
        val conversation = message.conversation as? Conversation ?: return null
        val original = conversation.findMessageWithServerMsgId(id) ?: conversation.findMessageWithUuidOrRemoteId(id, null, null)
        if (original == null) {
            val author = message.replyToJid?.let { jid -> jid.resource ?: jid.local } ?: ""
            return ReplyPreview(null, author, context.getString(R.string.m3_reply_unavailable))
        }
        val author =
            if (original.status != Message.STATUS_RECEIVED) {
                context.getString(R.string.m3_you)
            } else {
                UIHelper.getMessageDisplayName(original)
            }
        val text =
            when {
                original.isRetracted -> context.getString(R.string.m3_message_deleted)
                original.isFileOrImage -> context.getString(R.string.m3_attachment)
                else -> original.body.orEmpty().lineSequence().filterNot { it.startsWith(">") }.joinToString(" ").take(160)
            }
        return ReplyPreview(original.uuid, author, text)
    }

    /** XEP-0372 ranges converted from code points to UTF-16 indices of the body. */
    private fun mentionRanges(message: Message): List<IntRange> {
        val body = message.body ?: return emptyList()
        val length = body.codePointCount(0, body.length)
        return message.mentions.mapNotNull { mention ->
            if (mention.begin < 0 || mention.end > length || mention.begin >= mention.end) return@mapNotNull null
            val start = body.offsetByCodePoints(0, mention.begin)
            val end = body.offsetByCodePoints(0, mention.end)
            start until end
        }
    }

    private fun mentionsMe(message: Message): Boolean {
        if (message.status != Message.STATUS_RECEIVED) return false
        val conversation = message.conversation as? Conversation ?: return false
        val account = conversation.account.jid.asBareJid().toString()
        val ownNick = if (conversation.mode == Conversational.MODE_MULTI) conversation.mucOptions.actualNick else null
        val room = conversation.address.asBareJid().toString()
        return message.mentions.any { mention ->
            val target = mention.uri.removePrefix("xmpp:").substringBefore('?')
            target.equals(account, ignoreCase = true) || (ownNick != null && target == "$room/$ownNick")
        }
    }

    /** Messages of a conversation, oldest first. */
    fun messages(context: Context, service: XmppConnectionService, conversation: Conversation): List<MessageItem> {
        val messages = ArrayList<Message>()
        conversation.populateWithMessages(messages)
        return messages.mapNotNull { message ->
            try {
                messageItem(context, service, message)
            } catch (_: RuntimeException) {
                null
            }
        }
    }

    fun isSameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
            ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    fun accountItem(context: Context, account: Account): AccountItem {
        val status = account.status
        return AccountItem(
            uuid = account.uuid,
            jid = account.jid.asBareJid().toString(),
            displayName = account.displayName ?: account.jid.local ?: account.jid.toString(),
            statusLabel = context.getString(status.readableId),
            online = status == Account.State.ONLINE,
            error = status.isError,
            enabled = account.isEnabled,
            avatar = AvatarKey.OfAccount(account.uuid),
            avatarColor = account.avatarBackgroundColor,
            nick = account.displayName,
            availability = account.presenceStatus.name,
            statusMessage = account.presenceStatusMessage?.takeIf { it.isNotBlank() },
        )
    }

    fun contactItem(contact: Contact): ContactItem =
        ContactItem(
            accountUuid = contact.account.uuid,
            address = contact.address.asBareJid().toString(),
            name = contact.displayName,
            subtitle = contact.address.asBareJid().toString(),
            isGroup = false,
            presence = presenceOf(contact.shownStatus),
            avatar = AvatarKey.OfContact(contact.account.uuid, contact.address.asBareJid().toString()),
            avatarColor = contact.avatarBackgroundColor,
            groups = contact.groups.toList(),
        )

    fun contacts(service: XmppConnectionService): List<ContactItem> =
        service.accounts
            .filter { it.isEnabled }
            .flatMap { account -> account.roster.contacts.filter { it.showInRoster() && !it.isSelf } }
            .map { contactItem(it) }
            .sortedBy { it.name.lowercase() }

    fun fingerprints(contact: Contact): List<Fingerprint> {
        val axolotl = contact.account.axolotlService ?: return emptyList()
        return axolotl.findSessionsForContact(contact)
            .filter { !it.trust.isCompromised }
            .map { session ->
                Fingerprint(
                    value = CryptoHelper.prettifyFingerprint(session.fingerprint.substring(2)),
                    trusted = session.trust.isTrusted,
                    verified = session.trust.isVerified,
                    active = session.trust.isActive,
                )
            }
    }

    fun contactProfile(context: Context, service: XmppConnectionService, contact: Contact): ContactProfile {
        val conversation = service.find(contact)
        return ContactProfile(
            accountUuid = contact.account.uuid,
            address = contact.address.asBareJid().toString(),
            name = contact.displayName,
            statusMessage = contact.presences.firstNotNullOfOrNull { it.status },
            presence = presenceOf(contact.shownStatus),
            lastSeen = null,
            avatar = AvatarKey.OfContact(contact.account.uuid, contact.address.asBareJid().toString()),
            avatarColor = contact.avatarBackgroundColor,
            inRoster = contact.showInRoster(),
            blocked = contact.isBlocked,
            groups = contact.groups.toList(),
            fingerprints = fingerprints(contact),
            conversationUuid = conversation?.uuid,
            isGroup = false,
        )
    }

    /** The real address of a group sender: from the message, or from the room if it shows it now. */
    private fun senderRealAddress(message: Message): String? {
        message.trueCounterpart?.let { return it.asBareJid().toString() }
        val counterpart = message.counterpart ?: return null
        val conversation = message.conversation as? Conversation ?: return null
        return conversation.mucOptions.users.firstOrNull { it.fullJid == counterpart }?.realJid?.asBareJid()?.toString()
    }

    fun groupProfile(context: Context, conversation: Conversation): ContactProfile {
        val users = conversation.mucOptions.users
        val members =
            users.map { user ->
                ContactItem(
                    accountUuid = conversation.account.uuid,
                    address = (user.realJid ?: user.fullJid)?.toString().orEmpty(),
                    name = user.displayName?.toString().orEmpty(),
                    subtitle = context.getString(roleLabel(user.role)),
                    isGroup = false,
                    presence = Presence.NONE,
                    avatar = null,
                    avatarColor = user.avatarBackgroundColor,
                    hats = user.hats.map { hat -> eu.siacs.conversations.m3.model.HatTag(hat.uri(), hat.title(), hat.hue()?.toFloat()) },
                    nick = user.resource(),
                    realJid = user.realJid?.asBareJid()?.toString(),
                )
            }.sortedBy { it.name.lowercase() }
        return ContactProfile(
            accountUuid = conversation.account.uuid,
            address = conversation.address.asBareJid().toString(),
            name = conversation.name.toString(),
            statusMessage = null,
            presence = Presence.NONE,
            lastSeen = null,
            avatar = AvatarKey.OfConversation(conversation.uuid),
            avatarColor = conversation.avatarBackgroundColor,
            inRoster = true,
            blocked = conversation.isBlocked,
            groups = emptyList(),
            fingerprints = emptyList(),
            conversationUuid = conversation.uuid,
            isGroup = true,
            members = members,
            subject = conversation.mucOptions.subject,
            canManageHats =
                conversation.mucOptions.self?.affiliation.let {
                    it == im.conversations.android.xmpp.model.muc.Affiliation.ADMIN ||
                        it == im.conversations.android.xmpp.model.muc.Affiliation.OWNER
                },
        )
    }

    private fun roleLabel(role: Any?): Int =
        when (role?.toString()?.lowercase()) {
            "moderator" -> R.string.moderator
            "participant" -> R.string.participant
            "visitor" -> R.string.visitor
            else -> R.string.participant
        }

    private fun mujiManager(conversation: Conversation): eu.siacs.conversations.xmpp.manager.MujiManager? =
        conversation.account.xmppConnection
            ?.getManager(eu.siacs.conversations.xmpp.manager.MujiManager::class.java)

    private fun groupCallCount(conversation: Conversation): Int =
        mujiManager(conversation)?.participants(conversation.address.asBareJid())?.size ?: 0

    /** This account's group call in [conversation]'s room, if any. */
    fun groupCall(conversation: Conversation): eu.siacs.conversations.xmpp.jingle.MujiCall? =
        mujiManager(conversation)?.call?.takeIf { it.room == conversation.address.asBareJid() }

    /**
     * Explains a failed send. The service stores server errors as "condition\u001Ftext"
     * (RFC 6120 condition, then the server's own text, if any); local failures have no text.
     */
    fun sendError(context: Context, raw: String?): String {
        if (raw.isNullOrBlank()) return context.getString(R.string.m3_send_error_local)
        val separator = raw.indexOf('\u001F')
        val condition = if (separator >= 0) raw.substring(0, separator) else null
        val text = if (separator >= 0) raw.substring(separator + 1) else raw
        val explanation =
            when (condition) {
                "forbidden" -> R.string.m3_send_error_forbidden
                "not-acceptable" -> R.string.m3_send_error_not_acceptable
                "not-allowed" -> R.string.m3_send_error_not_allowed
                "service-unavailable" -> R.string.m3_send_error_service_unavailable
                "item-not-found", "recipient-unavailable" -> R.string.m3_send_error_not_found
                "remote-server-not-found", "remote-server-timeout" -> R.string.m3_send_error_remote_server
                "policy-violation" -> R.string.m3_send_error_policy
                "resource-constraint" -> R.string.m3_send_error_resource
                "registration-required" -> R.string.m3_send_error_registration
                else -> null
            }
        val reason = text.replace('-', ' ').takeIf { it != condition?.replace('-', ' ') }
        return buildString {
            append(explanation?.let { context.getString(it) } ?: context.getString(R.string.m3_send_error_generic))
            if (!reason.isNullOrBlank()) append("\n\n").append(context.getString(R.string.m3_send_error_server_said, reason))
            if (condition != null) append("\n").append(context.getString(R.string.m3_send_error_condition, condition))
        }
    }
}
