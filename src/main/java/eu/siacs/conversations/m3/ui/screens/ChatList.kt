package eu.siacs.conversations.m3.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum as OutlinedForum
import androidx.compose.material.icons.outlined.Groups as OutlinedGroups
import androidx.compose.material.icons.outlined.MarkChatUnread as OutlinedMarkChatUnread
import androidx.compose.material.icons.outlined.Person as OutlinedPerson
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AppBarWithSearch
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.Mappers
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.model.AccountItem
import eu.siacs.conversations.m3.model.ChatSummary
import eu.siacs.conversations.m3.model.Delivery
import eu.siacs.conversations.m3.nav.Route
import eu.siacs.conversations.m3.ui.SharedKeys
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import eu.siacs.conversations.m3.ui.components.AppBottomSheet
import eu.siacs.conversations.m3.ui.components.Avatar
import eu.siacs.conversations.m3.ui.components.EmptyState
import eu.siacs.conversations.m3.ui.components.PresenceDot
import eu.siacs.conversations.m3.ui.containerTransform
import eu.siacs.conversations.m3.ui.sharedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import eu.siacs.conversations.m3.ui.components.SectionLabel
import kotlinx.coroutines.withContext

enum class ChatFilter { ALL, UNREAD, GROUPS, PEOPLE }

data class ChatListState(
    val chats: List<ChatSummary> = emptyList(),
    val accounts: List<AccountItem> = emptyList(),
    val loaded: Boolean = false,
)

@Composable
fun ChatListRoute(controller: XmppController, navigate: (Route) -> Unit) {
    val context = LocalContext.current
    val service by rememberService()
    val revision by rememberRevision()
    val state by
        produceState(ChatListState(), service, revision) {
            val s = service ?: return@produceState
            value =
                withContext(Dispatchers.Default) {
                    try {
                        ChatListState(
                            chats = Mappers.chatList(context, s),
                            accounts = s.accounts.map { Mappers.accountItem(context, it) },
                            loaded = true,
                        )
                    } catch (_: RuntimeException) {
                        value
                    }
                }
        }
    ChatListScreen(
        state = state,
        onOpenChat = { navigate(Route.Chat(it)) },
        onNewChat = { navigate(Route.NewChat) },
        onSettings = { navigate(Route.Settings) },
        onAccounts = { navigate(Route.Accounts) },
        onArchive = controller::archive,
        onTogglePin = controller::togglePinned,
        onMute = controller::mute,
        onReconnect = { uuid -> controller.setAccountEnabled(uuid, true) },
        searchMessages = { query -> controller.searchMessages(query) },
        onOpenMessage = { hit -> navigate(Route.Chat(hit.conversationUuid, hit.messageUuid)) },
        onAddContact = { account, address -> controller.addContact(account, address)?.let { navigate(Route.Chat(it)) } },
        onJoinGroup = { account, address -> controller.joinChannel(account, address)?.let { navigate(Route.Chat(it)) } },
    )
}

