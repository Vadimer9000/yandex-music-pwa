package ru.bezkupyur.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/** Playback state exposed by [PlaybackProgress]. */
enum class PlaybackState {
    Playing,
    Paused,
    Buffering,
}

/**
 * A normalized playback timeline.
 *
 * [progress] is always a fraction from 0f to 1f. [durationMs] is used to
 * determine whether seeking is available. Unknown or nonpositive durations
 * disable seeking. [onSeek] receives a normalized fraction on every user change;
 * the caller owns the progress and updates it after handling the callback.
 * Playback state does not prevent seeking while paused or buffering.
 */
@Composable
fun PlaybackProgress(
    progress: Float,
    durationMs: Long,
    playbackState: PlaybackState,
    onSeek: (progress: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalizedProgress = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    val enabled = durationMs > 0L
    Slider(
        value = normalizedProgress,
        onValueChange = { onSeek(it.coerceIn(0f, 1f)) },
        enabled = enabled,
        valueRange = 0f..1f,
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Позиция воспроизведения"
                stateDescription = when (playbackState) {
                    PlaybackState.Playing -> "Воспроизведение"
                    PlaybackState.Paused -> "Пауза"
                    PlaybackState.Buffering -> "Буферизация"
                }
            },
    )
}
