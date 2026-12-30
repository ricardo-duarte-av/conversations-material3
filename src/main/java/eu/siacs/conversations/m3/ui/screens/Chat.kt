package eu.siacs.conversations.m3.ui.screens

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.MainActivity
import eu.siacs.conversations.m3.data.Mappers
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.model.ChatHeader
import eu.siacs.conversations.m3.model.Encryption
import eu.siacs.conversations.m3.model.MessageItem
import eu.siacs.conversations.m3.model.MessageKind
import eu.siacs.conversations.m3.nav.Route
import eu.siacs.conversations.m3.theme.AvatarTheme
import eu.siacs.conversations.m3.theme.LocalThemePrefs
import eu.siacs.conversations.m3.ui.SharedKeys
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import eu.siacs.conversations.m3.ui.components.AppBottomSheet
import eu.siacs.conversations.m3.ui.components.EmojiPickerSheet
import eu.siacs.conversations.m3.ui.components.RecentReactions
import eu.siacs.conversations.m3.ui.components.Avatar
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.containerTransform
import eu.siacs.conversations.m3.ui.sharedItem
import eu.siacs.conversations.ui.RecordingActivity
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Callbacks the chat screen can trigger. */
data class ChatCallbacks(
    val onBack: () -> Unit = {},
    val onSend: (String) -> Boolean = { false },
    val onDraftChanged: (String) -> Unit = {},
    val onOpenDetails: () -> Unit = {},
    val onCall: (Boolean) -> Unit = {},
    val onSetEncryption: (Encryption) -> Unit = {},
    val onMute: (Long) -> Unit = {},
    val onSearch: () -> Unit = {},
    val onMedia: () -> Unit = {},
    val onClearHistory: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onReact: (String, String) -> Unit = { _, _ -> },
    val onDownload: (String) -> Unit = {},
    val onOpen: (MessageItem) -> Unit = {},
    val onRetry: (String) -> Unit = {},
    val onCorrect: (String) -> String? = { null },
    val onCancelCorrection: () -> Unit = {},
    val onPickMedia: () -> Unit = {},
    val onPickFile: () -> Unit = {},
    val onTakePhoto: () -> Unit = {},
    val onRecordVoice: () -> Unit = {},
)

/** One row of the timeline. */
sealed interface TimelineRow {
    val key: String

    data class Day(val label: String, override val key: String) : TimelineRow

    data class Bubble(val message: MessageItem, val first: Boolean, val last: Boolean) : TimelineRow {
        override val key: String = message.uuid
    }
}

private const val GROUP_WINDOW_MS = 5 * 60 * 1000L

fun buildTimeline(messages: List<MessageItem>, today: String, yesterday: String): List<TimelineRow> {
    val rows = ArrayList<TimelineRow>(messages.size + 8)
    val now = System.currentTimeMillis()
    messages.forEachIndexed { index, message ->
        val previous = messages.getOrNull(index - 1)
        val next = messages.getOrNull(index + 1)
        if (previous == null || !Mappers.isSameDay(previous.timestamp, message.timestamp)) {
            val label =
                when {
                    Mappers.isSameDay(message.timestamp, now) -> today
                    Mappers.isSameDay(message.timestamp, now - 86_400_000L) -> yesterday
                    else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(message.timestamp))
                }
            rows += TimelineRow.Day(label, "day-${message.timestamp / 86_400_000L}-$index")
        }
        val first = previous == null || !sameGroup(previous, message)
        val last = next == null || !sameGroup(message, next)
        rows += TimelineRow.Bubble(message, first, last)
    }
    return rows
}

private fun sameGroup(a: MessageItem, b: MessageItem): Boolean =
    a.kind !in setOf(MessageKind.STATUS, MessageKind.CALL) &&
        b.kind !in setOf(MessageKind.STATUS, MessageKind.CALL) &&
        a.outgoing == b.outgoing &&
        a.sender == b.sender &&
        b.timestamp - a.timestamp < GROUP_WINDOW_MS &&
        Mappers.isSameDay(a.timestamp, b.timestamp)

