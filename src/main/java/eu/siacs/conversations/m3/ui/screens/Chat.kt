package eu.siacs.conversations.m3.ui.screens

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Key
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Switch
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import eu.siacs.conversations.m3.model.MentionCandidate
import eu.siacs.conversations.m3.model.ReplyPreview
import android.content.ClipData
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.runtime.collectAsState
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
import eu.siacs.conversations.m3.ui.components.VoiceRecorderSheet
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
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Callbacks the chat screen can trigger. */
data class ChatCallbacks(
    val onRequestVoice: () -> Unit = {},
    val onOpenKeys: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onSend: (String, XmppController.OutgoingExtras) -> Boolean = { _, _ -> false },
    val onRetract: (String) -> Unit = {},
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
    val onOpenSender: (String) -> Unit = {},
    val onJoinAction: (eu.siacs.conversations.m3.model.JoinAction, String?) -> Unit = { _, _ -> },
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
    val mentionCandidates: List<MentionCandidate> = emptyList(),
)

@Composable
fun ChatRoute(uuid: String, controller: XmppController, onBack: () -> Unit, navigate: (Route) -> Unit, focus: String? = null) {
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
                            mentionCandidates = controller.mentionCandidates(uuid),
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
    var recordingVoice by remember { mutableStateOf(false) }
    var resendSignal by remember { mutableStateOf(0) }
    val activity = context as? MainActivity

    val header = state.header
    AvatarTheme(LocalThemePrefs.current.avatarColors, header?.avatar, header?.avatarColor ?: 0) {
    ChatScreen(
        uuid = uuid,
        focus = focus,
        sendSignal = resendSignal,
        state = state,
        callbacks =
            ChatCallbacks(
                onBack = onBack,
                onSend = { text, extras -> controller.sendText(uuid, text, extras) },
                onRetract = { controller.retract(uuid, it) },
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
                onRequestVoice = { controller.requestVoice(uuid) },
                onJoinAction = { action, password ->
                    controller.joinAction(uuid, action, password)
                    if (action == eu.siacs.conversations.m3.model.JoinAction.LEAVE) onBack()
                },
                onOpenSender = { address ->
                    val account = controller.conversation(uuid)?.account?.uuid
                    if (account != null) navigate(Route.Profile(account, address))
                },
                onOpenKeys = {
                    val account = controller.conversation(uuid)?.account?.uuid
                    if (account != null && header != null) navigate(Route.Keys(account, header.address))
                },
                onCall = { video ->
                    if (header?.isGroup == true) {
                        controller.groupCall(uuid, video) { navigate(Route.GroupCall(uuid)) }
                    } else {
                        controller.call(uuid, video)
                    }
                },
                onSetEncryption = { controller.setEncryption(uuid, it) },
                onMute = { controller.mute(uuid, it) },
                onSearch = { navigate(Route.Search(uuid)) },
                onMedia = { navigate(Route.MediaBrowser(uuid)) },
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
                    val launch = { recordingVoice = true }
                    activity?.withPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO)) { launch() } ?: launch()
                },
            ),
    )
    val trustFor by controller.trustRequests.collectAsState()
    if (trustFor == uuid) {
        TrustBeforeSendSheet(
            uuid = uuid,
            controller = controller,
            onDone = { resendSignal++ },
            onDismiss = { controller.trustRequests.value = null },
        )
    }
    val shared by controller.pendingShare.collectAsState()
    val sharedHere = shared?.takeIf { it.first == uuid }?.second
    if (sharedHere != null) {
        ShareConfirmDialog(
            uris = sharedHere.uris,
            title = state.header?.title.orEmpty(),
            onSend = { controller.confirmShare(send = true) },
            onDismiss = { controller.confirmShare(send = false) },
        )
    }
    if (recordingVoice) {
        VoiceRecorderSheet(
            onRecorded = { file -> controller.attach(uuid, listOf(Uri.fromFile(file)), asImage = false) },
            onDismiss = { recordingVoice = false },
        )
    }
    }
}

