package ru.bezkupyur.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val AppTab.title: String get() = when (this) {
    AppTab.WAVE -> "Волна"
    AppTab.MY -> "Медиатека"
    AppTab.SEARCH -> "Поиск"
    AppTab.UNCENSORED -> "Без купюр"
    AppTab.OFFLINE -> "Загрузки"
}

private data class Destination(val tab: AppTab, val icon: ImageVector)
private val destinations = listOf(
    Destination(AppTab.WAVE, PlayerIcons.WaveNav),
    Destination(AppTab.MY, PlayerIcons.LibraryNav),
    Destination(AppTab.SEARCH, PlayerIcons.SearchNav),
    Destination(AppTab.UNCENSORED, PlayerIcons.ShieldNav)
)

@Composable
internal fun PrimaryNavigation(activeTab: AppTab, showUncensoredTab: Boolean = true, onSelect: (AppTab) -> Unit) {
    val visibleDestinations = destinations.filter { showUncensoredTab || it.tab != AppTab.UNCENSORED }
    val palette = LocalMusicPalette.current
    Column(
        Modifier.fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        palette.floatingBar.copy(alpha = palette.floatingBar.alpha * 0.72f),
                        palette.floatingBar
                    )
                )
            )
            .navigationBarsPadding()
    ) {
        // Soft whisper edge instead of a harsh solid divider line.
        Box(
            Modifier.fillMaxWidth().height(0.75.dp)
                .background(palette.glassBorder.copy(alpha = palette.glassBorder.alpha * 0.6f))
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val style = MaterialTheme.typography.labelMedium
            // Keep shared single-line font size with a small safety margin on narrow screens.
            val widestLabel = visibleDestinations.maxBy { measurer.measure(it.tab.title, style, softWrap = false).size.width }.tab.title
            val available = with(density) {
                (maxWidth / visibleDestinations.size - 10.dp).toPx().toInt().coerceAtLeast(1)
            }
            val labelSize = remember(widestLabel, available, style, density, measurer) {
                var low = 4f
                var high = style.fontSize.value
                repeat(14) {
                    val candidate = (low + high) / 2f
                    val layout = measurer.measure(
                        widestLabel,
                        style.copy(fontSize = candidate.sp),
                        constraints = Constraints(maxWidth = available),
                        maxLines = 1,
                        softWrap = false
                    )
                    if (layout.multiParagraph.maxIntrinsicWidth > available) high = candidate else low = candidate
                }
                (low * 0.96f).sp
            }
            val labelHeight = with(density) {
                visibleDestinations.maxOf {
                    measurer.measure(it.tab.title, style.copy(fontSize = labelSize), softWrap = false).size.height
                }.toDp() + 2.dp
            }
            Row(Modifier.fillMaxWidth().selectableGroup().padding(vertical = 4.dp)) {
                visibleDestinations.forEach { destination ->
                    val selected = activeTab == destination.tab || (activeTab == AppTab.OFFLINE && destination.tab == AppTab.MY)
                    val tint by animateColorAsState(
                        if (selected) palette.text else palette.text.copy(alpha = 0.56f),
                        tween(180),
                        label = "navigation tint"
                    )
                    val pillColor by animateColorAsState(
                        if (selected) palette.accent.copy(alpha = 0.16f) else Color.Transparent,
                        tween(180),
                        label = "navigation pill"
                    )
                    Column(
                        Modifier.weight(1f)
                            .heightIn(min = 60.dp)
                            .testTag("nav-${destination.tab.name}")
                            .selectable(selected, role = Role.Tab, onClick = { onSelect(destination.tab) })
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .width(52.dp)
                                .clip(CircleShape)
                                .background(pillColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(destination.icon, null, Modifier.size(21.dp), tint = tint)
                        }
                        Text(
                            destination.tab.title,
                            modifier = Modifier.fillMaxWidth().heightIn(min = labelHeight),
                            textAlign = TextAlign.Center,
                            color = tint,
                            style = style,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = labelSize,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
