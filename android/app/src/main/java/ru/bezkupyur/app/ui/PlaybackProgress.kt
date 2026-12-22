package ru.bezkupyur.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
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
 * A normalized playback timeline with a single delicate micro-wave while playing
 * and a small solid dot thumb that expands smoothly only while dragging.
 *
 * [progress] is always a fraction from 0f to 1f. [durationMs] is used to
 * determine whether seeking is available. Unknown or nonpositive durations
 * disable seeking. [onSeek] receives the final normalized fraction after a tap
 * or completed drag; a cancelled or multi-touch gesture does not seek.
 * [onScrubPreview] follows the finger and is cleared on release or cancellation. The
 * caller owns the progress and updates it after handling the callback.
 * Playback state does not prevent seeking while paused or buffering.
 */
@Composable
fun PlaybackProgress(
    progress: Float,
    durationMs: Long,
    playbackState: PlaybackState,
    onSeek: (progress: Float) -> Unit,
    modifier: Modifier = Modifier,
    onScrubPreview: (Float?) -> Unit = {},
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
) {
    val normalizedProgress = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    val enabled = durationMs > 0L
    var isDragging by remember(durationMs) { mutableStateOf(false) }
    var dragProgress by remember(durationMs) { mutableStateOf(0f) }
    val displayedProgress = if (isDragging) dragProgress else normalizedProgress
    val seek = rememberUpdatedState(onSeek)
    val preview = rememberUpdatedState(onScrubPreview)
    val currentProgress = rememberUpdatedState(normalizedProgress)
    val direction = LocalLayoutDirection.current
    val thumbRadiusState = animateFloatAsState(
        targetValue = if (enabled && isDragging) 6.75f else 4.5f,
        animationSpec = tween(160),
        label = "playback-thumb-radius",
    )
    // Read theme colours during composition, outside Canvas draw lambdas.
    val resolvedActiveColor = activeColor.copy(alpha = activeColor.alpha * if (enabled) 1f else 0.38f)
    val resolvedInactiveColor = inactiveColor.copy(alpha = inactiveColor.alpha * if (enabled) 1f else 0.5f)
    val moving = enabled && !isDragging && playbackState == PlaybackState.Playing
    val amplitude = animateFloatAsState(
        targetValue = if (moving) 1f else 0f,
        animationSpec = tween(300),
        label = "playback-wave-amplitude",
    )
    val phase = remember { Animatable(0f) }
    val wavePath = remember { Path() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(moving, lifecycle) {
        if (moving) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Preserve phase on pause; a full turn has the same shape on repeat.
            // Animatable also respects the system animation duration scale.
            phase.snapTo(phase.value % ProgressWavePeriod)
            phase.animateTo(
                phase.value + ProgressWavePeriod,
                infiniteRepeatable(tween(2400, easing = LinearEasing)),
            )
        }
    }
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().height(40.dp)
            // Keep the expanded solid dot inside bounds even at 0% and 100%.
            .padding(horizontal = 8.dp)
            .pointerInput(enabled, durationMs, direction) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    if (down.isConsumed) return@awaitEachGesture

                    fun fractionAt(x: Float): Float {
                        val fraction = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        return if (direction == LayoutDirection.Rtl) 1f - fraction else fraction
                    }

                    var dragging = false
                    var completed = false
                    var lastX = down.position.x
                    dragProgress = currentProgress.value
                    isDragging = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // Keep ownership tied to the original finger. A second
                            // pointer or external cancellation discards the preview.
                            if (change.isConsumed || event.changes.any { it.id != down.id && it.pressed }) break
                            lastX = change.position.x
                            val movement = change.position - down.position
                            val horizontal = kotlin.math.abs(movement.x)
                            val vertical = kotlin.math.abs(movement.y)
                            if (!dragging) {
                                when {
                                    horizontal > viewConfiguration.touchSlop && horizontal >= vertical -> {
                                        dragging = true
                                        dragProgress = fractionAt(change.position.x)
                                        preview.value(dragProgress)
                                        change.consume()
                                    }
                                    vertical > viewConfiguration.touchSlop && vertical > horizontal -> break
                                }
                            } else {
                                dragProgress = fractionAt(change.position.x)
                                preview.value(dragProgress)
                                change.consume()
                            }
                            // Handle release after direction arbitration too: a
                            // quick drag can first cross touch slop in its up event.
                            // Synthetic cancellation was rejected above as consumed.
                            if (!change.pressed) {
                                completed = event.type == PointerEventType.Release
                                change.consume()
                                break
                            }
                        }
                        if (completed) {
                            val target = if (dragging) dragProgress else fractionAt(lastX)
                            seek.value(target)
                        }
                    } finally {
                        isDragging = false
                        preview.value(null)
                    }
                }
            }
            .semantics {
                contentDescription = "Позиция воспроизведения"
                progressBarRangeInfo = ProgressBarRangeInfo(displayedProgress, 0f..1f)
                if (!enabled) disabled()
                setProgress { value ->
                    if (enabled && value.isFinite()) {
                        seek.value(value.coerceIn(0f, 1f))
                        true
                    } else false
                }
                stateDescription = when (playbackState) {
                    PlaybackState.Playing -> "Воспроизведение"
                    PlaybackState.Paused -> "Пауза"
                    PlaybackState.Buffering -> "Буферизация"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().height(20.dp).testTag("playback-progress-track")) {
            val fraction = displayedProgress
            val position = size.width * fraction
            val strokeWidth = 2.8.dp.toPx()
            val capRadius = strokeWidth / 2f
            val baseline = size.height / 2f
            // Mirror drawing and touch coordinates together in RTL.
            scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                // Draw remaining track first so the played segment joins cleanly at the dot.
                if (position < size.width - capRadius) {
                    drawLine(
                        resolvedInactiveColor,
                        Offset(position.coerceAtLeast(capRadius), baseline),
                        Offset(size.width - capRadius, baseline),
                        strokeWidth,
                        StrokeCap.Round,
                    )
                }
                if (position > capRadius) {
                    val playedStart = capRadius
                    val playedEnd = position.coerceAtLeast(playedStart)
                    val width = playedEnd - playedStart
                    val waveAmplitude = amplitude.value * 2.5.dp.toPx()
                    val turn = phase.value
                    if (waveAmplitude > 0.08f && width > 8.dp.toPx()) {
                        val steps = ceil(width / 2.dp.toPx()).toInt().coerceIn(8, 220)
                        val wavelength = 24.dp.toPx()
                        val taperEdge = 10.dp.toPx().coerceAtMost(width * 0.3f)
                        wavePath.rewind()
                        for (step in 0..steps) {
                            val t = step.toFloat() / steps
                            val x = playedStart + width * t
                            val edgeStart = ((x - playedStart) / taperEdge.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val edgeEnd = ((playedEnd - x) / taperEdge.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val envelope = minOf(edgeStart, edgeEnd)
                            val angle = (x / wavelength) * ProgressWavePeriod - turn
                            val y = baseline + sin(angle) * waveAmplitude * envelope
                            if (step == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                        }
                        drawPath(
                            wavePath,
                            resolvedActiveColor,
                            style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    } else {
                        drawLine(
                            resolvedActiveColor,
                            Offset(playedStart, baseline),
                            Offset(playedEnd, baseline),
                            strokeWidth,
                            StrokeCap.Round,
                        )
                    }
                }
            }
        }
        // Constraints are available on the first frame; Alignment.CenterStart mirrors automatically in RTL.
        // Keep thumb bounds constant so expanding on drag never shifts layout.
        Canvas(
            Modifier.align(Alignment.CenterStart)
                .offset(x = maxWidth * displayedProgress - 16.dp)
                .size(32.dp)
                .testTag("playback-progress-thumb")
        ) {
            drawCircle(resolvedActiveColor, radius = thumbRadiusState.value.dp.toPx())
        }
    }
}
