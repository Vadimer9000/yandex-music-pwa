package ru.bezkupyur.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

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
 *
 * The Canvas track leaves a 4 dp gap around the transparent ring thumb. Pressing
 * or dragging enlarges the ring without changing the component's layout bounds.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    // Slider's source reports dragging after touch slop; observe the initial down
    // separately so a held press gives immediate visual feedback.
    var pointerPressed by remember { mutableStateOf(false) }
    val ringRadius = if (enabled && (pointerPressed || pressed || dragged)) 11.dp else 8.dp
    // Read theme colours during composition, outside Canvas draw lambdas.
    val activeColor = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.38f)
    val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.24f else 0.12f)
    Slider(
        value = normalizedProgress,
        onValueChange = { onSeek(it.coerceIn(0f, 1f)) },
        enabled = enabled,
        interactionSource = interactionSource,
        valueRange = 0f..1f,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics {
                contentDescription = "Позиция воспроизведения"
                stateDescription = when (playbackState) {
                    PlaybackState.Playing -> "Воспроизведение"
                    PlaybackState.Paused -> "Пауза"
                    PlaybackState.Buffering -> "Буферизация"
                }
            }
            .pointerInput(enabled) {
                try {
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        pointerPressed = true
                        waitForUpOrCancellation(pass = PointerEventPass.Initial)
                        pointerPressed = false
                    }
                } finally {
                    pointerPressed = false
                }
            },
        thumb = {
            // Fixed bounds keep the timeline and touch geometry still on press.
            Canvas(Modifier.size(32.dp).testTag("playback-progress-thumb")) {
                drawCircle(activeColor, radius = ringRadius.toPx(), style = Stroke(2.dp.toPx()))
            }
        },
        track = { slider ->
            Canvas(Modifier.fillMaxWidth().height(32.dp).testTag("playback-progress-track")) {
                val fraction = slider.value.coerceIn(0f, 1f)
                val position = size.width * fraction
                val strokeWidth = 4.dp.toPx()
                val capRadius = strokeWidth / 2f
                // Include both strokes' outer edges to leave a real 4 dp gap.
                val clearance = ringRadius.toPx() + 1.dp.toPx() + 4.dp.toPx() + capRadius
                val playedEnd = position - clearance
                val remainingStart = position + clearance
                val baseline = size.height / 2f
                // Slider mirrors touch/keyboard input in RTL; mirror the drawing too.
                scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                    if (playedEnd > capRadius) {
                        drawLine(activeColor, Offset(capRadius, baseline),
                            Offset(playedEnd, baseline), strokeWidth, StrokeCap.Round)
                    }
                    if (remainingStart < size.width - capRadius) {
                        drawLine(inactiveColor, Offset(remainingStart, baseline),
                            Offset(size.width - capRadius, baseline), strokeWidth, StrokeCap.Round)
                    }
                }
            }
        },
    )
}
