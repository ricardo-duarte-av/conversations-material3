package eu.siacs.conversations.m3.nav

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import eu.siacs.conversations.m3.data.LocalXmppBridge
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.ui.LocalNavAnimatedScope
import eu.siacs.conversations.m3.ui.LocalSharedTransitionScope
import eu.siacs.conversations.m3.ui.screens.AboutRoute
import eu.siacs.conversations.m3.ui.screens.ShareRoute
import eu.siacs.conversations.m3.ui.screens.AccountDetailRoute
import eu.siacs.conversations.m3.ui.screens.KeysRoute
import eu.siacs.conversations.m3.ui.screens.SearchRoute
import eu.siacs.conversations.m3.ui.screens.RestoreRoute
import eu.siacs.conversations.m3.ui.screens.AccountServerRoute
import eu.siacs.conversations.m3.ui.screens.BlocklistRoute
import eu.siacs.conversations.m3.ui.screens.GroupSettingsRoute
import eu.siacs.conversations.m3.ui.screens.MediaBrowserRoute
import eu.siacs.conversations.m3.ui.screens.MediaFileRoute
import eu.siacs.conversations.m3.ui.screens.AccountsRoute
import eu.siacs.conversations.m3.ui.screens.GroupCallRoute
import eu.siacs.conversations.m3.ui.screens.ChatListRoute
import eu.siacs.conversations.m3.ui.screens.ChatRoute
import eu.siacs.conversations.m3.ui.screens.GroupInfoRoute
import eu.siacs.conversations.m3.ui.screens.LoadingScreen
import eu.siacs.conversations.m3.ui.screens.LoginRoute
import eu.siacs.conversations.m3.ui.screens.MediaViewerRoute
import eu.siacs.conversations.m3.ui.screens.NewChatRoute
import eu.siacs.conversations.m3.ui.screens.ProfileRoute
import eu.siacs.conversations.m3.ui.screens.SettingsPageRoute
import eu.siacs.conversations.m3.ui.screens.SettingsRoute
import eu.siacs.conversations.m3.ui.screens.WelcomeScreen

/** M3 shared axis (X): the incoming screen slides in from the end while fading through. */
private fun sharedAxisForward(spatial: FiniteAnimationSpec<IntOffset>, effects: FiniteAnimationSpec<Float>): ContentTransform =
    (slideInHorizontally(spatial) { it / 5 } + fadeIn(effects)) togetherWith
        (slideOutHorizontally(spatial) { -it / 8 } + fadeOut(effects))

private fun sharedAxisBackward(spatial: FiniteAnimationSpec<IntOffset>, effects: FiniteAnimationSpec<Float>): ContentTransform =
    (slideInHorizontally(spatial) { -it / 8 } + fadeIn(effects)) togetherWith
        (slideOutHorizontally(spatial) { it / 5 } + fadeOut(effects))

/** Fade-through, used where a container transform carries the spatial motion. */
private fun fadeThrough(effects: FiniteAnimationSpec<Float>): ContentTransform =
    (fadeIn(effects) + scaleIn(initialScale = 0.96f)) togetherWith fadeOut(effects)

@Composable
fun AppNavigation(
    backStack: SnapshotStateList<Route>,
    controller: XmppController,
    onExit: () -> Unit,
) {
    val bridge = LocalXmppBridge.current
    val snackbarHostState = remember { SnackbarHostState() }
    val message by bridge.messages.collectAsState()
    LaunchedEffect(message) {
        val current = message ?: return@LaunchedEffect
        bridge.consumeMessage()
        snackbarHostState.showSnackbar(current.text)
    }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    val navigate: (Route) -> Unit = { route -> backStack.add(route) }
    val back: () -> Unit = {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) else onExit()
    }
    val replaceTop: (Route) -> Unit = { route ->
        if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex)
        backStack.add(route)
    }
    val resetTo: (Route) -> Unit = { route ->
        backStack.clear()
        backStack.add(route)
    }
    // a search hit: leave the search, and focus the message in its chat (reusing that chat if it is right below)
    val openMessage: (String, String) -> Unit = { conversationUuid, messageUuid ->
        if (backStack.lastOrNull() is Route.Search) backStack.removeAt(backStack.lastIndex)
        val top = backStack.lastOrNull()
        if (top is Route.Chat && top.uuid == conversationUuid) backStack.removeAt(backStack.lastIndex)
        backStack.add(Route.Chat(conversationUuid, messageUuid))
    }
    val containerMetadata =
        NavDisplay.transitionSpec { fadeThrough(effects) } +
            NavDisplay.popTransitionSpec { fadeThrough(effects) } +
            // the back gesture must preview the same transition the back action then runs
            NavDisplay.predictivePopTransitionSpec { _ -> fadeThrough(effects) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                NavDisplay(
                    backStack = backStack,
                    onBack = back,
                    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                    sharedTransitionScope = this,
                    transitionSpec = { sharedAxisForward(spatial, effects) },
                    popTransitionSpec = { sharedAxisBackward(spatial, effects) },
                    // without this Navigation 3 previews its own fade-and-shrink during the gesture
                    predictivePopTransitionSpec = { _ -> sharedAxisBackward(spatial, effects) },
                    entryProvider = { route ->
                        val metadata =
                            when (route) {
                                // screens that grow out of a card (or carry an avatar from the chat header): fade
                                // through, so the container transform alone moves them, both on back and while the
                                // back gesture previews it
                                is Route.Chat, is Route.Profile, is Route.GroupInfo, is Route.AccountDetail,
                                is Route.SettingsPage, Route.About,
                                -> containerMetadata
                                else -> emptyMap()
                            }
                        NavEntry(route, metadata = metadata) {
                            CompositionLocalProvider(LocalNavAnimatedScope provides LocalNavAnimatedContentScope.current) {
                                Screen(route, controller, navigate, back, replaceTop, resetTo, openMessage)
                            }
                        }
                    },
                )
            }
        }
        SnackbarHost(
            snackbarHostState,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = 80.dp),
        )
    }
}

