package ru.prorabprime.assistantprototype

import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import ru.prorabprime.designsystem.theme.Spacing

internal class VoicePlayback {
    var state by mutableStateOf(VoicePlaybackState())
        private set
    private var player: MediaPlayer? = null

    fun toggle(path: String) {
        val existing = player
        if (state.path == path && existing != null) {
            if (state.loading) return
            if (state.playing) existing.pause() else existing.start()
            state = state.copy(playing = !state.playing)
            return
        }
        release()
        val next = MediaPlayer()
        player = next
        state = VoicePlaybackState(path = path, loading = true)
        runCatching {
            next.setDataSource(path)
            next.setOnPreparedListener {
                it.start()
                state = VoicePlaybackState(path = path, playing = true, duration = it.duration)
            }
            next.setOnCompletionListener { state = state.copy(playing = false, position = 0) }
            next.setOnErrorListener { _, _, _ ->
                fail(path)
                true
            }
            next.prepareAsync()
        }.onFailure { fail(path) }
    }

    fun updatePosition() {
        player?.let { state = state.copy(position = it.currentPosition) }
    }

    private fun fail(path: String) {
        release()
        state = VoicePlaybackState(path = path, failed = true)
    }

    fun release() {
        player?.release()
        player = null
        state = VoicePlaybackState()
    }
}

internal data class VoicePlaybackState(
    val path: String? = null,
    val playing: Boolean = false,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val position: Int = 0,
    val duration: Int = 0,
)

@Composable
internal fun VoiceMessage(path: String, playback: VoicePlayback) {
    val wave by produceState(emptyList<Float>(), path) {
        value = withContext(Dispatchers.IO) { readWaveform(path) }
    }
    val state = playback.state.takeIf { it.path == path } ?: VoicePlaybackState()
    LaunchedEffect(state.playing) {
        if (state.playing) {
            while (true) {
                delay(PLAYBACK_TICK_MS)
                playback.updatePosition()
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
        FilledIconButton(enabled = !state.loading, onClick = { playback.toggle(path) }) {
            if (state.playing) {
                PauseGlyph()
            } else {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Воспроизвести голосовое сообщение")
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            val progress = if (state.duration > 0) state.position.toFloat() / state.duration else 0f
            Waveform(wave, progress)
            Text(
                text = when {
                    state.failed -> "Не удалось воспроизвести"
                    state.duration > 0 -> "${voiceTime(state.position)} / ${voiceTime(state.duration)}"
                    else -> "Голосовое сообщение"
                },
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun Waveform(peaks: List<Float>, progress: Float) {
    val played = MaterialTheme.colorScheme.primary
    val pending = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.35f)
    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val samples = peaks.ifEmpty { listOf(0f) }
        val space = size.width / samples.size
        samples.forEachIndexed { index, peak ->
            val x = space * (index + 0.5f)
            val height = (size.height * peak).coerceAtLeast(3.dp.toPx())
            drawLine(
                color = if (index < progress * samples.size) played else pending,
                start = Offset(x, (size.height - height) / 2),
                end = Offset(x, (size.height + height) / 2),
                strokeWidth = (space / 2).coerceAtMost(3.dp.toPx()),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun PauseGlyph() {
    val color = MaterialTheme.colorScheme.onPrimary
    Canvas(Modifier.size(24.dp).semantics { contentDescription = "Приостановить воспроизведение" }) {
        val barWidth = size.width / 6
        val barHeight = size.height * 2 / 3
        val top = (size.height - barHeight) / 2
        val gap = 4.dp.toPx()
        val left = center.x - gap / 2 - barWidth
        drawRect(color, Offset(left, top), Size(barWidth, barHeight))
        drawRect(color, Offset(left + barWidth + gap, top), Size(barWidth, barHeight))
    }
}

internal fun voiceTime(milliseconds: Int): String {
    val seconds = milliseconds / MILLIS_PER_SECOND
    return String.format(Locale.ROOT, "%d:%02d", seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
}

private fun readWaveform(path: String): List<Float> {
    val bytes = runCatching { File(path).readBytes() }.getOrNull() ?: return emptyList()
    val samples = (bytes.size - WAV_HEADER_SIZE) / 2
    if (samples < WAVEFORM_BARS) return emptyList()
    return List(WAVEFORM_BARS) { bar ->
        val first = samples * bar / WAVEFORM_BARS
        val end = samples * (bar + 1) / WAVEFORM_BARS
        var peak = 0
        for (sample in first until end) {
            val i = WAV_HEADER_SIZE + sample * 2
            val value = (bytes[i + 1].toInt() shl Byte.SIZE_BITS) or (bytes[i].toInt() and LOW_BYTE)
            peak = maxOf(peak, abs(value))
        }
        peak.toFloat() / MAX_SAMPLE
    }
}

private const val MILLIS_PER_SECOND = 1_000
private const val SECONDS_PER_MINUTE = 60
private const val PLAYBACK_TICK_MS = 150L
private const val WAV_HEADER_SIZE = 44
private const val WAVEFORM_BARS = 32
private const val LOW_BYTE = 0xff
private const val MAX_SAMPLE = 32_768
