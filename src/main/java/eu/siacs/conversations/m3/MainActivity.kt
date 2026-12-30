package eu.siacs.conversations.m3

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import eu.siacs.conversations.AppSettings
import eu.siacs.conversations.entities.Account
import eu.siacs.conversations.m3.data.LocalXmppBridge
import eu.siacs.conversations.m3.data.XmppBridge
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.model.SharePayload
import eu.siacs.conversations.m3.nav.AppNavigation
import eu.siacs.conversations.m3.nav.Route
import eu.siacs.conversations.m3.theme.ConversationsTheme
import eu.siacs.conversations.m3.theme.LocalThemePrefs
import eu.siacs.conversations.m3.theme.ThemePrefs
import eu.siacs.conversations.m3.ui.components.LocalAvatarLoader
import eu.siacs.conversations.m3.ui.components.ServiceAvatarLoader
import eu.siacs.conversations.services.XmppConnectionService
import eu.siacs.conversations.ui.ConversationsActivity

/**
 * Single-activity host of the Material 3 Expressive UI. Extends the legacy [XmppActivity] so the
 * XMPP service binding, listener registration and helper dialogs keep working unchanged.
 */
open class MainActivity :
    eu.siacs.conversations.ui.XmppActivity(),
    XmppConnectionService.OnConversationUpdate,
    XmppConnectionService.OnAccountUpdate,
    XmppConnectionService.OnRosterUpdate,
    XmppConnectionService.OnMucRosterUpdate,
    XmppConnectionService.OnShowErrorToast {

    val bridge = XmppBridge()
    val controller by lazy { XmppController(this, bridge) }
    val backStack = mutableStateListOf<Route>(Route.Loading)
    private val themePrefs = mutableStateOf(ThemePrefs(0, true))
    private var pendingIntent: Intent? = null

    /** Set by [BubbleActivity]: the one conversation this window shows. */
    protected open val bubbleConversation: String?
        get() = null
    private var pendingPermissionAction: (() -> Unit)? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val action = pendingPermissionAction
            pendingPermissionAction = null
            if (result.values.all { it }) action?.invoke()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        themePrefs.value = readThemePrefs()
        if (savedInstanceState == null && bubbleConversation == null) pendingIntent = intent
        val avatarLoader = ServiceAvatarLoader(bridge)
        setContent {
            CompositionLocalProvider(
                LocalXmppBridge provides bridge,
                LocalAvatarLoader provides avatarLoader,
                LocalThemePrefs provides themePrefs.value,
            ) {
                ConversationsTheme {
                    AppNavigation(
                        backStack = backStack,
                        controller = controller,
                        onExit = { finish() },
                    )
                }
            }
        }
        if (savedInstanceState == null && bubbleConversation == null) requestNotificationPermission()
    }

    /** Android 13+ hides every notification (messages, calls, push wake-ups) until this is granted. */
    private fun requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(permission)
        }
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun readThemePrefs(): ThemePrefs {
        val settings = AppSettings(this)
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
        return ThemePrefs(
            settings.desiredNightMode,
            settings.isDynamicColorsDesired,
            prefs.getBoolean(eu.siacs.conversations.m3.theme.AVATAR_COLORS_KEY, true),
            prefs.getBoolean(AppSettings.COLORFUL_CHAT_BUBBLES, resources.getBoolean(eu.siacs.conversations.R.bool.use_green_background)),
            prefs.getBoolean(AppSettings.SHOW_AVATARS_11, resources.getBoolean(eu.siacs.conversations.R.bool.show_avatars)),
            prefs.getBoolean(AppSettings.LARGE_FONT, resources.getBoolean(eu.siacs.conversations.R.bool.large_font)),
        )
    }

    fun refreshThemePrefs() {
        themePrefs.value = readThemePrefs()
    }

    override fun onResume() {
        super.onResume()
        eu.siacs.conversations.ui.util.SettingsUtils.applyScreenshotSetting(this)
        refreshThemePrefs()
    }

    override fun onStart() {
        super.onStart()
        refreshThemePrefs()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (bubbleConversation != null) return
        setIntent(intent)
        pendingIntent = intent
        if (xmppConnectionServiceBound) handlePendingIntent()
    }

    override fun onBackendConnected() {
        val service = xmppConnectionService ?: return
        bridge.attach(service)
        routeForAccounts(service.accounts)
        handlePendingIntent()
    }

    private fun routeForAccounts(accounts: List<Account>) {
        val top = backStack.lastOrNull()
        val hasAccounts = accounts.isNotEmpty()
        when {
            !hasAccounts && top !is Route.Welcome && top !is Route.Login -> {
                backStack.clear()
                backStack.add(Route.Welcome)
            }
            hasAccounts && (top == Route.Loading || backStack.firstOrNull() == Route.Loading) -> {
                backStack.clear()
                backStack.add(bubbleConversation?.let { Route.Chat(it) } ?: Route.Chats)
            }
        }
    }

    private fun handlePendingIntent() {
        val intent = pendingIntent ?: return
        pendingIntent = null
        val service = xmppConnectionService ?: return
        if (service.accounts.isEmpty()) return
        val share = sharePayload(intent)
        val uuid = intent.getStringExtra(ConversationsActivity.EXTRA_CONVERSATION) ?: conversationFromAddress(intent)
        val conversation = uuid?.let { service.findConversationByUuidReliable(it) }
        if (conversation == null) {
            // shared from the system sheet without a direct-share target: pick the conversation
            if (share != null) {
                backStack.removeAll { it is Route.Share || it == Route.Loading || it == Route.Welcome }
                if (backStack.isEmpty()) backStack.add(Route.Chats)
                backStack.add(Route.Share(share))
            }
            return
        }
        if (share != null) controller.deliverShare(conversation.uuid, share)
        val chat = Route.Chat(conversation.uuid)
        if (backStack.lastOrNull() != chat) {
            backStack.removeAll { it is Route.Chat || it is Route.Share || it == Route.Loading || it == Route.Welcome }
            if (backStack.isEmpty()) backStack.add(Route.Chats)
            backStack.add(chat)
        }
    }

    /** A launcher or widget shortcut for a contact or group that has no conversation yet: `xmpp:address[?join]`. */
    private fun conversationFromAddress(intent: Intent): String? {
        val data = intent.data ?: return null
        if (intent.action != Intent.ACTION_VIEW || data.scheme != "xmpp") return null
        val accountJid = intent.getStringExtra("account") ?: return null
        val account =
            xmppConnectionService?.accounts?.firstOrNull { it.jid.asBareJid().toString() == accountJid } ?: return null
        val part = data.schemeSpecificPart ?: return null
        val address = part.substringBefore('?')
        return if (part.substringAfter('?', "").split(';').contains("join")) {
            controller.joinChannel(account.uuid, address)
        } else {
            controller.startChat(account.uuid, address)
        }
    }

    /** Text or files shared by another app (forwarded by the share target), or null. */
    private fun sharePayload(intent: Intent): SharePayload? {
        val uris =
            when (intent.action) {
                Intent.ACTION_SEND ->
                    listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
                Intent.ACTION_SEND_MULTIPLE ->
                    IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                else -> emptyList()
            }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
        if (uris.isEmpty() && text == null) return null
        return SharePayload(
            text = text.takeIf { uris.isEmpty() },
            uris = uris,
            asQuote = intent.getBooleanExtra(ConversationsActivity.EXTRA_AS_QUOTE, false),
        )
    }

    override fun refreshUiReal() {
        bridge.invalidate()
        xmppConnectionService?.let { routeForAccounts(it.accounts) }
    }

    override fun onConversationUpdate() = refreshUi()

    override fun onAccountUpdate() = refreshUi()

    override fun onRosterUpdate() = refreshUi()

    override fun onMucRosterUpdate() = refreshUi()

    override fun onShowErrorToast(resId: Int) {
        runOnUiThread { bridge.toast(getString(resId)) }
    }

    /** Runs [action] once all [permissions] are granted, asking the user if needed. */
    fun withPermissions(permissions: Array<String>, action: () -> Unit) {
        val missing =
            permissions.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            action()
        } else {
            pendingPermissionAction = action
            permissionLauncher.launch(missing.toTypedArray())
        }
    }
}
