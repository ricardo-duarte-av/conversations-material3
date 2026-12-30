package eu.siacs.conversations.m3.model

import androidx.compose.runtime.Immutable

/** Identifies an avatar the [eu.siacs.conversations.m3.ui.components.AvatarLoader] can resolve. */
@Immutable
sealed interface AvatarKey {
    data class OfConversation(val uuid: String) : AvatarKey

    data class OfContact(val accountUuid: String, val address: String) : AvatarKey

    data class OfAccount(val uuid: String) : AvatarKey

    data class OfMessageSender(val conversationUuid: String, val messageUuid: String) : AvatarKey
}

enum class Presence { ONLINE, AWAY, BUSY, OFFLINE, NONE }

@Immutable
data class ChatSummary(
    val uuid: String,
    val title: String,
    val preview: String,
    val previewIsStatus: Boolean,
    val outgoing: Boolean,
    val timestamp: Long,
    val timeLabel: String,
    val unread: Int,
    val isGroup: Boolean,
    val muted: Boolean,
    val pinned: Boolean,
    val typing: Boolean,
    val hasDraft: Boolean,
    val delivery: Delivery,
    val avatar: AvatarKey?,
    val avatarColor: Int,
    val accountLabel: String?,
    val presence: Presence = Presence.NONE,
)

enum class Delivery { NONE, PENDING, SENT, RECEIVED, READ, FAILED }

enum class MessageKind { TEXT, EMOJI, IMAGE, VIDEO, AUDIO, FILE, DOWNLOAD, LOCATION, INFO, STATUS, CALL, DATE }

@Immutable
data class Reaction(val emoji: String, val count: Int, val mine: Boolean)

@Immutable
data class Attachment(
    val path: String?,
    val mime: String?,
    val width: Int,
    val height: Int,
    val sizeLabel: String?,
    val durationMs: Int,
    val name: String?,
)

@Immutable
data class MessageItem(
    val uuid: String,
    val kind: MessageKind,
    val outgoing: Boolean,
    val body: String,
    val sender: String?,
    val senderColor: Int,
    val senderAvatar: AvatarKey?,
    val timestamp: Long,
    val timeLabel: String,
    val delivery: Delivery,
    val encrypted: Boolean,
    val verified: Boolean,
    val edited: Boolean,
    val attachment: Attachment? = null,
    val progress: Int? = null,
    val reactions: List<Reaction> = emptyList(),
    val error: String? = null,
    val correctable: Boolean = false,
)

@Immutable
data class ChatHeader(
    val uuid: String,
    val title: String,
    val subtitle: String?,
    val isGroup: Boolean,
    val avatar: AvatarKey?,
    val avatarColor: Int,
    val encryption: Encryption,
    val canCall: Boolean,
    val muted: Boolean,
    val pinned: Boolean,
    val draft: String,
    val typing: Boolean,
    val accountJid: String,
    val address: String,
    val blocked: Boolean,
)

enum class Encryption { NONE, OMEMO, PGP }

@Immutable
data class AccountItem(
    val uuid: String,
    val jid: String,
    val displayName: String,
    val statusLabel: String,
    val online: Boolean,
    val error: Boolean,
    val enabled: Boolean,
    val avatar: AvatarKey?,
    val avatarColor: Int,
    /** The display name the user set, if any (the [displayName] falls back to the address). */
    val nick: String? = null,
    val availability: String = "ONLINE",
    val statusMessage: String? = null,
)

@Immutable
data class ContactItem(
    val accountUuid: String,
    val address: String,
    val name: String,
    val subtitle: String,
    val isGroup: Boolean,
    val presence: Presence,
    val avatar: AvatarKey?,
    val avatarColor: Int,
    val groups: List<String> = emptyList(),
)

@Immutable
data class ContactProfile(
    val accountUuid: String,
    val address: String,
    val name: String,
    val statusMessage: String?,
    val presence: Presence,
    val lastSeen: String?,
    val avatar: AvatarKey?,
    val avatarColor: Int,
    val inRoster: Boolean,
    val blocked: Boolean,
    val groups: List<String>,
    val fingerprints: List<Fingerprint>,
    val conversationUuid: String?,
    val isGroup: Boolean,
    val members: List<ContactItem> = emptyList(),
    val subject: String? = null,
)

@Immutable
data class Fingerprint(val value: String, val trusted: Boolean, val verified: Boolean, val active: Boolean)