data class ChatState(
    val header: ChatHeader? = null,
    val messages: List<MessageItem> = emptyList(),
    val loaded: Boolean = false,
)

@Composable
fun ChatRoute(uuid: String, controller: XmppController, onBack: () -> Unit, navigate: (Route) -> Unit) {
    val context = LocalContext.current
    val service by rememberService()
    val revision by rememberRevision()
    val state by
        produceState(ChatState(), service, revision, uuid) {
            val s = service ?: return@produceState
            val conversation = s.findConversationByUuid(uuid) ?: return@produceState
            value =
                withContext(Dispatchers.Default) {
                    try {
                        ChatState(
                            header = Mappers.chatHeader(context, conversation),
                            messages = Mappers.messages(context, s, conversation),
                            loaded = true,
                        )
                    } catch (_: RuntimeException) {
                        value
                    }
                }
        }

    DisposableEffect(uuid, service) {
        controller.setOpenConversation(uuid)
        onDispose { controller.setOpenConversation(null) }
    }
    val lastUuid = state.messages.lastOrNull()?.uuid
    LaunchedEffect(lastUuid) { controller.markRead(uuid, lastUuid) }

    var pendingPhoto by remember { mutableStateOf<File?>(null) }
    val mediaPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
            if (uris.isNotEmpty()) controller.attach(uuid, uris, asImage = true)
        }
    val filePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) controller.attach(uuid, uris, asImage = false)
        }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val file = pendingPhoto
            pendingPhoto = null
            if (ok && file != null) controller.attach(uuid, listOf(Uri.fromFile(file)), asImage = true)
        }
    val recorder =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data?.data
            if (data != null) controller.attach(uuid, listOf(data), asImage = false)
        }
    val activity = context as? MainActivity

    val header = state.header
    AvatarTheme(LocalThemePrefs.current.avatarColors, header?.avatar, header?.avatarColor ?: 0) {
    ChatScreen(
        uuid = uuid,
        state = state,
        callbacks =
            ChatCallbacks(
                onBack = onBack,
                onSend = { text -> controller.sendText(uuid, text) },
                onDraftChanged = { controller.saveDraft(uuid, it) },
                onOpenDetails = {
                    if (header != null) {
                        if (header.isGroup) {
                            navigate(Route.GroupInfo(uuid))
                        } else {
                            val account = controller.conversation(uuid)?.account?.uuid
                            if (account != null) navigate(Route.Profile(account, header.address))
                        }
                    }
                },
                onCall = { video -> controller.call(uuid, video) },
                onSetEncryption = { controller.setEncryption(uuid, it) },
                onMute = { controller.mute(uuid, it) },
                onSearch = { controller.openSearch(uuid) },
                onMedia = { controller.openMedia(uuid) },
                onClearHistory = { controller.clearHistory(uuid) },
                onLoadMore = {
                    val oldest = state.messages.firstOrNull()?.timestamp
                    if (oldest != null) controller.loadMore(uuid, oldest)
                },
                onReact = { messageUuid, emoji -> controller.toggleReaction(uuid, messageUuid, emoji) },
                onDownload = { controller.download(uuid, it) },
                onOpen = { message ->
                    val viewable = message.kind == MessageKind.IMAGE || message.kind == MessageKind.VIDEO || message.kind == MessageKind.AUDIO
                    if (message.kind == MessageKind.LOCATION) {
                        controller.openLocation(uuid, message.uuid)
                    } else if (viewable && message.attachment?.path != null) {
                        navigate(Route.Media(uuid, message.uuid))
                    } else {
                        controller.open(uuid, message.uuid)
                    }
                },
                onRetry = { controller.resend(uuid, it) },
                onCorrect = { controller.startCorrection(uuid, it) },
                onCancelCorrection = { controller.cancelCorrection(uuid) },
                onPickMedia = {
                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                },
                onPickFile = { filePicker.launch(arrayOf("*/*")) },
                onTakePhoto = {
                    val launch = {
                        val file = controller.newPhotoFile()
                        pendingPhoto = file
                        camera.launch(controller.uriForFile(file))
                    }
                    activity?.withPermissions(arrayOf(android.Manifest.permission.CAMERA)) { launch() } ?: launch()
                },
                onRecordVoice = {
                    val launch = { recorder.launch(Intent(context, RecordingActivity::class.java)) }
                    activity?.withPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO)) { launch() } ?: launch()
                },
            ),
    )
    }
}

