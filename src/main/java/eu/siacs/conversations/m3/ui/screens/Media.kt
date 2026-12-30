package eu.siacs.conversations.m3.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil3.compose.AsyncImage
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.ui.components.BackButton
import kotlinx.coroutines.delay
import java.io.File
import androidx.media3.ui.compose.material3.Player as PlayerView

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val PROGRESS_TICK_MS = 200L
private const val CONTROLS_TIMEOUT_MS = 1000L

/** Full-screen built-in viewer for images, videos and audio received in a chat. */
@Composable
fun MediaViewerRoute(uuid: String, messageUuid: String, controller: XmppController, onBack: () -> Unit) {
    val media = remember(uuid, messageUuid) { controller.mediaFile(uuid, messageUuid) }
    if (media == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val (file, mime) = media
    var chrome by remember { mutableStateOf(true) }
    val video = mime?.startsWith("video/") == true || mime?.startsWith("audio/") == true
    LaunchedEffect(chrome, video) {
        if (chrome && video) {
            delay(CONTROLS_TIMEOUT_MS)
            chrome = false
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (video) {
            VideoPlayer(file, showControls = chrome, onToggleControls = { chrome = !chrome })
        } else {
            ZoomableImage(file, onTap = { chrome = !chrome })
        }
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            TopAppBar(
                title = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { controller.open(uuid, messageUuid) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.m3_open_with))
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Black.copy(alpha = 0.45f),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
            )
        }
    }
}

@Composable
private fun ZoomableImage(file: File, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform =
        rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
            offset = if (scale > 1f) offset + pan * scale else Offset.Zero
        }
    AsyncImage(
        model = file,
        contentDescription = file.name,
        contentScale = ContentScale.Fit,
        modifier =
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = {
                            if (scale > 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = DOUBLE_TAP_ZOOM
                            }
                        },
                    )
                }
                .transformable(transform)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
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
