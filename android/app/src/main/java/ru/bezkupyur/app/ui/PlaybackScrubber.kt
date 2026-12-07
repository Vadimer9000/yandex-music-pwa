package ru.bezkupyur.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

private const val WavePeriod = (2 * PI).toFloat()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaybackScrubber(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>,
    isPlaying: Boolean = false,
    trackId: String? = null
) {
    val foreground = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f)
    val trackColor = Hairline
    val phase = remember(trackId) { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val fraction = ((value - valueRange.start) /
        (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)).coerceIn(0f, 1f)
    val animate = isPlaying && enabled && fraction > 0f && fraction < 1f
    LaunchedEffect(animate, lifecycle, phase) {
        if (animate) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Cancellation keeps the current phase on pause. A full turn is visually
            // identical, so repeat without a jump and honour the system animation scale.
            phase.snapTo(phase.value % WavePeriod)
            phase.animateTo(phase.value + WavePeriod,
                infiniteRepeatable(tween(3600, easing = LinearEasing)))
        }
    }
    Slider(
        value = value, onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        enabled = enabled, valueRange = valueRange,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .semantics { contentDescription = "Позиция воспроизведения" },
        thumb = { Box(Modifier.size(12.dp).clip(CircleShape).background(foreground)) },
        track = { slider ->
            Box(Modifier.fillMaxWidth().height(28.dp).testTag("playback-timeline")
                .drawWithCache {
                    val paths = Array(3) { Path() }
                    val rainbow = Brush.horizontalGradient(listOf(
                        Color(0xFF69D9F5), Color(0xFF9A8BFA), Color(0xFFF18BBC), Color(0xFFFFCA78)))
                    val baseline = size.height / 2f
                    val lineWidth = 4.dp.toPx()
                    val amplitude = 10.dp.toPx()
                    val wavelength = 52.dp.toPx()
                    // Bounded work at every screen width; paths and brush are reused.
                    val steps = ceil(size.width / 4.dp.toPx()).toInt().coerceIn(1, 180)
                    onDrawBehind {
                        val played = ((slider.value - valueRange.start) /
                            (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        // Reading the phase here invalidates drawing only, never layout
                        // or the full player composition. Seeking clips immediately.
                        val turn = phase.value
                        scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                            if (enabled && played > 0f) clipRect(
                                left = 0f, top = 0f, right = size.width * played,
                                bottom = baseline - lineWidth / 2
                            ) {
                                paths.forEachIndexed { layer, path ->
                                    path.rewind()
                                    path.moveTo(0f, baseline)
                                    for (step in 0..steps) {
                                        val x = size.width * step / steps
                                        val angle = x / wavelength * WavePeriod + turn + layer * 2.1f
                                        val height = amplitude * (0.55f + 0.45f * sin(angle)) *
                                            (1f - layer * 0.16f)
                                        path.lineTo(x, baseline - lineWidth / 2 - height)
                                    }
                                    path.lineTo(size.width, baseline)
                                    path.close()
                                    drawPath(path, rainbow, alpha = 0.32f + layer * 0.12f)
                                }
                            }
                            val start = Offset(0f, baseline)
                            drawLine(trackColor, start, Offset(size.width, baseline), lineWidth, StrokeCap.Round)
                            if (played > 0f) drawLine(foreground, start,
                                Offset(size.width * played, baseline), lineWidth, StrokeCap.Round)
                        }
                    }
                })
        }
    )
}
