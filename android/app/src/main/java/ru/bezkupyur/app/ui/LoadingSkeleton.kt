package ru.bezkupyur.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun ShimmerBlock(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "loading skeleton")
    val phase = transition.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "shimmer").value
    val distance = with(LocalDensity.current) { 320.dp.toPx() }
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(
        listOf(RaisedDark, androidx.compose.ui.graphics.lerp(RaisedDark, androidx.compose.material3.MaterialTheme.colorScheme.onSurface, 0.12f), RaisedDark),
        start = Offset(phase * distance, 0f), end = Offset((phase + 1f) * distance, distance))))
}

@Composable
internal fun LoadingTracks() {
    // This placeholder also lives inside lazy-list items; its parent owns scrolling.
    Column(Modifier.fillMaxWidth().semantics { contentDescription = "Загрузка треков" }
        .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(6) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShimmerBlock(Modifier.size(48.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShimmerBlock(Modifier.fillMaxWidth(0.8f).height(16.dp))
                    ShimmerBlock(Modifier.fillMaxWidth(0.5f).height(12.dp))
                }
            }
        }
    }
}