@Composable
private fun Screen(
    route: Route,
    controller: XmppController,
    navigate: (Route) -> Unit,
    back: () -> Unit,
    replaceTop: (Route) -> Unit,
    resetTo: (Route) -> Unit,
    openMessage: (String, String) -> Unit,
) {
    when (route) {
        Route.Loading -> LoadingScreen()
        Route.Welcome ->
            WelcomeScreen(
                onLogin = { navigate(Route.Login(register = false)) },
                onRegister = { navigate(Route.Login(register = true)) },
                onRestore = { navigate(Route.Restore) },
            )
        is Route.Login ->
            LoginRoute(
                register = route.register,
                controller = controller,
                onBack = back,
                onDone = { resetTo(Route.Chats) },
            )
        Route.Chats -> ChatListRoute(controller = controller, navigate = navigate)
        is Route.Chat ->
            ChatRoute(
                uuid = route.uuid,
                controller = controller,
                onBack = back,
                navigate = navigate,
                focus = route.focus,
            )
        is Route.Search ->
            SearchRoute(
                conversationUuid = route.conversationUuid,
                controller = controller,
                onBack = back,
                openMessage = openMessage,
            )
        Route.NewChat ->
            NewChatRoute(
                controller = controller,
                onBack = back,
                openChat = { uuid -> replaceTop(Route.Chat(uuid)) },
            )
        is Route.Profile ->
            ProfileRoute(
                accountUuid = route.accountUuid,
                address = route.address,
                controller = controller,
                onBack = back,
                openChat = { uuid -> navigate(Route.Chat(uuid)) },
                openKeys = { navigate(Route.Keys(route.accountUuid, route.address)) },
            )
        is Route.Keys -> KeysRoute(accountUuid = route.accountUuid, address = route.address, controller = controller, onBack = back)
        is Route.GroupInfo -> GroupInfoRoute(uuid = route.uuid, controller = controller, onBack = back, navigate = navigate)
        is Route.GroupSettings ->
            GroupSettingsRoute(uuid = route.uuid, controller = controller, onBack = back, onDestroyed = { resetTo(Route.Chats) })
        is Route.GroupCall -> GroupCallRoute(uuid = route.uuid, controller = controller, onBack = back)
        is Route.Media -> MediaViewerRoute(uuid = route.uuid, messageUuid = route.messageUuid, controller = controller, onBack = back)
        is Route.MediaFile -> MediaFileRoute(path = route.path, mime = route.mime, controller = controller, onBack = back)
        is Route.MediaBrowser ->
            MediaBrowserRoute(
                conversationUuid = route.conversationUuid,
                controller = controller,
                onBack = back,
                openFile = { entry -> navigate(Route.MediaFile(entry.path, entry.mime)) },
            )
        Route.Accounts -> AccountsRoute(controller = controller, onBack = back, navigate = navigate)
        is Route.AccountDetail ->
            AccountDetailRoute(
                uuid = route.uuid,
                controller = controller,
                onBack = back,
                openKeys = { address -> navigate(Route.Keys(route.uuid, address)) },
                openServer = { navigate(Route.AccountServer(route.uuid)) },
            )
        is Route.AccountServer ->
            AccountServerRoute(accountUuid = route.uuid, controller = controller, onBack = back, openBlocklist = { navigate(Route.Blocklist(route.uuid)) })
        is Route.Blocklist -> BlocklistRoute(accountUuid = route.uuid, controller = controller, onBack = back)
        Route.Settings -> SettingsRoute(onBack = back, navigate = navigate)
        is Route.SettingsPage -> SettingsPageRoute(section = route.page, onBack = back, navigate = navigate)
        Route.Restore -> RestoreRoute(onBack = back, onRestored = {})
        is Route.Share ->
            ShareRoute(
                payload = route.payload,
                controller = controller,
                onBack = back,
                openChat = { uuid -> replaceTop(Route.Chat(uuid)) },
            )
        Route.About -> AboutRoute(onBack = back)
    }
}
