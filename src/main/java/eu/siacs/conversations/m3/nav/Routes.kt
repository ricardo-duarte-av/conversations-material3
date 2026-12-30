package eu.siacs.conversations.m3.nav

/** Destinations of the Material 3 navigation graph (Navigation 3 back stack keys). */
sealed interface Route {
    /** Shown while the XMPP service is binding. */
    data object Loading : Route

    data object Welcome : Route

    data class Login(val register: Boolean = false) : Route

    data object Chats : Route

    /** A conversation; [focus] is a message to scroll to and flash, e.g. a search hit. */
    data class Chat(val uuid: String, val focus: String? = null) : Route

    /** Message search, in one conversation or (null) everywhere. */
    data class Search(val conversationUuid: String? = null) : Route

    data object NewChat : Route

    data class Profile(val accountUuid: String, val address: String) : Route

    data class GroupInfo(val uuid: String) : Route

    /** OMEMO and OX keys of a contact, or of our own account when [address] is the account's. */
    data class Keys(val accountUuid: String, val address: String) : Route

    /** XEP-0272 group call of a group chat. */
    data class GroupCall(val uuid: String) : Route

    /** Built-in full-screen viewer for an image, video or audio message. */
    data class Media(val uuid: String, val messageUuid: String) : Route

    /** Every photo, video, recording and file shared in a conversation. */
    data class MediaBrowser(val conversationUuid: String) : Route

    /** A file from the media browser, shown in the built-in viewer. */
    data class MediaFile(val path: String, val mime: String?) : Route

    data object Accounts : Route

    data class AccountDetail(val uuid: String) : Route

    data object Settings : Route

    data class SettingsPage(val page: SettingsSection) : Route

    data object About : Route

    /** Room settings of group [uuid]. */
    data class GroupSettings(val uuid: String) : Route

    /** Server tools and capabilities of account [uuid]. */
    data class AccountServer(val uuid: String) : Route

    /** Addresses account [uuid] blocks. */
    data class Blocklist(val uuid: String) : Route

    /** Restore a Conversations backup file. */
    data object Restore : Route

    /** Pick the conversation for something another app shared. */
    data class Share(val payload: eu.siacs.conversations.m3.model.SharePayload) : Route
}

enum class SettingsSection { APPEARANCE, NOTIFICATIONS, PRIVACY, MEDIA, CONNECTION, CHATS, PUSH, AVAILABILITY, SECURITY, BACKUP }