@Composable
fun ChatListScreen(
    state: ChatListState,
    onOpenChat: (String) -> Unit,
    onNewChat: () -> Unit,
    onSettings: () -> Unit,
    onAccounts: () -> Unit,
    onArchive: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onMute: (String, Long) -> Unit,
    onReconnect: (String) -> Unit,
    searchMessages: suspend (String) -> List<eu.siacs.conversations.m3.model.SearchHit> = { emptyList() },
    onOpenMessage: (eu.siacs.conversations.m3.model.SearchHit) -> Unit = {},
    onAddContact: (account: String, address: String) -> Unit = { _, _ -> },
    onJoinGroup: (account: String, address: String) -> Unit = { _, _ -> },
) {
    var filter by rememberSaveable { mutableStateOf(ChatFilter.ALL) }
    var addDialog by rememberSaveable { mutableStateOf<AddDialog?>(null) }
    var fabExpanded by rememberSaveable { mutableStateOf(false) }
    var sheetFor by remember { mutableStateOf<ChatSummary?>(null) }
    val listState = rememberLazyListState()
    val searchBarState = rememberSearchBarState()
    val searchText = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    val fabVisible by remember { derivedStateOf { listState.firstVisibleItemIndex < 3 || !listState.isScrollInProgress } }

    val filtered =
        remember(state.chats, filter) {
            when (filter) {
                ChatFilter.ALL -> state.chats
                ChatFilter.UNREAD -> state.chats.filter { it.unread > 0 }
                ChatFilter.GROUPS -> state.chats.filter { it.isGroup }
                ChatFilter.PEOPLE -> state.chats.filter { !it.isGroup }
            }
        }
    val pinned = filtered.filter { it.pinned }
    val others = filtered.filterNot { it.pinned }
    val problem = state.accounts.firstOrNull { it.enabled && !it.online }

    val inputField: @Composable () -> Unit = {
        SearchBarDefaults.InputField(
            textFieldState = searchText,
            searchBarState = searchBarState,
            onSearch = {},
            placeholder = { Text(stringResource(R.string.m3_search_chats)) },
            leadingIcon = {
                if (searchBarState.currentValue == SearchBarValue.Expanded) {
                    IconButton(onClick = { scope.launch { searchBarState.animateToCollapsed() } }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.m3_cancel))
                    }
                } else {
                    Icon(Icons.Rounded.Search, null)
                }
            },
        )
    }

    Scaffold(
        topBar = {
            AppBarWithSearch(
                state = searchBarState,
                inputField = inputField,
                actions = {
                    IconButton(onClick = onSettings, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Settings, stringResource(R.string.m3_settings))
                    }
                    val me = state.accounts.firstOrNull()
                    if (me != null) {
                        IconButton(onClick = onAccounts, shapes = IconButtonDefaults.shapes()) {
                            Avatar(me.avatar, me.displayName, me.avatarColor, size = 32.dp)
                        }
                    }
                },
            )
            ExpandedFullScreenSearchBar(state = searchBarState, inputField = inputField) {
                val query = searchText.text.toString().trim()
                val results =
                    remember(query, state.chats) {
                        if (query.isEmpty()) {
                            emptyList()
                        } else {
                            state.chats.filter {
                                it.title.contains(query, ignoreCase = true) || it.preview.contains(query, ignoreCase = true)
                            }
                        }
                    }
                val messageHits by
                    androidx.compose.runtime.produceState<List<eu.siacs.conversations.m3.model.SearchHit>>(emptyList(), query) {
                        value = emptyList()
                        if (query.length >= 2) {
                            kotlinx.coroutines.delay(300)
                            value = searchMessages(query)
                        }
                    }
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    itemsIndexed(results, key = { _, chat -> "search-" + chat.uuid }) { _, chat ->
                        ListItem(
                            headlineContent = { Text(chat.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(chat.preview, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingContent = { Avatar(chat.avatar, chat.title, chat.avatarColor, size = 40.dp, isGroup = chat.isGroup) },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            modifier =
                                Modifier.clickable {
                                    scope.launch { searchBarState.animateToCollapsed() }
                                    onOpenChat(chat.uuid)
                                },
                        )
                    }
                    if (messageHits.isNotEmpty()) {
                        item(key = "search-messages-label") { SectionLabel(stringResource(R.string.m3_search_messages_section)) }
                        itemsIndexed(messageHits, key = { _, hit -> "hit-" + hit.messageUuid }) { index, hit ->
                            SearchHitRow(
                                hit,
                                query,
                                showTitle = true,
                                index = index,
                                count = messageHits.size,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                scope.launch { searchBarState.animateToCollapsed() }
                                onOpenMessage(hit)
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            val unreadChats = state.chats.count { it.unread > 0 }
            ShortNavigationBar {
                ChatFilter.entries.forEach { f ->
                    val selected = filter == f
                    val (label, selectedIcon, icon) =
                        when (f) {
                            ChatFilter.ALL -> Triple(R.string.m3_filter_all, Icons.Rounded.Forum, Icons.Outlined.OutlinedForum)
                            ChatFilter.UNREAD -> Triple(R.string.m3_filter_unread, Icons.Rounded.MarkChatUnread, Icons.Outlined.OutlinedMarkChatUnread)
                            ChatFilter.GROUPS -> Triple(R.string.m3_filter_groups, Icons.Rounded.Groups, Icons.Outlined.OutlinedGroups)
                            ChatFilter.PEOPLE -> Triple(R.string.m3_filter_people, Icons.Rounded.Person, Icons.Outlined.OutlinedPerson)
                        }
                    ShortNavigationBarItem(
                        selected = selected,
                        onClick = { filter = f },
                        icon = {
                            if (f == ChatFilter.UNREAD && unreadChats > 0) {
                                BadgedBox(badge = { Badge { Text(unreadChats.toString()) } }) {
                                    Icon(if (selected) selectedIcon else icon, null)
                                }
                            } else {
                                Icon(if (selected) selectedIcon else icon, null)
                            }
                        },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
        },
        floatingActionButton = {
            val newConversationLabel = stringResource(R.string.m3_new_conversation)
            FloatingActionButtonMenu(
                expanded = fabExpanded,
                button = {
                    ToggleFloatingActionButton(
                        checked = fabExpanded,
                        onCheckedChange = { fabExpanded = it },
                        modifier =
                            Modifier.semantics { contentDescription = newConversationLabel }
                                .graphicsLayer {
                                    val visible = if (fabVisible || fabExpanded) 1f else 0f
                                    alpha = visible
                                    scaleX = 0.6f + 0.4f * visible
                                    scaleY = 0.6f + 0.4f * visible
                                },
                    ) {
                        val progress = checkedProgress
                        val icon = if (progress > 0.5f) Icons.Rounded.Close else Icons.Rounded.Edit
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = with(ToggleFloatingActionButtonDefaults) { Modifier.animateIcon({ progress }) },
                        )
                    }
                },
            ) {
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabExpanded = false
                        onNewChat()
                    },
                    text = { Text(stringResource(R.string.m3_new_chat)) },
                    icon = { Icon(Icons.AutoMirrored.Rounded.Chat, null) },
                )
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabExpanded = false
                        addDialog = AddDialog.CONTACT
                    },
                    text = { Text(stringResource(R.string.m3_add_contact)) },
                    icon = { Icon(Icons.Rounded.PersonAdd, null) },
                )
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabExpanded = false
                        addDialog = AddDialog.GROUP
                    },
                    text = { Text(stringResource(R.string.m3_join_group)) },
                    icon = { Icon(Icons.Rounded.GroupAdd, null) },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            AnimatedVisibility(
                visible = problem != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                if (problem != null) ConnectionBanner(problem, onReconnect)
            }
            when {
                !state.loaded ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(64.dp)) }
                filtered.isEmpty() ->
                    EmptyState(
                        icon = Icons.Rounded.Forum,
                        title = stringResource(R.string.m3_no_chats_title),
                        body = stringResource(R.string.m3_no_chats_body),
                        action = {
                            TextButton(onClick = onNewChat) { Text(stringResource(R.string.m3_new_chat)) }
                        },
                    )
                else ->
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = padding.calculateBottomPadding() + 96.dp),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (pinned.isNotEmpty()) {
                            item(key = "pinned-header") { GroupHeader(stringResource(R.string.m3_pinned)) }
                            itemsIndexed(pinned, key = { _, c -> c.uuid }) { index, chat ->
                                SwipeableChatRow(
                                    chat, index, pinned.size, onOpenChat, onArchive, onTogglePin,
                                    onLongClick = { sheetFor = chat },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                            item(key = "others-header") { GroupHeader(stringResource(R.string.m3_chats)) }
                        }
                        itemsIndexed(others, key = { _, c -> c.uuid }) { index, chat ->
                            SwipeableChatRow(
                                chat, index, others.size, onOpenChat, onArchive, onTogglePin,
                                onLongClick = { sheetFor = chat },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
            }
        }
    }

    val sheetChat = sheetFor
    if (sheetChat != null) {
        ChatActionsSheet(
            chat = sheetChat,
            onDismiss = { sheetFor = null },
            onTogglePin = { onTogglePin(sheetChat.uuid) },
            onArchive = { onArchive(sheetChat.uuid) },
            onMute = { seconds -> onMute(sheetChat.uuid, seconds) },
        )
    }
    val adding = addDialog
    if (adding != null) {
        AddressDialog(
            group = adding == AddDialog.GROUP,
            accounts = state.accounts.filter { it.enabled },
            onDismiss = { addDialog = null },
            onConfirm = { account, address ->
                addDialog = null
                if (adding == AddDialog.GROUP) onJoinGroup(account, address) else onAddContact(account, address)
            },
        )
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun ConnectionBanner(account: AccountItem, onReconnect: (String) -> Unit) {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (account.error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
            ),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (account.error) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            } else {
                LoadingIndicator(Modifier.size(32.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(account.jid, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(account.statusLabel, style = MaterialTheme.typography.bodyMedium)
            }
            if (account.error) {
                TextButton(onClick = { onReconnect(account.uuid) }) { Text(stringResource(R.string.m3_reconnect)) }
            }
        }
    }
}

@Composable
private fun SwipeableChatRow(
    chat: ChatSummary,
    index: Int,
    count: Int,
    onOpenChat: (String) -> Unit,
    onArchive: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        onDismiss = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> onArchive(chat.uuid)
                SwipeToDismissBoxValue.StartToEnd -> {
                    onTogglePin(chat.uuid)
                    scope.launch { dismissState.reset() }
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val color by
                animateColorAsState(
                    when (direction) {
                        SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.secondaryContainer
                        SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.tertiaryContainer
                        SwipeToDismissBoxValue.Settled -> MaterialTheme.colorScheme.surfaceContainer
                    },
                    label = "swipe",
                )
            val iconScale by animateFloatAsState(if (dismissState.progress > 0.3f) 1.2f else 0.9f, label = "swipeIcon")
            Row(
                Modifier.fillMaxSize().clip(MaterialTheme.shapes.extraLarge).background(color).padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement =
                    if (direction == SwipeToDismissBoxValue.EndToStart) Arrangement.End else Arrangement.Start,
            ) {
                val icon = if (direction == SwipeToDismissBoxValue.EndToStart) Icons.Rounded.Archive else Icons.Rounded.PushPin
                Icon(icon, null, Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale })
            }
        },
    ) {
        SegmentedListItem(
            onClick = { onOpenChat(chat.uuid) },
            onLongClick = onLongClick,
            shapes = shapes,
            colors = segmentedContainerColors(),
            modifier = Modifier.containerTransform(SharedKeys.chatContainer(chat.uuid), shapes.shape),
            leadingContent = {
                Box {
                    Avatar(
                        chat.avatar,
                        chat.title,
                        chat.avatarColor,
                        size = 52.dp,
                        isGroup = chat.isGroup,
                        modifier = Modifier.sharedItem(SharedKeys.chatAvatar(chat.uuid)),
                    )
                    PresenceDot(chat.presence, Modifier.align(Alignment.BottomEnd))
                }
            },
            supportingContent = { ChatPreview(chat) },
            trailingContent = { ChatTrailing(chat) },
        ) {
            Text(
                chat.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style =
                    if (chat.unread > 0) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun ChatPreview(chat: ChatSummary) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            chat.typing ->
                Text(
                    stringResource(R.string.m3_typing),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMediumEmphasized,
                    maxLines = 1,
                )
            chat.hasDraft -> {
                Text(
                    stringResource(R.string.m3_draft) + ": ",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(chat.preview, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
            else -> {
                if (chat.outgoing) {
                    DeliveryIcon(chat.delivery, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    chat.preview,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontStyle = if (chat.previewIsStatus) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (chat.unread > 0) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (chat.unread > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ChatTrailing(chat: ChatSummary) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            chat.timeLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (chat.unread > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (chat.muted) {
                Icon(Icons.Rounded.NotificationsOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (chat.pinned) {
                Icon(Icons.Rounded.PushPin, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (chat.unread > 0) {
                Badge(
                    containerColor = if (chat.muted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(if (chat.unread > 99) "99+" else chat.unread.toString())
                }
            }
        }
    }
}

@Composable
fun DeliveryIcon(
    delivery: Delivery,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    readTint: Color = MaterialTheme.colorScheme.primary,
) {
    val (icon, color) =
        when (delivery) {
            Delivery.PENDING -> Icons.Rounded.Schedule to tint
            Delivery.SENT -> Icons.Rounded.Done to tint
            Delivery.RECEIVED -> Icons.Rounded.DoneAll to tint
            Delivery.READ -> Icons.Rounded.DoneAll to readTint
            Delivery.FAILED -> Icons.Rounded.ErrorOutline to MaterialTheme.colorScheme.error
            Delivery.NONE -> return
        }
    Icon(icon, null, modifier, tint = color)
}

@Composable
private fun ChatActionsSheet(
    chat: ChatSummary,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onArchive: () -> Unit,
    onMute: (Long) -> Unit,
) {
    AppBottomSheet(onDismiss = onDismiss) {
        Column {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(chat.avatar, chat.title, chat.avatarColor, size = 48.dp, isGroup = chat.isGroup)
                Spacer(Modifier.width(16.dp))
                Text(chat.title, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(8.dp))
            val items =
                buildList<Triple<androidx.compose.ui.graphics.vector.ImageVector, Int, () -> Unit>> {
                    add(Triple(Icons.Rounded.PushPin, if (chat.pinned) R.string.m3_unpin else R.string.m3_pin, onTogglePin))
                    if (chat.muted) {
                        add(Triple(Icons.Rounded.NotificationsOff, R.string.m3_unmute, { onMute(0L) }))
                    } else {
                        add(Triple(Icons.Rounded.NotificationsOff, R.string.m3_mute_1h, { onMute(3600L) }))
                        add(Triple(Icons.Rounded.NotificationsOff, R.string.m3_mute_8h, { onMute(8 * 3600L) }))
                        add(Triple(Icons.Rounded.NotificationsOff, R.string.m3_mute_forever, { onMute(-1L) }))
                    }
                    add(Triple(Icons.Rounded.Archive, R.string.m3_archive, onArchive))
                }
            items.forEachIndexed { index, (icon, label, action) ->
                SegmentedListItem(
                    onClick = {
                        action()
                        onDismiss()
                    },
                    shapes = ListItemDefaults.segmentedShapes(index, items.size),
                    colors = segmentedContainerColors(),
                    leadingContent = { Icon(icon, null) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
                ) {
                    val text = stringResource(label)
                    val isMuteOption = label in setOf(R.string.m3_mute_1h, R.string.m3_mute_8h, R.string.m3_mute_forever)
                    Text(if (isMuteOption) stringResource(R.string.m3_mute) + " · " + text else text)
                }
            }
        }
    }
}
