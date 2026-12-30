package eu.siacs.conversations.m3.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.XmppController
import kotlinx.coroutines.delay
import java.io.File
import androidx.media3.ui.compose.material3.Player as PlayerView

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val PROGRESS_TICK_MS = 200L
private const val CONTROLS_TIMEOUT_MS = 1000L
private const val QUARTER_TURN = 90f

/** Full-screen built-in viewer for images, videos and audio received in a chat. */
@Composable
fun MediaViewerRoute(uuid: String, messageUuid: String, controller: XmppController, onBack: () -> Unit) {
    val media = remember(uuid, messageUuid) { controller.mediaFile(uuid, messageUuid) }
    if (media == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    MediaViewer(media.first, media.second, controller, onBack)
}

/** The viewer for a file from the media browser, which may belong to a message that is not loaded. */
@Composable
fun MediaFileRoute(path: String, mime: String?, controller: XmppController, onBack: () -> Unit) {
    val file = remember(path) { File(path) }
    if (!file.exists()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    MediaViewer(file, mime, controller, onBack)
}

@Composable
private fun MediaViewer(file: File, mime: String?, controller: XmppController, onBack: () -> Unit) {
    var chrome by remember { mutableStateOf(true) }
    // Bumped on every interaction with the controls so the hide timer starts over.
    var touches by remember { mutableIntStateOf(0) }
    val video = mime?.startsWith("video/") == true || mime?.startsWith("audio/") == true
    LaunchedEffect(chrome, touches) {
        if (chrome) {
            delay(CONTROLS_TIMEOUT_MS)
            chrome = false
        }
    }
    ImmersiveSystemBars(hidden = !chrome)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (video) {
            VideoPlayer(file, showControls = chrome, onToggleControls = { chrome = !chrome })
            AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopStart)) {
                ViewerBackButton(onBack, Modifier.statusBarsPadding().padding(8.dp))
            }
        } else {
            val state = remember(file) { ImageViewState() }
            ZoomableImage(file, state, onTap = { chrome = !chrome })
            AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopStart)) {
                ViewerBackButton(onBack, Modifier.statusBarsPadding().padding(8.dp))
            }
            AnimatedVisibility(
                chrome,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
            ) {
                ImageToolbar(
                    state = state,
                    onInteract = { touches++ },
                    onDownload = { controller.saveToGallery(file, mime) },
                )
            }
        }
    }
}

/** Hides the status and navigation bars while [hidden]; swiping from an edge reveals them briefly. */
@Composable
private fun ImmersiveSystemBars(hidden: Boolean) {
    val view = LocalView.current
    val window = (view.context as? android.app.Activity)?.window ?: return
    val insets = remember(window) { WindowCompat.getInsetsController(window, view) }
    LaunchedEffect(hidden) {
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) insets.hide(WindowInsetsCompat.Type.systemBars()) else insets.show(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(insets) { onDispose { insets.show(WindowInsetsCompat.Type.systemBars()) } }
}

@Composable
private fun ViewerBackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalIconButton(
        onClick = onBack,
        shapes = IconButtonDefaults.shapes(),
        colors =
            IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = Color.Black.copy(alpha = 0.5f),
                contentColor = Color.White,
            ),
        modifier = modifier,
    ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.m3_back)) }
}

/** Zoom, pan and rotation of the image being viewed. */
private class ImageViewState {
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    var rotation by mutableFloatStateOf(0f)

    fun resetZoom() {
        scale = 1f
        offset = Offset.Zero
    }
}

@Composable
private fun ImageToolbar(state: ImageViewState, onInteract: () -> Unit, onDownload: () -> Unit) {
    val act = { action: () -> Unit ->
        { ->
            onInteract()
            action()
        }
    }
    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
    ) {
        IconButton(onClick = act { state.rotation -= QUARTER_TURN }, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Rounded.RotateLeft, stringResource(R.string.m3_rotate_left))
        }
        IconButton(onClick = act { state.rotation += QUARTER_TURN }, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Rounded.RotateRight, stringResource(R.string.m3_rotate_right))
        }
        IconButton(
            onClick = act { state.resetZoom() },
            enabled = state.scale > 1f || state.offset != Offset.Zero,
            shapes = IconButtonDefaults.shapes(),
        ) {
            Icon(Icons.Rounded.ZoomOutMap, stringResource(R.string.m3_reset_zoom))
        }
        FilledIconButton(onClick = act(onDownload), shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.Rounded.Download, stringResource(R.string.m3_download))
        }
    }
}

