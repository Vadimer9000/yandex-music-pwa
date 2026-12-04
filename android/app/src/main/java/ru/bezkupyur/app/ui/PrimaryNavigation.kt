package ru.bezkupyur.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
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
internal fun PrimaryNavigation(activeTab: AppTab, onSelect: (AppTab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(BgDark.copy(alpha = 0.94f)).navigationBarsPadding()) {
        HorizontalDivider(color = Hairline)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val style = MaterialTheme.typography.labelMedium
            // Measure all labels with the real font and accessibility scale; share a size
            // that fits the longest label, rather than clipping individual destinations.
            val widest = destinations.maxOf { measurer.measure(it.tab.title, style).size.width }.coerceAtLeast(1)
            val available = with(density) { (maxWidth / destinations.size - 8.dp).toPx() }
            val labelSize = (12f * minOf(1f, (available - with(density) { 1.dp.toPx() }).coerceAtLeast(1f) / widest)).sp
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                destinations.forEach { destination ->
                    val selected = activeTab == destination.tab || (activeTab == AppTab.OFFLINE && destination.tab == AppTab.MY)
                    Column(Modifier.weight(1f).heightIn(min = 64.dp)
                        .testTag("nav-${destination.tab.name}")
                        .selectable(selected, role = Role.Tab, onClick = { onSelect(destination.tab) })
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(if (selected) destination.filled else destination.outline, null,
                            Modifier.size(24.dp), tint = if (selected) Ink else Muted)
                        Text(destination.tab.title, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = if (selected) Ink else Muted,
                            style = style, fontSize = labelSize, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
