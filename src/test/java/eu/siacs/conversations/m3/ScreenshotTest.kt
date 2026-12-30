package eu.siacs.conversations.m3

import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.Icons
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.ui.screens.CardLine
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import eu.siacs.conversations.m3.model.AccountItem
import eu.siacs.conversations.m3.model.ChatHeader
import eu.siacs.conversations.m3.model.ChatSummary
import eu.siacs.conversations.m3.model.ContactItem
import eu.siacs.conversations.m3.model.ContactProfile
import eu.siacs.conversations.m3.model.Delivery
import eu.siacs.conversations.m3.model.Encryption
import eu.siacs.conversations.m3.model.Fingerprint
import eu.siacs.conversations.m3.model.MessageItem
import eu.siacs.conversations.m3.model.ReplyPreview
import eu.siacs.conversations.m3.model.MessageKind
import eu.siacs.conversations.m3.model.Presence
import eu.siacs.conversations.m3.model.Reaction
import eu.siacs.conversations.m3.nav.SettingsSection
import eu.siacs.conversations.m3.theme.ConversationsTheme
import eu.siacs.conversations.m3.theme.ThemePrefs
import eu.siacs.conversations.m3.ui.screens.AboutRoute
import eu.siacs.conversations.m3.ui.screens.AccountsScreen
import eu.siacs.conversations.m3.ui.screens.ChatCallbacks
import eu.siacs.conversations.m3.ui.screens.ChatListScreen
import eu.siacs.conversations.m3.ui.screens.ChatListState
import eu.siacs.conversations.m3.ui.screens.ChatScreen
import eu.siacs.conversations.m3.ui.screens.ChatState
import eu.siacs.conversations.m3.ui.screens.LoginScreen
import eu.siacs.conversations.m3.ui.screens.LoginUiState
import eu.siacs.conversations.m3.ui.screens.NewChatScreen
import eu.siacs.conversations.m3.ui.screens.ProfileScreen
import eu.siacs.conversations.m3.ui.screens.SettingsPageRoute
import eu.siacs.conversations.m3.ui.screens.SettingsRoute
import eu.siacs.conversations.m3.ui.screens.WelcomeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