@Composable
private fun ZoomableImage(file: File, state: ImageViewState, onTap: () -> Unit) {
    val transform =
        rememberTransformableState { zoom, pan, _ ->
            state.scale = (state.scale * zoom).coerceIn(1f, MAX_ZOOM)
            state.offset = if (state.scale > 1f) state.offset + pan * state.scale else Offset.Zero
        }
    val scale by animateFloatAsState(state.scale, MaterialTheme.motionScheme.fastSpatialSpec(), label = "zoom")
    val rotation by animateFloatAsState(state.rotation, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "rotation")
    AsyncImage(
        model = file,
        contentDescription = file.name,
        contentScale = ContentScale.Fit,
        modifier =
            Modifier.fillMaxSize()
                .pointerInput(state) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { if (state.scale > 1f) state.resetZoom() else state.scale = DOUBLE_TAP_ZOOM },
                    )
                }
                .transformable(transform)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = state.offset.x
                    translationY = state.offset.y
                    rotationZ = rotation
                },
    )
}

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
private fun VideoPlayer(file: File, showControls: Boolean, onToggleControls: () -> Unit) {
    val context = LocalContext.current
    val player =
        remember(file) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
                playWhenReady = true
            }
        }
    DisposableEffect(player) { onDispose { player.release() } }
    PlayerView(
        player = player,
        showControls = showControls,
        modifier =
            Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { onToggleControls() }) },
    )
}

/**
 * Inline player for voice messages and audio files: a tonal play button next to a wavy
 * progress track that ripples while playing. Tap the track to seek.
 */
@Composable
fun InlineAudioPlayer(file: File, durationMs: Long, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var player by remember(file) { mutableStateOf<ExoPlayer?>(null) }
    var playing by remember(file) { mutableStateOf(false) }
    var position by remember(file) { mutableLongStateOf(0L) }
    var duration by remember(file) { mutableLongStateOf(durationMs) }
    DisposableEffect(file) { onDispose { player?.release() } }
    LaunchedEffect(player, playing) {
        val p = player ?: return@LaunchedEffect
        while (playing) {
            position = p.currentPosition
            if (p.duration > 0) duration = p.duration
            delay(PROGRESS_TICK_MS)
        }
    }
    fun ensurePlayer(): ExoPlayer =
        player
            ?: ExoPlayer.Builder(context).build().also { p ->
                p.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                p.addListener(
                    object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            playing = isPlaying
                        }

                        override fun onPlaybackStateChanged(state: Int) {
                            if (state == Player.STATE_ENDED) {
                                p.pause()
                                p.seekTo(0)
                                position = 0
                            }
                        }
                    },
                )
                p.prepare()
                player = p
            }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(
            onClick = {
                val p = ensurePlayer()
                if (p.isPlaying) p.pause() else p.play()
            },
            shapes = IconButtonDefaults.shapes(),
            colors =
                IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = LocalContentColor.current.copy(alpha = 0.14f),
                    contentColor = LocalContentColor.current,
                ),
        ) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (playing) R.string.m3_pause else R.string.m3_play),
            )
        }
        Spacer(Modifier.width(8.dp))
        val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        LinearWavyProgressIndicator(
            progress = { fraction },
            color = LocalContentColor.current,
            trackColor = LocalContentColor.current.copy(alpha = 0.24f),
            amplitude = { if (playing) 1f else 0f },
            modifier =
                Modifier.weight(1f).height(24.dp).padding(vertical = 4.dp).pointerInput(file) {
                    detectTapGestures { tap ->
                        val p = ensurePlayer()
                        val total = if (p.duration > 0) p.duration else duration
                        if (total > 0) {
                            val target = (tap.x / size.width * total).toLong()
                            p.seekTo(target)
                            position = target
                        }
                    }
                },
        )
        Spacer(Modifier.width(8.dp))
        val shown = (if (position > 0) position else duration) / 1000
        Text("%d:%02d".format(shown / 60, shown % 60), style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.size(4.dp))
    }
}

/**
 * A video playing inside its chat bubble. Tap it to show the play/pause and full-screen controls,
 * which fade out again after a second of playback.
 */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@Composable
fun InlineVideoPlayer(file: File, onFullScreen: () -> Unit, onEnded: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var playing by remember(file) { mutableStateOf(true) }
    var controls by remember(file) { mutableStateOf(false) }
    val player =
        remember(file) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
                playWhenReady = true
            }
        }
    DisposableEffect(player) {
        val listener =
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    playing = isPlaying
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) onEnded()
                }
            }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(controls, playing) {
        if (controls && playing) {
            delay(CONTROLS_TIMEOUT_MS)
            controls = false
        }
    }
    Box(
        modifier.background(Color.Black).pointerInput(Unit) { detectTapGestures(onTap = { controls = !controls }) },
        contentAlignment = Alignment.Center,
    ) {
        androidx.media3.ui.compose.ContentFrame(player, Modifier.matchParentSize())
        AnimatedVisibility(controls || !playing, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.matchParentSize()) {
            Box(Modifier.background(Color.Black.copy(alpha = 0.3f))) {
                FilledTonalIconButton(
                    onClick = { if (player.isPlaying) player.pause() else player.play() },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.align(Alignment.Center).size(IconButtonDefaults.mediumContainerSize()),
                ) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        stringResource(if (playing) R.string.m3_pause else R.string.m3_play),
                    )
                }
                IconButton(
                    onClick = {
                        player.pause()
                        onFullScreen()
                    },
                    modifier = Modifier.align(Alignment.BottomEnd),
                ) { Icon(Icons.Rounded.Fullscreen, stringResource(R.string.m3_full_screen), tint = Color.White) }
            }
        }
    }
}