@Composable
fun ChatScreen(uuid: String, state: ChatState, callbacks: ChatCallbacks, focus: String? = null, sendSignal: Int = 0) {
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
    var replyTo by remember(uuid) { mutableStateOf<MessageItem?>(null) }
    var spoiler by rememberSaveable(uuid) { mutableStateOf(false) }
    var pickedMentions by remember(uuid) { mutableStateOf<List<MentionCandidate>>(emptyList()) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    var confirmRetract by remember { mutableStateOf<MessageItem?>(null) }
    var member by remember(uuid) { mutableStateOf<MessageItem?>(null) }
    LaunchedEffect(highlighted) {
        if (highlighted != null) {
            kotlinx.coroutines.delay(HIGHLIGHT_MS)
            highlighted = null
        }
    }
    val jumpTo: (String) -> Unit = { target ->
        val index = rows.indexOfFirst { it is TimelineRow.Bubble && it.message.uuid == target }
        if (index >= 0) {
            scope.launch { listState.animateScrollToItem(index) }
            highlighted = target
        }
    }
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
    // a message opened from search: page back until it is loaded, then scroll to it and flash it
    var focusPending by remember(focus) { mutableStateOf(focus) }
    var focusAttempts by remember(focus) { mutableStateOf(0) }
    LaunchedEffect(focusPending, rows.size, state.loaded) {
        val target = focusPending ?: return@LaunchedEffect
        if (!state.loaded) return@LaunchedEffect
        val index = rows.indexOfFirst { it is TimelineRow.Bubble && it.message.uuid == target }
        when {
            index >= 0 -> {
                listState.scrollToItem(index)
                highlighted = target
                focusPending = null
            }
            focusAttempts < FOCUS_MAX_PAGES -> {
                focusAttempts++
                callbacks.onLoadMore()
            }
            else -> focusPending = null
        }
    }
    LaunchedEffect(rows.firstOrNull()?.key) { if (atBottom) listState.animateScrollToItem(0) }
    val scrollAfterSend = eu.siacs.conversations.AppSettings(LocalContext.current).isScrollToBottom
    val send = {
        val text = draft.orEmpty()
        val extras =
            XmppController.OutgoingExtras(
                replyToUuid = replyTo?.uuid,
                spoiler = if (spoiler) "" else null,
                mentions = mentionRanges(text, pickedMentions),
            )
        if (callbacks.onSend(text, extras)) {
            draft = ""
            editing = false
            replyTo = null
            spoiler = false
            pickedMentions = emptyList()
            if (scrollAfterSend) scope.launch { listState.animateScrollToItem(0) }
        }
    }
    // the trust prompt was answered: send what was held back
    LaunchedEffect(sendSignal) { if (sendSignal > 0) send() }
    val cancelEdit: () -> Unit = {
        editing = false
        draft = ""
        callbacks.onCancelCorrection()
    }
    // back (and the back gesture) leaves the edit first, the chat only on the next back
    BackHandler(enabled = editing, onBack = cancelEdit)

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
            val join = header?.join
            if (join != null) {
                JoinBar(join, callbacks.onJoinAction)
                return@Scaffold
            }
            if (header?.voiceless == true) {
                VoicelessBar(onRequest = callbacks.onRequestVoice)
                return@Scaffold
            }
            Composer(
                text = draft.orEmpty(),
                encrypted = (header?.encryption ?: Encryption.NONE) != Encryption.NONE,
                editing = editing,
                enabled = header?.blocked != true,
                onTextChange = { draft = it },
                replyTo = replyTo,
                onCancelReply = { replyTo = null },
                spoiler = spoiler,
                onToggleSpoiler = { spoiler = !spoiler },
                mentionCandidates = state.mentionCandidates,
                onPickMention = { candidate, newText ->
                    draft = newText
                    pickedMentions = (pickedMentions + candidate).distinctBy { it.uri }
                },
                onSend = send,
                onCancelEdit = cancelEdit,
                callbacks = callbacks,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (!state.loaded) {
                LoadingIndicator(Modifier.align(Alignment.Center).size(64.dp))
            }
            if (header?.oxKeyChanged == true) {
                OxKeyChangedBanner(callbacks.onOpenKeys, Modifier.align(Alignment.TopCenter).zIndex(1f))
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
                                onLongPress = { if (!row.message.retracted) selected = row.message },
                                onReply = { if (!row.message.retracted) replyTo = row.message },
                                onJumpTo = jumpTo,
                                highlighted = highlighted == row.message.uuid,
                                callbacks = callbacks,
                                modifier = Modifier.animateItem(),
                                onAvatar = {
                                    val address = row.message.senderAddress
                                    if (address != null) callbacks.onOpenSender(address) else member = row.message
                                },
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
            onReply = { replyTo = message },
            onRetract = { confirmRetract = message },
        )
    }
    val memberShown = member
    if (memberShown != null) {
        MemberSheet(
            message = memberShown,
            onMention = { nick ->
                member = null
                val current = draft.orEmpty()
                draft = (if (current.isEmpty() || current.endsWith(" ")) current else "$current ") + nick + " "
                state.mentionCandidates.firstOrNull { it.nick == nick }?.let { candidate ->
                    pickedMentions = (pickedMentions + candidate).distinctBy { it.uri }
                }
            },
            onDismiss = { member = null },
        )
    }
    val retracting = confirmRetract
    if (retracting != null) {
        AlertDialog(
            onDismissRequest = { confirmRetract = null },
            icon = { Icon(Icons.Rounded.DeleteForever, null) },
            title = { Text(stringResource(R.string.m3_delete_for_everyone)) },
            text = { Text(stringResource(R.string.m3_delete_for_everyone_summary)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRetract = null
                    callbacks.onRetract(retracting.uuid)
                }) { Text(stringResource(R.string.m3_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmRetract = null }) { Text(stringResource(R.string.m3_cancel)) } },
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
            if (header?.inGroupCall == true) {
                FilledTonalIconButton(onClick = { callbacks.onCall(false) }, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Call, stringResource(R.string.m3_gc_return))
                }
            } else if (header?.canCall == true) {
                val inCall = header?.groupCallCount ?: 0
                IconButton(onClick = { callbacks.onCall(false) }, shapes = IconButtonDefaults.shapes()) {
                    BadgedBox(
                        badge = {
                            if (inCall > 0) Badge { Text(inCall.toString()) }
                        },
                    ) {
                        Icon(
                            Icons.Rounded.Call,
                            stringResource(if (inCall > 0) R.string.m3_gc_join else R.string.m3_voice_call),
                        )
                    }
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
                    val current = header?.encryption ?: Encryption.NONE
                    listOf(
                        Triple(Encryption.NONE, R.string.m3_encryption_none, Icons.Rounded.LockOpen),
                        Triple(Encryption.OMEMO, R.string.m3_encryption_omemo, Icons.Rounded.Lock),
                        Triple(Encryption.OX, R.string.m3_encryption_ox, Icons.Rounded.Key),
                    ).forEach { (mode, label, icon) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            leadingIcon = { Icon(icon, null) },
                            trailingIcon = { if (mode == current) Icon(Icons.Rounded.Check, null) },
                            onClick = {
                                menu = false
                                callbacks.onSetEncryption(mode)
                            },
                        )
                    }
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
    onReply: () -> Unit,
    onJumpTo: (String) -> Unit,
    highlighted: Boolean,
    callbacks: ChatCallbacks,
    modifier: Modifier = Modifier,
    onAvatar: () -> Unit = {},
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
    val showAvatar = isGroup && !outgoing && LocalThemePrefs.current.groupAvatars
    val highlight by animateColorAsState(
        if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
        MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "highlight",
    )
    SwipeToReply(enabled = !message.retracted, onReply = onReply, modifier = modifier.background(highlight, MaterialTheme.shapes.large)) {
    Row(
        Modifier.fillMaxWidth().padding(top = if (row.first) 8.dp else 2.dp),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (showAvatar) {
            // the avatar starts the run, next to the sender's name
            Box(Modifier.width(40.dp).align(Alignment.Top).padding(top = if (message.sender != null) 18.dp else 0.dp)) {
                if (row.first) {
                    Avatar(
                        message.senderAvatar,
                        message.sender ?: "?",
                        message.senderColor,
                        size = 32.dp,
                        modifier = Modifier.clip(CircleShape).clickable(onClickLabel = message.sender, onClick = onAvatar),
                    )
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
            Bubble(message, row.last, onLongPress, onJumpTo, callbacks)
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
}

@Composable
private fun Bubble(
    message: MessageItem,
    last: Boolean,
    onLongPress: () -> Unit,
    onJumpTo: (String) -> Unit,
    callbacks: ChatCallbacks,
) {
    val outgoing = message.outgoing
    val shape = bubbleShape(outgoing, last)
    val failed = message.error != null
    val container =
        when {
            message.retracted -> MaterialTheme.colorScheme.surfaceContainer
            message.kind == MessageKind.EMOJI && message.replyTo == null -> Color.Transparent
            failed -> MaterialTheme.colorScheme.errorContainer
            outgoing && !LocalThemePrefs.current.colorfulBubbles -> MaterialTheme.colorScheme.secondaryContainer
            outgoing -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val content =
        when {
            message.retracted -> MaterialTheme.colorScheme.onSurfaceVariant
            failed -> MaterialTheme.colorScheme.onErrorContainer
            message.kind == MessageKind.EMOJI -> MaterialTheme.colorScheme.onSurface
            outgoing && !LocalThemePrefs.current.colorfulBubbles -> MaterialTheme.colorScheme.onSecondaryContainer
            outgoing -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        }
    val media = message.kind == MessageKind.IMAGE || message.kind == MessageKind.VIDEO
    var revealed by rememberSaveable(message.uuid) { mutableStateOf(false) }
    val hidden = message.spoiler != null && !revealed && !message.retracted
    Surface(
        shape = shape,
        color = container,
        contentColor = content,
        modifier =
            Modifier.clip(shape).combinedClickable(
                onClick = {
                    if (hidden) {
                        revealed = true
                        return@combinedClickable
                    }
                    if (message.retracted) return@combinedClickable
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
            val reply = message.replyTo
            if (reply != null && !message.retracted) {
                ReplyStrip(reply, outgoing, onJumpTo, Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp))
            }
            if (message.retracted) {
                Row(Modifier.padding(start = 14.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Block, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.m3_message_deleted), fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyLarge)
                }
            } else if (hidden) {
                SpoilerCover(message.spoiler.orEmpty(), Modifier.padding(start = 12.dp, end = 16.dp, top = 10.dp))
            } else when (message.kind) {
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
                else -> RichText(message.body, outgoing, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp), message.mentions)
            }
            MetaLine(message, Modifier.align(Alignment.End).padding(start = 16.dp, end = 12.dp, bottom = 8.dp, top = 2.dp))
        }
    }
}

private val urlRegex = Regex("""(https?://|xmpp:|geo:)[^\s<>"]+""", RegexOption.IGNORE_CASE)

@Composable
private fun RichText(body: String, outgoing: Boolean, modifier: Modifier = Modifier, mentions: List<IntRange> = emptyList()) {
    val filled = outgoing && LocalThemePrefs.current.colorfulBubbles
    val linkColor = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val quoteColor = if (filled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val mentionBackground = if (filled) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.tertiaryContainer
    val mentionColor = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onTertiaryContainer
    val annotated =
        remember(body, linkColor, quoteColor, mentions) {
            buildAnnotatedString {
                val plain = body.lines().none { it.startsWith(">") }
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
                if (plain) {
                    mentions.filter { it.last < body.length }.forEach { range ->
                        addStyle(
                            SpanStyle(background = mentionBackground, color = mentionColor, fontWeight = FontWeight.SemiBold),
                            range.first,
                            range.last + 1,
                        )
                    }
                }
            }
        }
    Text(annotated, style = messageTextStyle(), modifier = modifier)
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
            // ticks take the bubble's own content colour; "read" switches to the tone that
            // contrasts with the bubble (inversePrimary on primary bubbles, primary on tonal ones)
            val onPrimaryBubble =
                LocalThemePrefs.current.colorfulBubbles && message.error == null && !message.retracted && message.kind != MessageKind.EMOJI
            DeliveryIcon(
                message.delivery,
                Modifier.size(14.dp),
                tint = tint,
                readTint = if (onPrimaryBubble) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.primary,
            )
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
        if (attachment.blurhash != null) {
            BlurHashImage(attachment.blurhash, Modifier.matchParentSize().clip(shape))
        }
        AsyncImage(
            model = attachment.path?.let { File(it) },
            contentDescription = attachment.name,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier.widthIn(max = 300.dp)
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(shape)
                    .background(if (attachment.blurhash != null) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHighest),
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
    val attachment = message.attachment
    val visual = attachment?.mime?.let { it.startsWith("image/") || it.startsWith("video/") } == true || attachment?.blurhash != null
    if (attachment != null && visual) {
        val ratio =
            if (attachment.width > 0 && attachment.height > 0) (attachment.width.toFloat() / attachment.height).coerceIn(0.5f, 2f) else 4f / 3f
        Box(
            Modifier.padding(4.dp).widthIn(max = 300.dp).fillMaxWidth().aspectRatio(ratio).clip(MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center,
        ) {
            BlurHashImage(attachment.blurhash, Modifier.matchParentSize())
            val progress = message.progress
            if (progress != null) {
                CircularWavyProgressIndicator(progress = { progress / 100f }, modifier = Modifier.size(64.dp))
            } else {
                FilledTonalIconButton(
                    onClick = { callbacks.onDownload(message.uuid) },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
                ) { Icon(Icons.Rounded.Download, stringResource(R.string.m3_download)) }
            }
            attachment.sizeLabel?.let { size ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                    contentColor = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                ) {
                    Text(size, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }
        return
    }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).widthIn(min = 220.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { callbacks.onDownload(message.uuid) }, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Rounded.Download, stringResource(R.string.m3_download))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    attachment?.name ?: message.body,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                attachment?.sizeLabel?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
            }
        }
        val progress = message.progress
        if (progress != null) {
            Spacer(Modifier.height(8.dp))
            LinearWavyProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Decodes a XEP-0264 BlurHash off the main thread; falls back to a tonal surface. */
@Composable
private fun BlurHashImage(hash: String?, modifier: Modifier = Modifier) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, hash) {
        value =
            hash?.let {
                withContext(Dispatchers.Default) { eu.siacs.conversations.utils.BlurHash.decode(it, BLURHASH_SIZE, BLURHASH_SIZE)?.asImageBitmap() }
            }
    }
    val current = bitmap
    if (current != null) {
        androidx.compose.foundation.Image(current, null, modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest))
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
    replyTo: MessageItem?,
    onCancelReply: () -> Unit,
    spoiler: Boolean,
    onToggleSpoiler: () -> Unit,
    mentionCandidates: List<MentionCandidate>,
    onPickMention: (MentionCandidate, String) -> Unit,
    onSend: () -> Unit,
    onCancelEdit: () -> Unit,
    callbacks: ChatCallbacks,
) {
    var attachOpen by rememberSaveable { mutableStateOf(false) }
    val enterIsSend = eu.siacs.conversations.AppSettings(LocalContext.current).isEnterSend
    val mentionQuery = remember(text) { Regex("""(?:^|\s)@([^\s@]*)$""").find(text)?.groupValues?.get(1) }
    val suggestions =
        remember(mentionQuery, mentionCandidates) {
            if (mentionQuery == null) {
                emptyList()
            } else {
                mentionCandidates.filter { it.nick.startsWith(mentionQuery, ignoreCase = true) }.take(MAX_SUGGESTIONS)
            }
        }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().imePadding()) {
            AnimatedVisibility(suggestions.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                MentionSuggestions(suggestions) { candidate ->
                    val replaced = text.substring(0, text.length - (mentionQuery?.length ?: 0)) + candidate.nick + " "
                    onPickMention(candidate, replaced)
                }
            }
            AnimatedVisibility(replyTo != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                val target = replyTo
                if (target != null) ReplyBanner(target, onCancelReply)
            }
            AnimatedVisibility(spoiler, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.m3_sending_spoiler),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onToggleSpoiler) { Icon(Icons.Rounded.Close, stringResource(R.string.m3_cancel)) }
                }
            }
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
                    spoiler = spoiler,
                    onToggleSpoiler = {
                        attachOpen = false
                        onToggleSpoiler()
                    },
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
                    keyboardOptions =
                        androidx.compose.foundation.text.KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                            imeAction = if (enterIsSend) androidx.compose.ui.text.input.ImeAction.Send else androidx.compose.ui.text.input.ImeAction.Default,
                        ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { if (text.isNotBlank()) onSend() }),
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
private fun AttachSheet(
    spoiler: Boolean,
    onToggleSpoiler: () -> Unit,
    onDismiss: () -> Unit,
    onPick: (() -> Unit) -> Unit,
    callbacks: ChatCallbacks,
) {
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
        Spacer(Modifier.height(12.dp))
        SegmentedListItem(
            onClick = onToggleSpoiler,
            shapes = ListItemDefaults.segmentedShapes(0, 1),
            colors = segmentedContainerColors(),
            leadingContent = { Icon(Icons.Rounded.VisibilityOff, null) },
            supportingContent = { Text(stringResource(R.string.m3_spoiler_summary)) },
            trailingContent = { Switch(checked = spoiler, onCheckedChange = null) },
            modifier = Modifier.padding(horizontal = 16.dp),
        ) { Text(stringResource(R.string.m3_spoiler)) }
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
    onReply: () -> Unit,
    onRetract: () -> Unit,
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
            val error = message.error
            if (error != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.ErrorOutline, null)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.m3_send_error_title), style = MaterialTheme.typography.titleSmall)
                            Text(error, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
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
                    add(Triple(Icons.AutoMirrored.Rounded.Reply, R.string.m3_reply, onReply))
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
                    if (message.retractable) add(Triple(Icons.Rounded.DeleteForever, R.string.m3_delete_for_everyone, onRetract))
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

private const val HIGHLIGHT_MS = 1600L
private const val FOCUS_MAX_PAGES = 30
private const val BLURHASH_SIZE = 32
private const val MAX_SUGGESTIONS = 5
private val ReplyThreshold = 72.dp

/** Ranges of every "@nick" (without the @) of the picked mention candidates in [text]. */
private fun mentionRanges(text: String, picked: List<MentionCandidate>): List<Pair<IntRange, String>> =
    picked.flatMap { candidate ->
        Regex("@" + Regex.escape(candidate.nick) + "(?![\\p{L}\\p{N}_])").findAll(text).map { match ->
            (match.range.first + 1)..match.range.last to candidate.uri
        }.toList()
    }

/**
 * Swipe a message towards the centre to reply. The bubble follows the finger, a reply icon grows
 * in as the threshold nears, and it springs back with the expressive spatial spec on release.
 */
@Composable
private fun SwipeToReply(enabled: Boolean, onReply: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val threshold = with(density) { ReplyThreshold.toPx() }
    val offset = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var armed by remember { mutableStateOf(false) }
    val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    Box(
        modifier.draggable(
            enabled = enabled,
            orientation = Orientation.Horizontal,
            state =
                rememberDraggableState { delta ->
                    val next = (offset.value + delta).coerceIn(0f, threshold * 1.4f)
                    scope.launch { offset.snapTo(next) }
                    val nowArmed = next >= threshold
                    if (nowArmed && !armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    armed = nowArmed
                },
            onDragStopped = {
                if (armed) onReply()
                armed = false
                scope.launch { offset.animateTo(0f, spring) }
            },
        ),
    ) {
        val progress = (offset.value / threshold).coerceIn(0f, 1f)
        Box(
            Modifier.align(Alignment.CenterStart)
                .padding(start = 12.dp)
                .size(36.dp)
                .graphicsLayer {
                    alpha = progress
                    scaleX = 0.6f + 0.4f * progress
                    scaleY = 0.6f + 0.4f * progress
                }
                .background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie6Sided.toShape()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Box(Modifier.graphicsLayer { translationX = offset.value }) { content() }
    }
}

/** The quoted original at the top of a reply bubble; tap to jump to it. */
@Composable
private fun ReplyStrip(reply: ReplyPreview, outgoing: Boolean, onJumpTo: (String) -> Unit, modifier: Modifier = Modifier) {
    val accent = if (outgoing && LocalThemePrefs.current.colorfulBubbles) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val container =
        if (outgoing && LocalThemePrefs.current.colorfulBubbles) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHighest
    Row(
        modifier
            .widthIn(min = 160.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(container)
            .clickable(enabled = reply.targetUuid != null) { reply.targetUuid?.let(onJumpTo) }
            .height(IntrinsicSize.Min),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(reply.author, style = MaterialTheme.typography.labelLarge, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(reply.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Above the composer while replying: who and what is being answered. */
@Composable
private fun ReplyBanner(target: MessageItem, onCancel: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    target.sender ?: stringResource(if (target.outgoing) R.string.m3_you else R.string.m3_reply),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    if (target.kind == MessageKind.TEXT || target.kind == MessageKind.EMOJI) target.body else stringResource(R.string.m3_attachment),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, stringResource(R.string.m3_cancel)) }
        }
    }
}

/** The cover of an unrevealed XEP-0382 spoiler. */
@Composable
private fun SpoilerCover(hint: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).background(androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.14f), MaterialShapes.Gem.toShape()),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                hint.ifEmpty { stringResource(R.string.m3_spoiler) },
                style = MaterialTheme.typography.titleSmall,
            )
            Text(stringResource(R.string.m3_tap_to_reveal), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** @-mention autocomplete: matching participants above the composer. */
@Composable
private fun MentionSuggestions(suggestions: List<MentionCandidate>, onPick: (MentionCandidate) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        suggestions.forEachIndexed { index, candidate ->
            SegmentedListItem(
                onClick = { onPick(candidate) },
                shapes = ListItemDefaults.segmentedShapes(index, suggestions.size),
                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                leadingContent = { Avatar(candidate.avatar, candidate.nick, candidate.color, size = 32.dp) },
            ) { Text(candidate.nick) }
        }
    }
}

/** Replaces the composer while a group is not joined: progress, or the reason and a way out. */
@Composable
private fun JoinBar(join: eu.siacs.conversations.m3.model.GroupJoin, onAction: (eu.siacs.conversations.m3.model.JoinAction, String?) -> Unit) {
    var askPassword by remember { mutableStateOf(false) }
    Surface(color = if (join.failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (join.failed) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            } else {
                androidx.compose.material3.LoadingIndicator(Modifier.size(32.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(join.message),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (join.failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                )
                if (!join.failed) {
                    Text(
                        stringResource(R.string.m3_joining_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            join.action?.let { action ->
                val label =
                    when (action) {
                        eu.siacs.conversations.m3.model.JoinAction.RETRY -> R.string.try_again
                        eu.siacs.conversations.m3.model.JoinAction.LEAVE -> R.string.leave
                        eu.siacs.conversations.m3.model.JoinAction.PASSWORD -> R.string.enter_password
                        eu.siacs.conversations.m3.model.JoinAction.ACCEPT -> R.string.join
                    }
                FilledTonalButton(
                    onClick = { if (action == eu.siacs.conversations.m3.model.JoinAction.PASSWORD) askPassword = true else onAction(action, null) },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(label)) }
            }
        }
    }
    if (askPassword) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { askPassword = false },
            title = { Text(stringResource(R.string.enter_password)) },
            text = {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askPassword = false
                    onAction(eu.siacs.conversations.m3.model.JoinAction.PASSWORD, password)
                }) { Text(stringResource(R.string.join)) }
            },
            dismissButton = { TextButton(onClick = { askPassword = false }) { Text(stringResource(R.string.m3_cancel)) } },
        )
    }
}

/** Replaces the composer in a moderated group where we have no voice. */
@Composable
private fun VoicelessBar(onRequest: () -> Unit) {
    var requested by rememberSaveable { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.MicOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.m3_voiceless_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(if (requested) R.string.m3_voiceless_requested else R.string.m3_voiceless_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = {
                    requested = true
                    onRequest()
                },
                enabled = !requested,
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(R.string.m3_voiceless_request)) }
        }
    }
}

/** Message body text; the "Large font" setting bumps it to the title size. */
@Composable
private fun messageTextStyle(): androidx.compose.ui.text.TextStyle =
    if (LocalThemePrefs.current.largeFont) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal) else MaterialTheme.typography.bodyLarge

/** Floating warning while the contact's OpenPGP key changed and the new one is not accepted yet. */
@Composable
private fun OxKeyChangedBanner(onReview: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onReview,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.extraLarge,
        shadowElevation = 3.dp,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.m3_ox_changed_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.m3_ox_review), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A group member whose real address the room hides: who they are, and a way to mention them. */
@Composable
private fun MemberSheet(message: MessageItem, onMention: (String) -> Unit, onDismiss: () -> Unit) {
    val nick = message.senderNick ?: message.sender.orEmpty()
    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Avatar(
                message.senderAvatar,
                message.sender ?: "?",
                message.senderColor,
                size = 96.dp,
                shape = MaterialShapes.Cookie9Sided.toShape(),
            )
            Text(message.sender ?: nick, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.m3_member_address_hidden),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (nick.isNotEmpty()) {
                FilledTonalButton(onClick = { onMention(nick) }, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Rounded.AlternateEmail, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.m3_mention))
                }
            }
        }
    }
}
