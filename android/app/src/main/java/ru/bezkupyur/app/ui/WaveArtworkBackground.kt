package ru.bezkupyur.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val AtmospherePeriod = (2 * PI).toFloat()

/** Color is already animated by rememberArtworkColorState; motion never reads it in composition. */
@Composable
internal fun WaveArtworkBackground(
    artworkColor: State<Color>,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val phase = remember { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(isPlaying, lifecycle) {
        if (isPlaying) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Cancellation keeps the current phase on pause, hiding the screen, or backgrounding.
            phase.snapTo(phase.value % AtmospherePeriod)
            phase.animateTo(phase.value + AtmospherePeriod,
                infiniteRepeatable(tween(24_000, easing = LinearEasing)))
        }
    }
    Box(modifier.testTag("wave-artwork-background").drawWithCache {
        val tint = artworkColor.value
        val radius = size.maxDimension * 0.82f
        // Cache shaders until the palette or bounds change; movement only transforms the canvas.
        val brushes = listOf(tint, lerp(tint, Color.White, 0.16f), lerp(tint, Color.Black, 0.12f))
            .map { color ->
                Brush.radialGradient(listOf(color.copy(alpha = 0.22f),
                    color.copy(alpha = 0.08f), color.copy(alpha = 0f)),
                    center = Offset.Zero, radius = radius.coerceAtLeast(1f))
            }
        onDrawBehind {
            val turn = phase.value
            brushes.forEachIndexed { index, brush ->
                val angle = turn + index * AtmospherePeriod / 3f
                val x = size.width * (0.5f + cos(angle) * 0.34f)
                val y = size.height * (0.5f + sin(angle) * 0.32f)
                val pulse = 0.94f + sin(turn * 2f + index * 2.1f) * 0.10f
                translate(x, y) {
                    scale(pulse, pivot = Offset.Zero) {
                        drawCircle(brush, radius = radius, center = Offset.Zero)
                    }
                }
            }
        }
    })
}

@Composable
internal fun WaveArtworkCard(
    artworkColor: State<Color>,
    expanded: Boolean,
    isPlaying: Boolean,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(28.dp)
    val palette = LocalMusicPalette.current
    val surface = palette.surface
    val glass = palette.glass
    val glassBorder = palette.glassBorder
    val safeArtworkTint = artworkTintForSurface(artworkColor.value, surface)
    Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        if (expanded) WaveArtworkBackground(artworkColor, isPlaying, Modifier.matchParentSize())
        Surface(
            shape = shape,
            color = Color.Transparent,
            contentColor = Ink,
            border = null,
            modifier = Modifier.fillMaxWidth().testTag("wave-card")
        ) {
            Box(Modifier.drawWithCache {
                val tint = safeArtworkTint
                val fill = Brush.verticalGradient(
                    listOf(
                        lerp(surface.copy(alpha = 0.62f), tint, 0.20f),
                        lerp(surface.copy(alpha = 0.46f), tint, 0.10f),
                        glass
                    )
                )
                val rightGlow = Brush.radialGradient(
                    colors = listOf(tint.copy(alpha = 0.26f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.22f),
                    radius = size.maxDimension * 0.65f
                )
                val border = Brush.verticalGradient(
                    listOf(glassBorder.copy(alpha = glassBorder.alpha * 1.3f), glassBorder.copy(alpha = glassBorder.alpha * 0.45f))
                )
                val outline = shape.createOutline(size, layoutDirection, this)
                val stroke = Stroke(1.dp.toPx())
                onDrawWithContent {
                    drawRect(fill)
                    drawCircle(rightGlow, radius = size.maxDimension * 0.65f, center = Offset(size.width * 0.88f, size.height * 0.22f))
                    drawContent()
                    drawOutline(outline, border, style = stroke)
                }
            }, content = content)
        }
    }
}