@Composable
fun ChatScreen(uuid: String, state: ChatState, callbacks: ChatCallbacks) {
    val header = state.header
    val context = LocalContext.current
    val today = stringResource(R.string.m3_today)
    val yesterday = stringResource(R.string.m3_yesterday)
    val rows = remember(state.messages) { buildTimeline(state.messages, today, yesterday).asReversed() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable(uuid) { mutableStateOf<String?>(null) }
    if (draft == null && header != null) draft = header.draft
    var editing by rememberSaveable(uuid) { mutableStateOf(false) }
    var selected by remember { mutableStateOf<MessageItem?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val currentDraft by rememberUpdatedState(draft.orEmpty())
    DisposableEffect(uuid) { onDispose { callbacks.onDraftChanged(currentDraft) } }

    val atBottom by remember { derivedStateOf { listState.firstVisibleItemIndex <= 1 } }
    val reachedTop by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(reachedTop, rows.size) { if (reachedTop) callbacks.onLoadMore() }
    LaunchedEffect(rows.firstOrNull()?.key) { if (atBottom) listState.animateScrollToItem(0) }

    Scaffold(
        modifier = Modifier.containerTransform(SharedKeys.chatContainer(uuid), MaterialTheme.shapes.extraLarge),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            ChatTopBar(
                uuid = uuid,
                header = header,
                callbacks = callbacks,
                onClearHistory = { confirmClear = true },
            )
        },
        bottomBar = {
            Composer(
                text = draft.orEmpty(),
                encrypted = header?.encryption == Encryption.OMEMO,
                editing = editing,
                enabled = header?.blocked != true,
                onTextChange = { draft = it },
                onSend = {
                    if (callbacks.onSend(draft.orEmpty())) {
                        draft = ""
                        editing = false
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                },
                onCancelEdit = {
                    editing = false
                    draft = ""
                    callbacks.onCancelCorrection()
                },
                callbacks = callbacks,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (!state.loaded) {
                LoadingIndicator(Modifier.align(Alignment.Center).size(64.dp))
            }
            LazyColumn(
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (header?.typing == true) {
                    item(key = "typing") { TypingBubble(Modifier.animateItem()) }
                }
                items(rows, key = { it.key }, contentType = { it::class }) { row ->
                    when (row) {
                        is TimelineRow.Day -> DayChip(row.label, Modifier.animateItem())
                        is TimelineRow.Bubble ->
                            MessageRow(
                                row = row,
                                isGroup = header?.isGroup == true,
                                onLongPress = { selected = row.message },
                                callbacks = callbacks,
                                modifier = Modifier.animateItem(),
                            )
                    }
                }
            }
            AnimatedVisibility(
                visible = !atBottom,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) {
                SmallFloatingActionButton(onClick = { scope.launch { listState.animateScrollToItem(0) } }) {
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.m3_jump_to_bottom))
                }
            }
        }
    }

    val message = selected
    if (message != null) {
        MessageActionsSheet(
            message = message,
            onDismiss = { selected = null },
            onReact = { emoji -> callbacks.onReact(message.uuid, emoji) },
            onCopy = {
                val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("message", message.body))
            },
            onCorrect = {
                val body = callbacks.onCorrect(message.uuid)
                if (body != null) {
                    draft = body
                    editing = true
                }
            },
            onRetry = { callbacks.onRetry(message.uuid) },
            onDownload = { callbacks.onDownload(message.uuid) },
            onOpen = { callbacks.onOpen(message) },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            icon = { Icon(Icons.Rounded.DeleteSweep, null) },
            title = { Text(stringResource(R.string.m3_clear_history)) },
            text = { Text(stringResource(R.string.m3_clear_history_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    callbacks.onClearHistory()
                }) { Text(stringResource(R.string.m3_clear_history)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.m3_cancel)) } },
        )
    }
}

