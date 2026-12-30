package eu.siacs.conversations.m3.ui.screens

import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.HeroAvatar
import eu.siacs.conversations.xmpp.jingle.MujiCall
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/** One tile of the call grid: ourselves or a remote participant. */
private data class Tile(
    val key: String,
    val name: String,
    val video: VideoTrack?,
    val state: MujiCall.PeerState,
    val self: Boolean,
    val muted: Boolean,
)

/** XEP-0272 group call: a grid of participants and an expressive floating toolbar. */
@Composable
fun GroupCallRoute(uuid: String, controller: XmppController, onBack: () -> Unit) {
    val call = remember(uuid) { controller.groupCallOf(uuid) }
    if (call == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(call) {
        val main = Handler(Looper.getMainLooper())
        val listener = MujiCall.Listener { main.post { tick++ } }
        call.addListener(listener)
        onDispose { call.removeListener(listener) }
    }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // reading tick makes the state below follow the call
    val state = remember(tick) { call.state }
    if (state == MujiCall.State.ENDED) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val you = stringResource(R.string.m3_you)
    val tiles =
        remember(tick) {
            buildList {
                add(Tile("self", you, call.localVideo, MujiCall.PeerState.CONNECTED, true, call.isMuted))
                call.participants.forEach {
                    add(Tile(it.address().toString(), it.nick() ?: "?", it.video(), it.state(), false, false))
                }
            }
        }
    val title = remember(uuid) { controller.conversation(uuid)?.name?.toString().orEmpty() }
    GroupCallScreen(
        title = title,
        state = state,
        tiles = tiles,
        egl = remember(tick) { call.eglContext },
        muted = remember(tick) { call.isMuted },
        hasCamera = remember(tick) { call.hasCamera() },
        cameraOff = remember(tick) { call.isCameraOff },
        speaker = remember(tick) { call.isSpeaker },
        onBack = onBack,
        onMute = { call.setMuted(it) },
        onCamera = { call.setCameraOff(it) },
        onSwitchCamera = { call.switchCamera() },
        onSpeaker = { call.setSpeaker(it) },
        onHangUp = {
            controller.leaveGroupCall(uuid)
            onBack()
        },
    )
}

@Composable
private fun GroupCallScreen(
    title: String,
    state: MujiCall.State,
    tiles: List<Tile>,
    egl: EglBase.Context?,
    muted: Boolean,
    hasCamera: Boolean,
    cameraOff: Boolean,
    speaker: Boolean,
    onBack: () -> Unit,
    onMute: (Boolean) -> Unit,
    onCamera: (Boolean) -> Unit,
    onSwitchCamera: () -> Unit,
    onSpeaker: (Boolean) -> Unit,
    onHangUp: () -> Unit,
) {
    val others = tiles.count { !it.self }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text =
                                when {
                                    state == MujiCall.State.PREPARING -> stringResource(R.string.m3_gc_joining)
                                    others == 0 -> stringResource(R.string.m3_gc_waiting)
                                    else -> stringResource(R.string.m3_gc_participants, others + 1)
                                },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (tiles.size <= 2) 1 else 2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tiles, key = { it.key }) { tile ->
                    ParticipantTile(tile, egl, Modifier.aspectRatio(if (tiles.size <= 2) 4f / 3f else 3f / 4f))
                }
            }
            AnimatedVisibility(
                visible = state == MujiCall.State.PREPARING,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                LoadingIndicator(Modifier.size(72.dp))
            }
            HorizontalFloatingToolbar(
                expanded = true,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                floatingActionButton = {
                    FloatingToolbarDefaults.VibrantFloatingActionButton(
                        onClick = onHangUp,
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ) {
                        Icon(Icons.Rounded.CallEnd, stringResource(R.string.m3_gc_hang_up))
                    }
                },
            ) {
                FilledIconToggleButton(
                    checked = !muted,
                    onCheckedChange = { onMute(!it) },
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) {
                    Icon(if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, stringResource(R.string.m3_gc_microphone))
                }
                if (hasCamera) {
                    FilledIconToggleButton(
                        checked = !cameraOff,
                        onCheckedChange = { onCamera(!it) },
                        shapes = IconButtonDefaults.toggleableShapes(),
                    ) {
                        Icon(
                            if (cameraOff) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam,
                            stringResource(R.string.m3_gc_camera),
                        )
                    }
                    IconButton(onClick = onSwitchCamera, shapes = IconButtonDefaults.shapes(), enabled = !cameraOff) {
                        Icon(Icons.Rounded.Cameraswitch, stringResource(R.string.m3_gc_switch_camera))
                    }
                }
                FilledIconToggleButton(
                    checked = speaker,
                    onCheckedChange = onSpeaker,
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) {
                    Icon(
                        if (speaker) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.PhoneInTalk,
                        stringResource(R.string.m3_gc_speaker),
                    )
                }
            }
        }
    }
}

@Composable
private fun ParticipantTile(tile: Tile, egl: EglBase.Context?, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (tile.self) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Box(Modifier.fillMaxSize().clip(MaterialTheme.shapes.extraLarge), contentAlignment = Alignment.Center) {
            val video = tile.video
            if (video != null && egl != null) {
                VideoView(video, egl, mirror = tile.self, modifier = Modifier.fillMaxSize())
            } else {
                HeroAvatar(key = null, name = tile.name, color = 0, seed = tile.name, size = 96.dp)
            }
            Row(
                Modifier.align(Alignment.BottomStart).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (tile.muted) {
                            Icon(Icons.Rounded.MicOff, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            tile.name,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            when (tile.state) {
                MujiCall.PeerState.CONNECTING ->
                    LoadingIndicator(Modifier.align(Alignment.TopEnd).padding(12.dp).size(32.dp))
                MujiCall.PeerState.FAILED ->
                    Icon(
                        Icons.Rounded.ErrorOutline,
                        stringResource(R.string.m3_gc_failed),
                        Modifier.align(Alignment.TopEnd).padding(12.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                MujiCall.PeerState.CONNECTED -> Unit
            }
        }
    }
}

/** A WebRTC renderer for [track]; the sink is attached for as long as both live. */
@Composable
private fun VideoView(track: VideoTrack, egl: EglBase.Context, mirror: Boolean, modifier: Modifier = Modifier) {
    var renderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceViewRenderer(context).apply {
                init(egl, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                renderer = this
            }
        },
        update = { it.setMirror(mirror) },
        onRelease = {
            renderer = null
            it.release()
        },
    )
    DisposableEffect(track, renderer) {
        val sink = renderer
        if (sink != null) {
            try {
                track.addSink(sink)
            } catch (_: IllegalStateException) {
                // track already disposed
            }
        }
        onDispose {
            if (sink != null) {
                try {
                    track.removeSink(sink)
                } catch (_: IllegalStateException) {
                    // track already disposed
                }
            }
        }
    }
}
