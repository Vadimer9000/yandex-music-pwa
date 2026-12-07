package ru.bezkupyur.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

private const val ProgressWavePeriod = (2 * PI).toFloat()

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
 * While seeking, a local preview follows the finger immediately; releasing the
 * pointer returns control to [progress]. Taps and drags use the same callback.
 * Playback state does not prevent seeking while paused or buffering.
 *
 * The Canvas track leaves a 4 dp gap around the transparent ring thumb. Pressing
 * or dragging enlarges the ring without changing the component's layout bounds.
 * Three waves taper to the played segment's edges. Playing moves the waves;
 * pause and buffering freeze their phase and ease their amplitude down to zero.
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
    var seekPreview by remember(durationMs) { mutableStateOf<Float?>(null) }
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
    val moving = enabled && playbackState == PlaybackState.Playing
    val amplitude = animateFloatAsState(
        targetValue = if (moving) 1f else 0f,
        animationSpec = tween(320),
        label = "playback-wave-amplitude",
    )
    val phase = remember { Animatable(0f) }
    val paths = remember { Array(3) { Path() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(moving, lifecycle) {
        if (moving) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Preserve phase on pause; a full turn has the same shape on repeat.
            // Animatable also respects the system animation duration scale.
            phase.snapTo(phase.value % ProgressWavePeriod)
            phase.animateTo(
                phase.value + ProgressWavePeriod,
                infiniteRepeatable(tween(3600, easing = LinearEasing)),
            )
        }
    }
    Slider(
        value = seekPreview ?: normalizedProgress,
        onValueChange = { value ->
            val fraction = value.coerceIn(0f, 1f)
            seekPreview = fraction
            onSeek(fraction)
        },
        onValueChangeFinished = { seekPreview = null },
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
            .pointerInput(enabled, durationMs) {
                try {
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        pointerPressed = true
                        // Observe release without treating Slider's consumed drag
                        // events as cancellation: the preview must survive moves.
                        do {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                        pointerPressed = false
                        seekPreview = null
                    }
                } finally {
                    pointerPressed = false
                    seekPreview = null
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
                        // State reads stay in the draw pass, avoiding recomposition
                        // on each frame. Reuse the paths and bound work on wide screens.
                        val waveAmplitude = amplitude.value * 10.dp.toPx()
                        val turn = phase.value
                        if (waveAmplitude > 0f) {
                            val width = playedEnd - capRadius
                            val steps = ceil(width / 2.dp.toPx()).toInt().coerceIn(1, 240)
                            val wavelength = 64.dp.toPx()
                            paths.forEachIndexed { layer, path ->
                                path.rewind()
                                for (step in 0..steps) {
                                    val t = step.toFloat() / steps
                                    val x = capRadius + width * t
                                    val taper = sin(PI * t).toFloat()
                                    val angle = (x / wavelength * (1f + layer * 0.12f)) *
                                        ProgressWavePeriod - turn + layer * 2.1f
                                    val y = baseline + sin(angle) * waveAmplitude *
                                        (1f - layer * 0.2f) * taper * taper
                                    if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(
                                    path,
                                    activeColor,
                                    alpha = 0.7f - layer * 0.2f,
                                    style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                        }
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