@Composable
private fun ChatTopBar(uuid: String, header: ChatHeader?, callbacks: ChatCallbacks, onClearHistory: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        navigationIcon = { BackButton(callbacks.onBack) },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = callbacks.onOpenDetails).padding(4.dp),
            ) {
                if (header != null) {
                    Avatar(
                        header.avatar,
                        header.title,
                        header.avatarColor,
                        size = 40.dp,
                        isGroup = header.isGroup,
                        modifier = Modifier.sharedItem(SharedKeys.chatAvatar(uuid)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            header.title,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        AnimatedContent(targetState = header.subtitle, label = "subtitle") { subtitle ->
                            if (subtitle != null) {
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color =
                                        if (header.typing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        actions = {
            if (header?.canCall == true) {
                IconButton(onClick = { callbacks.onCall(false) }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Call, stringResource(R.string.m3_voice_call))
                }
                IconButton(onClick = { callbacks.onCall(true) }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Videocam, stringResource(R.string.m3_video_call))
                }
            }
            Box {
                IconButton(onClick = { menu = true }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.MoreVert, null)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.large) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.m3_details)) },
                        leadingIcon = { Icon(Icons.Rounded.Info, null) },
                        onClick = {
                            menu = false
                            callbacks.onOpenDetails()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.m3_search_messages)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        onClick = {
                            menu = false
                            callbacks.onSearch()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.m3_media)) },
                        leadingIcon = { Icon(Icons.Rounded.PermMedia, null) },
                        onClick = {
                            menu = false
                            callbacks.onMedia()
                        },
                    )
                    HorizontalDivider()
                    val omemo = header?.encryption == Encryption.OMEMO
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(if (omemo) R.string.m3_encryption_none else R.string.m3_encryption_omemo))
                        },
                        leadingIcon = { Icon(if (omemo) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null) },
                        onClick = {
                            menu = false
                            callbacks.onSetEncryption(if (omemo) Encryption.NONE else Encryption.OMEMO)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(if (header?.muted == true) R.string.m3_unmute else R.string.m3_mute)) },
                        leadingIcon = { Icon(Icons.Rounded.NotificationsOff, null) },
                        onClick = {
                            menu = false
                            callbacks.onMute(if (header?.muted == true) 0L else -1L)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.m3_clear_history)) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) },
                        onClick = {
                            menu = false
                            onClearHistory()
                        },
                    )
                }
            }
        },
    )
}

@Composable
private fun DayChip(label: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
    }
}

/** Pulls the element up by [amount] so it overlaps what is above it, without leaving a gap below. */
private fun Modifier.overlapAbove(amount: androidx.compose.ui.unit.Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val shift = amount.roundToPx()
        layout(placeable.width, (placeable.height - shift).coerceAtLeast(0)) { placeable.place(0, -shift) }
    }

/** Expressive bubble shape: large radius, tightened on the sender side within a group. */
private fun bubbleShape(outgoing: Boolean, last: Boolean): Shape {
    // Sender-side top corner is always tight (the "tail"); inside a run of consecutive messages the
    // sender-side bottom corner of every message but the last tightens too, so the run reads as one.
    val big = 20.dp
    val small = 4.dp
    return if (outgoing) {
        RoundedCornerShape(topStart = big, topEnd = small, bottomEnd = if (last) big else small, bottomStart = big)
    } else {
        RoundedCornerShape(topStart = small, topEnd = big, bottomEnd = big, bottomStart = if (last) big else small)
    }
}

