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

/** What another app shared with us: text becomes a draft, files wait for the user to confirm sending. */
data class SharePayload(
    val text: String? = null,
    val uris: List<android.net.Uri> = emptyList(),
    val asQuote: Boolean = false,
)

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
    /** XEP-0264 BlurHash placeholder announced by the sender. */
    val blurhash: String? = null,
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
    /** XEP-0461: the message this one answers. */
    val replyTo: ReplyPreview? = null,
    /** XEP-0424: the author deleted this message for everyone. */
    val retracted: Boolean = false,
    /** XEP-0424: whether "Delete for everyone" is offered. */
    val retractable: Boolean = false,
    /** XEP-0382: the spoiler hint (possibly empty), or null when not a spoiler. */
    val spoiler: String? = null,
    /** XEP-0372: character ranges of [body] that mention someone. */
    val mentions: List<IntRange> = emptyList(),
    val mentionsMe: Boolean = false,
    /** Real address of a group message sender, when the room reveals it. */
    val senderAddress: String? = null,
    /** Room nickname of a group message sender. */
    val senderNick: String? = null,
)

/** The quoted strip shown on a reply: who wrote the original and what it said. */
@Immutable
data class ReplyPreview(val targetUuid: String?, val author: String, val text: String)

/** A participant offered by @-mention autocomplete. */
@Immutable
data class MentionCandidate(val nick: String, val uri: String, val avatar: AvatarKey?, val color: Int)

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
    /** XEP-0272: other occupants currently in the room's group call. */
    val groupCallCount: Int = 0,
    val inGroupCall: Boolean = false,
    /** In a moderated group without voice (XEP-0045 visitor): messages would be refused. */
    val voiceless: Boolean = false,
    /** OX: the contact switched to a key we have not accepted yet. */
    val oxKeyChanged: Boolean = false,
    /** A group that is not joined (yet): why, and what the user can do. Null once joined. */
    val join: GroupJoin? = null,
)

enum class JoinAction { RETRY, LEAVE, PASSWORD, ACCEPT }

/** Join progress of a group: [failed] false while still trying; [message] is a string resource. */
data class GroupJoin(val failed: Boolean, val message: Int, val action: JoinAction?)

enum class Encryption { NONE, OMEMO, PGP, OX }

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
    /** XEP-0317 hats worn in the group this member list belongs to. */
    val hats: List<HatTag> = emptyList(),
    /** Group nick and real address, for hat management. */
    val nick: String? = null,
    val realJid: String? = null,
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
    /** Whether we may assign and remove XEP-0317 hats (group admin or owner). */
    val canManageHats: Boolean = false,
)

/** A XEP-0317 hat: its title and the hue (0–360) the group gave it, if any. */
@Immutable
data class HatTag(val uri: String, val title: String, val hue: Float?)

/** The form a group returns for adding or removing a hat. */
data class HatForm(
    val sessionId: String?,
    val node: String,
    val jidField: String,
    val hatField: String,
    val options: List<Pair<String, String>>,
    /** Set when the group takes a free-form hat (title plus URI) instead of a list. */
    val titleField: String? = null,
)

@Immutable
data class Fingerprint(val value: String, val trusted: Boolean, val verified: Boolean, val active: Boolean)

/** Trust decision for one OMEMO device key. */
enum class KeyTrust { UNDECIDED, TRUSTED, UNTRUSTED, VERIFIED }

data class DeviceKey(
    /** Raw fingerprint as the trust store keys it ("05…"). */
    val fingerprint: String,
    val pretty: String,
    val trust: KeyTrust,
    val active: Boolean,
)

/** Everything the keys and trust screen shows for one address (a contact, or our own account). */
data class KeysState(
    val accountUuid: String,
    val address: String,
    val self: Boolean,
    /** Our own OMEMO fingerprint, on our own page. */
    val ownOmemo: String?,
    val devices: List<DeviceKey>,
    /** The contact announces OMEMO 2 devices. */
    val omemo2: Boolean,
    /** OX: our own fingerprint, or the contact's pinned one. */
    val ox: String?,
    /** OX: the new fingerprint a contact switched to, until accepted. */
    val oxChanged: String?,
)

/** One message found by full text search. */
data class SearchHit(
    val conversationUuid: String,
    val messageUuid: String,
    val title: String,
    val sender: String?,
    val body: String,
    val time: Long,
    val outgoing: Boolean,
    val isGroup: Boolean,
    val avatar: AvatarKey,
    val avatarColor: Int,
)

enum class MediaKind { VISUAL, AUDIO, DOCUMENT }

/** A file shared in a conversation, for the media browser. */
data class MediaEntry(
    val messageUuid: String,
    val path: String,
    val mime: String?,
    val kind: MediaKind,
    val video: Boolean,
    val name: String,
)

/** One recipient of an OMEMO message whose devices need a trust decision. */
data class TrustTarget(
    val address: String,
    val keys: List<DeviceKey>,
    /** At least one device is trusted already, so a decision is optional. */
    val hasTrusted: Boolean,
)

/** What has to be decided before an OMEMO message can go out (TrustKeysActivity in M3). */
data class TrustPrompt(
    val own: List<DeviceKey>,
    val targets: List<TrustTarget>,
    /** Device lists or bundles are still being fetched. */
    val fetching: Boolean,
)

/** How loudly a group notifies. */
enum class NotifyLevel { ALL, MENTIONS, NEVER }

/** One room configuration switch (muc#roomconfig_*). */
data class GroupOption(val label: String, val enabled: Boolean)

/** What the group settings page shows and what the user may change there. */
data class GroupSettings(
    val name: String,
    val subject: String,
    val canEditName: Boolean,
    val canEditSubject: Boolean,
    /** Private, members-only group (true) or public channel (false). */
    val privateGroup: Boolean,
    val owner: Boolean,
    val options: List<GroupOption>,
    val notify: NotifyLevel,
)

/** One line of the server capability table (XEP name and what this server offers). */
data class ServerFeature(val label: Int, val value: String?, val available: Boolean)

/** Connection facts shown on the account server page; null fields when offline. */
data class ServerInfo(
    val connected: Boolean,
    val sessionEstablished: String? = null,
    val loginMechanism: String? = null,
    val stanzas: String? = null,
    val features: List<ServerFeature> = emptyList(),
    /** Whether this account created itself (no current password to confirm). */
    val magicCreate: Boolean = false,
    val canWipeDevices: Boolean = false,
)

/** Server-side archiving default (XEP-0313 preferences). */
enum class ArchivingDefault { NEVER, ROSTER, ALWAYS }
