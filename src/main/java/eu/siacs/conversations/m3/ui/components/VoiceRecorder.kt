package eu.siacs.conversations.m3.ui.components

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.Config
import eu.siacs.conversations.R
import eu.siacs.conversations.persistance.FileBackend
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TICK_MS = 80L
private const val MAX_AMPLITUDE = 32_767f
private const val FINISH_WAIT_MS = 400L

/** A running MediaRecorder writing a voice message, with pause support and elapsed time. */
private class Recording(context: Context) {
    val file: File
    private val recorder: MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
    private var startedAt = 0L
    private var accumulated = 0L
    var paused = false
        private set

    init {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) recorder.setPrivacySensitive(true)
        val format: Int
        if (Config.USE_OPUS_VOICE_MESSAGES && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            format = MediaRecorder.OutputFormat.OGG
            recorder.setOutputFormat(format)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
            recorder.setAudioEncodingBitRate(32_000)
        } else {
            format = MediaRecorder.OutputFormat.MPEG_4
            recorder.setOutputFormat(format)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.HE_AAC)
            recorder.setAudioSamplingRate(24_000)
            recorder.setAudioEncodingBitRate(28_000)
        }
        file = FileBackend.Cache(context).recording(format)
        file.parentFile?.mkdirs()
        recorder.setOutputFile(file.absolutePath)
        recorder.prepare()
        recorder.start()
        startedAt = SystemClock.elapsedRealtime()
    }

    fun elapsed(): Long = accumulated + if (paused) 0 else SystemClock.elapsedRealtime() - startedAt

    /** 0..1 loudness since the last call. */
    fun level(): Float = if (paused) 0f else runCatching { recorder.maxAmplitude / MAX_AMPLITUDE }.getOrDefault(0f).coerceIn(0f, 1f)

    fun togglePause() {
        runCatching {
            if (paused) {
                recorder.resume()
                startedAt = SystemClock.elapsedRealtime()
            } else {
                recorder.pause()
                accumulated += SystemClock.elapsedRealtime() - startedAt
            }
            paused = !paused
        }
    }

    /** Stops; returns the file when it holds a recording. */
    fun finish(keep: Boolean): File? {
        val ok = runCatching { recorder.stop() }.isSuccess
        recorder.release()
        if (!keep || !ok) {
            file.delete()
            return null
        }
        return file
    }
}

/**
 * Bottom sheet that records a voice message straight away. A cookie shape breathes with the
 * microphone level; the timer pauses and resumes; delete discards, send hands the file over.
 */
@Composable
fun VoiceRecorderSheet(onRecorded: (File) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val recording = remember { runCatching { Recording(context) }.getOrNull() }
    var elapsed by remember { mutableLongStateOf(0L) }
    var level by remember { mutableFloatStateOf(0f) }
    var paused by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    DisposableEffect(recording) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            if (!finished) recording?.finish(keep = false)
        }
    }
    LaunchedEffect(recording) {
        while (recording != null && !finished) {
            elapsed = recording.elapsed()
            level = recording.level()
            delay(TICK_MS)
        }
    }
    val scale by animateFloatAsState(1f + level * 0.45f, spring(dampingRatio = 0.55f, stiffness = 380f), label = "level")
    // a slow turn tied to the timer, so it holds still while paused
    val rotation = elapsed / 40f % 360f
    val close = { send: Boolean ->
        if (!finished) {
            finished = true
            scope.launch {
                val file = withContext(Dispatchers.IO) { recording?.finish(keep = send)?.also { delay(FINISH_WAIT_MS) } }
                sheetState.hide()
                if (file != null) onRecorded(file)
                onDismiss()
            }
        }
    }
    ModalBottomSheet(onDismissRequest = { close(false) }, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(120.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            rotationZ = rotation
                        }
                        .background(
                            if (paused) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primaryContainer,
                            MaterialShapes.Cookie9Sided.toShape(),
                        ),
                )
                Icon(
                    Icons.Rounded.Mic,
                    null,
                    Modifier.size(48.dp),
                    tint = if (paused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (recording == null) stringResource(R.string.unable_to_start_recording) else formatElapsed(elapsed),
                style = if (recording == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.displaySmall,
            )
            Text(
                stringResource(if (paused) R.string.m3_recording_paused else R.string.m3_recording),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedIconButton(
                    onClick = { close(false) },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
                ) { Icon(Icons.Rounded.Delete, stringResource(R.string.m3_recording_discard)) }
                FilledTonalIconButton(
                    onClick = {
                        recording?.togglePause()
                        paused = recording?.paused == true
                    },
                    enabled = recording != null,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
                ) {
                    Icon(
                        if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        stringResource(if (paused) R.string.m3_recording_resume else R.string.m3_recording_pause),
                    )
                }
                FilledIconButton(
                    onClick = { close(true) },
                    enabled = recording != null,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(IconButtonDefaults.largeContainerSize()),
                ) { Icon(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.send), Modifier.size(32.dp)) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun formatElapsed(ms: Long): String {
    val seconds = ms / 1000
    return "%d:%02d.%d".format(seconds / 60, seconds % 60, (ms % 1000) / 100)
}