@Composable
private fun MessageRow(
    row: TimelineRow.Bubble,
    isGroup: Boolean,
    onLongPress: () -> Unit,
    callbacks: ChatCallbacks,
    modifier: Modifier = Modifier,
) {
    val message = row.message
    if (message.kind == MessageKind.STATUS || message.kind == MessageKind.CALL) {
        Box(modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (message.kind == MessageKind.CALL) {
                        Icon(Icons.Rounded.Call, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(message.body, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                }
            }
        }
        return
    }
    val outgoing = message.outgoing
    val showAvatar = isGroup && !outgoing
    Row(
        modifier.fillMaxWidth().padding(top = if (row.first) 8.dp else 2.dp),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (showAvatar) {
            Box(Modifier.width(40.dp)) {
                if (row.last) {
                    Avatar(message.senderAvatar, message.sender ?: "?", message.senderColor, size = 32.dp)
                }
            }
        }
        Column(
            horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 320.dp).weight(1f, fill = false),
        ) {
            if (showAvatar && row.first && message.sender != null) {
                Text(
                    message.sender,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(message.senderColor).copy(alpha = 1f).takeIf { message.senderColor != 0 } ?: MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
                )
            }
            Bubble(message, row.last, onLongPress, callbacks)
            if (message.reactions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp).overlapAbove(16.dp).zIndex(1f),
                ) {
                    message.reactions.forEach { reaction ->
                        Surface(
                            onClick = { callbacks.onReact(message.uuid, reaction.emoji) },
                            shape = CircleShape,
                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.surface),
                            color =
                                if (reaction.mine) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor =
                                if (reaction.mine) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
                        ) {
                            Text(
                                if (reaction.count > 1) "${reaction.emoji} ${reaction.count}" else reaction.emoji,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Bubble(
    message: MessageItem,
    last: Boolean,
    onLongPress: () -> Unit,
    callbacks: ChatCallbacks,
) {
    val outgoing = message.outgoing
    val shape = bubbleShape(outgoing, last)
    val failed = message.error != null
    val container =
        when {
            message.kind == MessageKind.EMOJI -> Color.Transparent
            failed -> MaterialTheme.colorScheme.errorContainer
            outgoing -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val content =
        when {
            failed -> MaterialTheme.colorScheme.onErrorContainer
            message.kind == MessageKind.EMOJI -> MaterialTheme.colorScheme.onSurface
            outgoing -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        }
    val media = message.kind == MessageKind.IMAGE || message.kind == MessageKind.VIDEO
    Surface(
        shape = shape,
        color = container,
        contentColor = content,
        modifier =
            Modifier.clip(shape).combinedClickable(
                onClick = {
                    when (message.kind) {
                        MessageKind.IMAGE, MessageKind.VIDEO, MessageKind.FILE, MessageKind.LOCATION -> callbacks.onOpen(message)
                        MessageKind.AUDIO -> if (message.attachment?.path == null) callbacks.onOpen(message)
                        MessageKind.DOWNLOAD -> callbacks.onDownload(message.uuid)
                        else -> if (failed) callbacks.onRetry(message.uuid)
                    }
                },
                onLongClick = onLongPress,
            ),
    ) {
        Column(Modifier.padding(if (media) 4.dp else 0.dp)) {
            when (message.kind) {
                MessageKind.IMAGE, MessageKind.VIDEO -> MediaContent(message, shape, callbacks)
                MessageKind.FILE, MessageKind.AUDIO -> FileContent(message)
                MessageKind.DOWNLOAD -> DownloadContent(message, callbacks)
                MessageKind.LOCATION -> LocationContent()
                MessageKind.EMOJI ->
                    Text(message.body, fontSize = 44.sp, lineHeight = 52.sp, modifier = Modifier.padding(horizontal = 4.dp))
                MessageKind.INFO ->
                    Text(
                        message.body,
                        fontStyle = FontStyle.Italic,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                else -> RichText(message.body, outgoing, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
            }
            MetaLine(message, Modifier.align(Alignment.End).padding(start = 16.dp, end = 12.dp, bottom = 8.dp, top = 2.dp))
        }
    }
}

private val urlRegex = Regex("""(https?://|xmpp:|geo:)[^\s<>"]+""", RegexOption.IGNORE_CASE)

@Composable
private fun RichText(body: String, outgoing: Boolean, modifier: Modifier = Modifier) {
    val linkColor = if (outgoing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val quoteColor = if (outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val annotated =
        remember(body, linkColor, quoteColor) {
            buildAnnotatedString {
                body.lines().forEachIndexed { index, line ->
                    if (index > 0) append('\n')
                    if (line.startsWith(">")) {
                        pushStyle(SpanStyle(color = quoteColor, fontStyle = FontStyle.Italic))
                        append("▍ ")
                        append(line.removePrefix(">").trimStart())
                        pop()
                    } else {
                        var cursor = 0
                        urlRegex.findAll(line).forEach { match ->
                            append(line.substring(cursor, match.range.first))
                            withLink(
                                LinkAnnotation.Url(
                                    match.value,
                                    TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                                ),
                            ) { append(match.value) }
                            cursor = match.range.last + 1
                        }
                        append(line.substring(cursor))
                    }
                }
            }
        }
    Text(annotated, style = MaterialTheme.typography.bodyLarge, modifier = modifier)
}

@Composable
private fun MetaLine(message: MessageItem, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val tint = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.75f)
        if (message.edited) {
            Text(stringResource(R.string.m3_edited), style = MaterialTheme.typography.labelSmall, color = tint)
        }
        if (message.encrypted) {
            Icon(
                if (message.verified) Icons.Rounded.Verified else Icons.Rounded.Lock,
                null,
                Modifier.size(12.dp),
                tint = tint,
            )
        }
        message.attachment?.sizeLabel?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = tint) }
        Text(message.timeLabel, style = MaterialTheme.typography.labelSmall, color = tint)
        if (message.outgoing) {
            DeliveryIcon(message.delivery, Modifier.size(14.dp))
        }
    }
}

@Composable
private fun MediaContent(message: MessageItem, shape: Shape, callbacks: ChatCallbacks) {
    val attachment = message.attachment ?: return
    val ratio =
        if (attachment.width > 0 && attachment.height > 0) {
            (attachment.width.toFloat() / attachment.height).coerceIn(0.5f, 2f)
        } else {
            1f
        }
    var playing by remember(message.uuid) { mutableStateOf(false) }
    val path = attachment.path
    if (playing && path != null) {
        InlineVideoPlayer(
            File(path),
            onFullScreen = { callbacks.onOpen(message) },
            onEnded = { playing = false },
            modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(ratio).clip(shape),
        )
        return
    }
    Box(contentAlignment = Alignment.Center) {
        AsyncImage(
            model = attachment.path?.let { File(it) },
            contentDescription = attachment.name,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier.widthIn(max = 300.dp)
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        if (message.kind == MessageKind.VIDEO) {
            FilledTonalIconButton(
                onClick = { if (path != null) playing = true else callbacks.onOpen(message) },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
            ) {
                Icon(Icons.Rounded.PlayArrow, stringResource(R.string.m3_play), Modifier.size(32.dp))
            }
        }
        val progress = message.progress
        if (progress != null) {
            LinearWavyProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
            )
        }
    }
}

@Composable
private fun FileContent(message: MessageItem) {
    val attachment = message.attachment
    val audioPath = attachment?.path
    if (message.kind == MessageKind.AUDIO && audioPath != null && message.progress == null) {
        InlineAudioPlayer(
            File(audioPath),
            attachment.durationMs.toLong(),
            Modifier.padding(start = 8.dp, end = 12.dp, top = 8.dp).widthIn(min = 220.dp, max = 280.dp),
        )
        return
    }
    Row(
        Modifier.padding(start = 12.dp, end = 16.dp, top = 12.dp).widthIn(min = 200.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).background(
                androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.14f),
                if (message.kind == MessageKind.AUDIO) MaterialShapes.Cookie6Sided.toShape() else MaterialShapes.Square.toShape(),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (message.kind == MessageKind.AUDIO) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.InsertDriveFile,
                null,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                attachment?.name ?: stringResource(R.string.m3_file),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (message.kind == MessageKind.AUDIO && attachment != null && attachment.durationMs > 0) {
                val seconds = attachment.durationMs / 1000
                Text("%d:%02d".format(seconds / 60, seconds % 60), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    val progress = message.progress
    if (progress != null) {
        LinearWavyProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun DownloadContent(message: MessageItem, callbacks: ChatCallbacks) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).widthIn(min = 220.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { callbacks.onDownload(message.uuid) }, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Rounded.Download, stringResource(R.string.m3_download))
            }
            Spacer(Modifier.width(12.dp))
            Text(message.body, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        val progress = message.progress
        if (progress != null) {
            Spacer(Modifier.height(8.dp))
            LinearWavyProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LocationContent() {
    Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).background(
                androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.14f),
                MaterialShapes.Pentagon.toShape(),
            ),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.LocationOn, null) }
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.m3_location), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun TypingBubble(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(modifier.padding(vertical = 6.dp)) {
        Surface(shape = bubbleShape(false, true), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { index ->
                    val offset by
                        transition.animateFloat(
                            initialValue = 0f,
                            targetValue = -6f,
                            animationSpec =
                                infiniteRepeatable(
                                    tween(420, delayMillis = index * 140),
                                    RepeatMode.Reverse,
                                ),
                            label = "dot$index",
                        )
                    Box(
                        Modifier.size(8.dp)
                            .graphicsLayer { translationY = offset * density }
                            .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun Composer(
    text: String,
    encrypted: Boolean,
    editing: Boolean,
    enabled: Boolean,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onCancelEdit: () -> Unit,
    callbacks: ChatCallbacks,
) {
    var attachOpen by rememberSaveable { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().imePadding()) {
            AnimatedVisibility(editing, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.m3_editing),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onCancelEdit) { Icon(Icons.Rounded.Close, stringResource(R.string.m3_cancel)) }
                }
            }
            if (attachOpen) {
                AttachSheet(
                    onDismiss = { attachOpen = false },
                    onPick = { action ->
                        attachOpen = false
                        action()
                    },
                    callbacks = callbacks,
                )
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.Bottom) {
                val rotation by androidx.compose.animation.core.animateFloatAsState(if (attachOpen) 45f else 0f, label = "attach")
                FilledTonalIconButton(
                    onClick = { attachOpen = !attachOpen },
                    shapes = IconButtonDefaults.shapes(),
                    enabled = enabled,
                    modifier = Modifier.padding(bottom = 4.dp),
                ) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.m3_attach), Modifier.graphicsLayer { rotationZ = rotation })
                }
                Spacer(Modifier.width(8.dp))
                TextField(
                    value = text,
                    onValueChange = onTextChange,
                    enabled = enabled,
                    placeholder = {
                        Text(stringResource(if (encrypted) R.string.m3_message_hint_encrypted else R.string.m3_message_hint))
                    },
                    leadingIcon =
                        if (encrypted) {
                            { Icon(Icons.Rounded.Lock, null, Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                    shape = RoundedCornerShape(28.dp),
                    colors =
                        TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ),
                    maxLines = 6,
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                )
                Spacer(Modifier.width(8.dp))
                val canSend = text.isNotBlank()
                AnimatedContent(
                    targetState = canSend,
                    transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
                    label = "send",
                    modifier = Modifier.padding(bottom = 4.dp),
                ) { send ->
                    if (send) {
                        FilledIconButton(
                            onClick = onSend,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.m3_send))
                        }
                    } else {
                        FilledTonalIconButton(
                            onClick = callbacks.onRecordVoice,
                            shapes = IconButtonDefaults.shapes(),
                            enabled = enabled,
                            modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
                        ) {
                            Icon(Icons.Rounded.Mic, stringResource(R.string.m3_voice))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachSheet(onDismiss: () -> Unit, onPick: (() -> Unit) -> Unit, callbacks: ChatCallbacks) {
    val options =
        listOf(
            Triple(Icons.Rounded.Image, R.string.m3_gallery, callbacks.onPickMedia),
            Triple(Icons.Rounded.PhotoCamera, R.string.m3_camera, callbacks.onTakePhoto),
            Triple(Icons.AutoMirrored.Rounded.InsertDriveFile, R.string.m3_file, callbacks.onPickFile),
            Triple(Icons.Rounded.Mic, R.string.m3_voice, callbacks.onRecordVoice),
        )
    AppBottomSheet(onDismiss = onDismiss, title = stringResource(R.string.m3_attach)) {
        options.forEachIndexed { index, (icon, label, action) ->
            SegmentedListItem(
                onClick = { onPick(action) },
                shapes = ListItemDefaults.segmentedShapes(index, options.size),
                colors = segmentedContainerColors(),
                leadingContent = { Icon(icon, null) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
            ) { Text(stringResource(label)) }
        }
    }
}

private const val QUICK_REACTIONS = 6

@Composable
private fun MessageActionsSheet(
    message: MessageItem,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onCopy: () -> Unit,
    onCorrect: () -> Unit,
    onRetry: () -> Unit,
    onDownload: () -> Unit,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val quick = remember { RecentReactions.get(context).take(QUICK_REACTIONS) }
    var picker by remember { mutableStateOf(false) }
    val react = { emoji: String ->
        RecentReactions.record(context, emoji)
        onReact(emoji)
        onDismiss()
    }
    if (picker) {
        EmojiPickerSheet(onDismiss = onDismiss, onPick = react)
        return
    }
    AppBottomSheet(onDismiss = onDismiss) {
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                quick.forEach { emoji ->
                    val mine = message.reactions.any { it.emoji == emoji && it.mine }
                    Surface(
                        onClick = { react(emoji) },
                        shape = if (mine) MaterialShapes.Cookie4Sided.toShape() else CircleShape,
                        color = if (mine) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(emoji, fontSize = 24.sp) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val actions =
                buildList<Triple<androidx.compose.ui.graphics.vector.ImageVector, Int, () -> Unit>> {
                    if (message.kind == MessageKind.TEXT || message.kind == MessageKind.EMOJI) {
                        add(Triple(Icons.Rounded.ContentCopy, R.string.m3_copy, onCopy))
                    }
                    if (message.correctable && message.kind == MessageKind.TEXT) {
                        add(Triple(Icons.Rounded.Edit, R.string.m3_correct, onCorrect))
                    }
                    if (message.error != null) add(Triple(Icons.Rounded.Refresh, R.string.m3_retry, onRetry))
                    if (message.kind == MessageKind.DOWNLOAD) add(Triple(Icons.Rounded.Download, R.string.m3_download, onDownload))
                    if (message.attachment?.path != null) add(Triple(Icons.AutoMirrored.Rounded.InsertDriveFile, R.string.m3_open, onOpen))
                    add(Triple(Icons.Rounded.AddReaction, R.string.m3_react, { picker = true }))
                }
            actions.forEachIndexed { index, (icon, label, action) ->
                SegmentedListItem(
                    onClick = {
                        action()
                        if (label != R.string.m3_react) onDismiss()
                    },
                    shapes = ListItemDefaults.segmentedShapes(index, actions.size),
                    colors = segmentedContainerColors(),
                    leadingContent = { Icon(icon, null) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
                ) { Text(stringResource(label)) }
            }
        }
    }
}