/** Renders every main screen with fake data, in light and dark, to build/outputs/roborazzi. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class ScreenshotTest(private val dark: Boolean) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "dark={0}")
        fun params(): List<Array<Any>> = listOf(arrayOf(false), arrayOf(true))
    }

    @get:Rule val compose = createComposeRule()

    private fun snap(name: String, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            ConversationsTheme(
                ThemePrefs(if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO, false),
                content,
            )
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${name}_${if (dark) "dark" else "light"}.png")
    }

    private val now = System.currentTimeMillis()

    private fun chat(
        id: Int,
        title: String,
        preview: String,
        unread: Int = 0,
        group: Boolean = false,
        pinned: Boolean = false,
        muted: Boolean = false,
        typing: Boolean = false,
        outgoing: Boolean = false,
        draft: Boolean = false,
        presence: Presence = Presence.NONE,
        time: String = "12:4$id",
    ) = ChatSummary(
        uuid = "c$id",
        title = title,
        preview = preview,
        previewIsStatus = false,
        outgoing = outgoing,
        timestamp = now - id * 60_000L,
        timeLabel = time,
        unread = unread,
        isGroup = group,
        muted = muted,
        pinned = pinned,
        typing = typing,
        hasDraft = draft,
        delivery = if (outgoing) Delivery.READ else Delivery.NONE,
        avatar = null,
        avatarColor = listOf(0xFF6750A4, 0xFF006E1C, 0xFFB3261E, 0xFF7D5260, 0xFF00639B)[id % 5].toInt(),
        accountLabel = null,
        presence = presence,
    )

    private val chats =
        listOf(
            chat(1, "Ada Lovelace", "The engine is ready for the demo", unread = 3, pinned = true, presence = Presence.ONLINE),
            chat(2, "XMPP Standards", "Matthew: the new XEP is up for review", group = true, pinned = true, unread = 12),
            chat(3, "Grace Hopper", "", typing = true, presence = Presence.AWAY),
            chat(4, "Alan Turing", "See you tomorrow 👋", outgoing = true, time = "Yesterday"),
            chat(5, "Family", "Mum: dinner at 8?", group = true, muted = true, unread = 2, time = "Yesterday"),
            chat(6, "Linus", "half-written reply", draft = true, time = "Mon"),
            chat(7, "Margaret Hamilton", "Photo", outgoing = true, time = "Sun"),
            chat(8, "Dennis Ritchie", "printf(\"hello, world\\n\");", time = "12 Dec"),
        )

    private val account =
        AccountItem("a1", "me@example.org", "Ricardo", "Online", online = true, error = false, enabled = true, avatar = null, avatarColor = 0xFF006E1C.toInt())

    private fun msg(
        id: Int,
        body: String,
        outgoing: Boolean,
        minutesAgo: Int,
        kind: MessageKind = MessageKind.TEXT,
        reactions: List<Reaction> = emptyList(),
        delivery: Delivery = Delivery.READ,
        edited: Boolean = false,
    ) = MessageItem(
        uuid = "m$id",
        kind = kind,
        outgoing = outgoing,
        body = body,
        sender = if (outgoing) null else "Ada Lovelace",
        senderColor = 0xFF6750A4.toInt(),
        senderAvatar = null,
        timestamp = now - minutesAgo * 60_000L,
        timeLabel = "12:%02d".format((60 - minutesAgo % 60) % 60),
        delivery = if (outgoing) delivery else Delivery.NONE,
        encrypted = true,
        verified = !outgoing,
        edited = edited,
        reactions = reactions,
        correctable = outgoing,
    )

    private val messages =
        listOf(
            msg(1, "Morning! Did you get a chance to look at the new UI?", false, 1600),
            msg(2, "Yes — the shapes are wild 🤩", true, 1590),
            msg(3, "Ada Lovelace called you", false, 1500, kind = MessageKind.CALL),
            msg(4, "Okay so I pushed the expressive theme. The bubbles now group by sender and time.", false, 42),
            msg(5, "Also check https://m3.material.io for the spec", false, 41),
            msg(6, "Looks great on my phone", true, 30, reactions = listOf(Reaction("❤️", 2, false), Reaction("👍", 1, true))),
            msg(7, "Shipping the nightly tonight", true, 29, edited = true),
            msg(8, "🚀", true, 28, kind = MessageKind.EMOJI, delivery = Delivery.RECEIVED),
            msg(9, "> Shipping the nightly tonight\nPerfect, I'll test it right away", false, 5),
        )

    private val header =
        ChatHeader(
            uuid = "c1",
            title = "Ada Lovelace",
            subtitle = "online",
            isGroup = false,
            avatar = null,
            avatarColor = 0xFF6750A4.toInt(),
            encryption = Encryption.OMEMO,
            canCall = true,
            muted = false,
            pinned = true,
            draft = "",
            typing = false,
            accountJid = "me@example.org",
            address = "ada@example.org",
            blocked = false,
        )

    @Test
    fun welcome() = snap("01_welcome") { WelcomeScreen({}, {}) }

    @Test
    fun login() =
        snap("02_login") {
            LoginScreen(false, LoginUiState(address = "me@example.org", password = "secret", connecting = true, statusText = "Connecting…"), {}, {}, {})
        }

    @Test
    fun chatList() =
        snap("03_chat_list") {
            ChatListScreen(ChatListState(chats, listOf(account), loaded = true), {}, {}, {}, {}, {}, {}, { _, _ -> }, {})
        }

    @Test
    fun chatListEmpty() =
        snap("04_chat_list_empty") {
            ChatListScreen(ChatListState(emptyList(), listOf(account), loaded = true), {}, {}, {}, {}, {}, {}, { _, _ -> }, {})
        }

    @Test
    fun chatFeatures() =
        snap("13_chat_features") {
            val features =
                listOf(
                    msg(40, "Are we still on for the demo tomorrow?", false, 30),
                    msg(41, "Yes! @Ada bring the slides", true, 25).copy(
                        replyTo = ReplyPreview("m40", "Ada Lovelace", "Are we still on for the demo tomorrow?"),
                        mentions = listOf(5..7),
                    ),
                    msg(42, "", false, 20).copy(retracted = true),
                    msg(43, "The ending is a twist", false, 15).copy(spoiler = "Film ending"),
                    msg(44, "Can't wait", true, 10).copy(replyTo = ReplyPreview("m43", "Ada Lovelace", "The ending is a twist")),
                )
            ChatScreen("c2", ChatState(header, features, loaded = true), ChatCallbacks())
        }

    @Test
    fun chatTimeline() =
        snap("05_chat") {
            ChatScreen("c1", ChatState(header, messages, loaded = true), ChatCallbacks())
        }

    @Test
    fun newChat() =
        snap("06_new_chat") {
            NewChatScreen(
                contacts =
                    chats.filterNot { it.isGroup }.map {
                        val address = it.title.lowercase().replace(' ', '.') + "@example.org"
                        ContactItem("a1", address, it.title, address, false, it.presence, null, it.avatarColor)
                    },
                accounts = listOf(account),
                onBack = {},
                onContact = {},
                onAddContact = { _, _ -> },
                onJoinGroup = { _, _ -> },
            )
        }

    @Test
    fun profile() =
        snap("07_profile") {
            ProfileScreen(
                ContactProfile(
                    accountUuid = "a1",
                    address = "ada@example.org",
                    name = "Ada Lovelace",
                    statusMessage = "Writing the first program",
                    presence = Presence.ONLINE,
                    lastSeen = null,
                    avatar = null,
                    avatarColor = 0xFF6750A4.toInt(),
                    inRoster = true,
                    blocked = false,
                    groups = emptyList(),
                    fingerprints =
                        listOf(
                            Fingerprint("05a1b2c3 d4e5f607 18293a4b 5c6d7e8f 90a1b2c3 d4e5f607 18293a4b 5c6d7e8f", trusted = true, verified = true, active = true),
                            Fingerprint("1f2e3d4c 5b6a7988 1f2e3d4c 5b6a7988 1f2e3d4c 5b6a7988 1f2e3d4c 5b6a7988", trusted = false, verified = false, active = true),
                        ),
                    conversationUuid = "c1",
                    isGroup = false,
                ),
                {}, {}, {}, {}, {}, {}, {},
                card =
                    listOf(
                        CardLine(R.string.m3_full_name, "Augusta Ada King", Icons.Rounded.Person),
                        CardLine(R.string.m3_organisation, "Analyst · Analytical Engine Society", Icons.Rounded.Work),
                        CardLine(R.string.m3_email, "ada@example.org", Icons.Rounded.Email),
                    ),
            )
        }

    @Test
    fun accounts() =
        snap("08_accounts") {
            AccountsScreen(
                listOf(account, account.copy(uuid = "a2", jid = "work@corp.example", online = false, error = true, statusLabel = "Unauthorized")),
                {}, {}, {}, { _, _ -> },
            )
        }

    @Test
    fun settings() = snap("09_settings") { SettingsRoute({}, {}) }

    @Test
    fun settingsAppearance() = snap("10_settings_appearance") { SettingsPageRoute(SettingsSection.APPEARANCE, onBack = {}) }

    @Test
    fun settingsPrivacy() = snap("11_settings_privacy") { SettingsPageRoute(SettingsSection.PRIVACY, onBack = {}) }

    @Test
    fun about() = snap("12_about") { AboutRoute {} }

    @Test
    fun settingsSecurity() = snap("13_settings_security") { SettingsPageRoute(SettingsSection.SECURITY, onBack = {}) }

    @Test
    fun settingsNotifications() = snap("14_settings_notifications") { SettingsPageRoute(SettingsSection.NOTIFICATIONS, onBack = {}) }

    @Test
    fun settingsBackup() = snap("15_settings_backup") { SettingsPageRoute(SettingsSection.BACKUP, onBack = {}) }

    @Test
    fun keys() =
        snap("16_keys") {
            eu.siacs.conversations.m3.ui.screens.KeysScreen(
                state =
                    eu.siacs.conversations.m3.model.KeysState(
                        accountUuid = "a",
                        address = "juliet@example.org",
                        self = false,
                        ownOmemo = null,
                        devices =
                            listOf(
                                eu.siacs.conversations.m3.model.DeviceKey(
                                    "05aa", "a1b2c3d4 e5f60718 293a4b5c 6d7e8f90 a1b2c3d4 e5f60718 293a4b5c 6d7e8f90",
                                    eu.siacs.conversations.m3.model.KeyTrust.VERIFIED, true,
                                ),
                                eu.siacs.conversations.m3.model.DeviceKey(
                                    "05bb", "0f1e2d3c 4b5a6978 8796a5b4 c3d2e1f0 0f1e2d3c 4b5a6978 8796a5b4 c3d2e1f0",
                                    eu.siacs.conversations.m3.model.KeyTrust.UNDECIDED, true,
                                ),
                                eu.siacs.conversations.m3.model.DeviceKey(
                                    "05cc", "99887766 55443322 11009988 77665544 33221100 99887766 55443322 11009988",
                                    eu.siacs.conversations.m3.model.KeyTrust.TRUSTED, false,
                                ),
                            ),
                        omemo2 = true,
                        ox = "3A7F 21C9 0B44 E5D2 9C10 77AB 4E6F 0D3B 82C5 19FA",
                        oxChanged = "7B10 9EE2 54CA 0F81 33D9 A6B2 C47E 1F05 9D6A 280C",
                    ),
                busy = false,
                callbacks = eu.siacs.conversations.m3.ui.screens.KeysCallbacks(),
                onBack = {},
            )
        }

    @Test
    fun groupSettings() =
        snap("17_group_settings") {
            eu.siacs.conversations.m3.ui.screens.GroupSettingsScreen(
                settings =
                    eu.siacs.conversations.m3.model.GroupSettings(
                        name = "Balcony club",
                        subject = "Moonlit plans and rooftop gardening",
                        canEditName = true,
                        canEditSubject = true,
                        privateGroup = true,
                        owner = true,
                        options =
                            listOf(
                                eu.siacs.conversations.m3.model.GroupOption("Allow participants to edit the topic", true),
                                eu.siacs.conversations.m3.model.GroupOption("Allow participants to invite others", false),
                            ),
                        notify = eu.siacs.conversations.m3.model.NotifyLevel.MENTIONS,
                    ),
                callbacks = eu.siacs.conversations.m3.ui.screens.GroupSettingsCallbacks(),
            )
        }

    @Test
    fun accountServer() =
        snap("18_account_server") {
            fun f(label: Int, on: Boolean, value: String? = null) = eu.siacs.conversations.m3.model.ServerFeature(label, value, on)
            eu.siacs.conversations.m3.ui.screens.AccountServerScreen(
                info =
                    eu.siacs.conversations.m3.model.ServerInfo(
                        connected = true,
                        sessionEstablished = "2 hours ago",
                        loginMechanism = "HT-SHA-256-ENDP",
                        stanzas = "1204 / 377",
                        features =
                            listOf(
                                f(R.string.server_info_carbon_messages, true),
                                f(R.string.server_info_mam, true),
                                f(R.string.server_info_stream_management, true),
                                f(R.string.server_info_bind2, false),
                                f(R.string.server_info_http_upload, true, "100 MB"),
                            ),
                        canWipeDevices = true,
                    ),
                callbacks = eu.siacs.conversations.m3.ui.screens.AccountServerCallbacks(),
            )
        }

    @Test
    fun blocklist() =
        snap("19_blocklist") {
            eu.siacs.conversations.m3.ui.screens.BlocklistScreen(
                blocked = listOf("spam.example", "tybalt@example.org"),
                onBack = {},
                onBlock = {},
                onUnblock = {},
            )
        }

    @Test
    fun restore() =
        snap("20_restore") {
            eu.siacs.conversations.m3.ui.screens.RestoreScreen(files = emptyList(), restoring = false, onBack = {}, onPick = {}, onOpenFile = {})
        }

    @Test
    fun share() =
        snap("21_share") {
            eu.siacs.conversations.m3.ui.screens.ShareScreen(
                payload =
                    eu.siacs.conversations.m3.model.SharePayload(
                        uris = listOf(android.net.Uri.parse("content://media/1"), android.net.Uri.parse("content://media/2")),
                    ),
                targets = eu.siacs.conversations.m3.ui.screens.ShareTargets(chats = chats),
                onBack = {},
                onChat = {},
                onContact = {},
            )
        }
}
