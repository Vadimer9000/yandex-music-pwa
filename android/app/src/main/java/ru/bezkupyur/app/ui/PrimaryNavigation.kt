package ru.bezkupyur.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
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

private data class Destination(val tab: AppTab, val outline: ImageVector, val filled: ImageVector)
private val destinations = listOf(
    Destination(AppTab.WAVE, Icons.Outlined.Waves, Icons.Filled.Waves),
    Destination(AppTab.MY, Icons.Outlined.LibraryMusic, Icons.Filled.LibraryMusic),
    Destination(AppTab.SEARCH, Icons.Outlined.Search, Icons.Filled.Search),
    Destination(AppTab.UNCENSORED, Icons.Outlined.Shield, Icons.Filled.Shield))

@Composable
internal fun PrimaryNavigation(activeTab: AppTab, showUncensoredTab: Boolean = true, onSelect: (AppTab) -> Unit) {
    val visibleDestinations = destinations.filter { showUncensoredTab || it.tab != AppTab.UNCENSORED }
    Column(Modifier.fillMaxWidth().background(BgDark.copy(alpha = 0.94f)).navigationBarsPadding()) {
        HorizontalDivider(color = Hairline)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val style = MaterialTheme.typography.labelMedium
            // Use the same text measurer and font scale as Text, then choose a shared size
            // that leaves a small safety margin inside each destination's padded width.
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
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                visibleDestinations.forEach { destination ->
                    val selected = activeTab == destination.tab || (activeTab == AppTab.OFFLINE && destination.tab == AppTab.MY)
                    val tint = animateColorAsState(if (selected) Ink else Muted, tween(180), label = "navigation tint").value
                    Column(Modifier.weight(1f).heightIn(min = 64.dp)
                        .testTag("nav-${destination.tab.name}")
                        .selectable(selected, role = Role.Tab, onClick = { onSelect(destination.tab) })
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(if (selected) destination.filled else destination.outline, null,
                            Modifier.size(24.dp), tint = tint)
                        Text(destination.tab.title, modifier = Modifier.fillMaxWidth().heightIn(min = labelHeight), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = tint,
                            style = style, fontSize = labelSize, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
