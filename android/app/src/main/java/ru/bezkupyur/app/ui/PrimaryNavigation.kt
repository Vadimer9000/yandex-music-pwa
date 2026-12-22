package ru.bezkupyur.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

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
        Row(
            Modifier.fillMaxWidth()
                .height(58.dp)
                .selectableGroup()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleDestinations.forEach { destination ->
                val selected = activeTab == destination.tab || (activeTab == AppTab.OFFLINE && destination.tab == AppTab.MY)
                val tint by animateColorAsState(
                    if (selected) palette.text else palette.text.copy(alpha = 0.56f),
                    tween(180),
                    label = "navigation tint"
                )
                val pillColor by animateColorAsState(
                    if (selected) palette.accent.copy(alpha = 0.18f) else Color.Transparent,
                    tween(180),
                    label = "navigation pill"
                )
                val iconScale by animateFloatAsState(
                    if (selected) 1.08f else 1f,
                    tween(180),
                    label = "navigation scale"
                )
                Box(
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .testTag("nav-${destination.tab.name}")
                        .semantics { contentDescription = destination.tab.title }
                        .selectable(selected, role = Role.Tab, onClick = { onSelect(destination.tab) }),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(pillColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            destination.icon,
                            contentDescription = null,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                            tint = tint
                        )
                    }
                }
            }
        }
    }
}
