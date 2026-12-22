package ru.bezkupyur.app.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.bezkupyur.app.data.Track
import kotlin.math.abs

@Composable
internal fun InlineSyncedLyrics(
    state: MainUiState,
    track: Track,
    positionMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
    tintColor: Color,
    onLoad: () -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(track.id, track.originalYandexTrackId, state.settings.offlineMode) { onLoad() }

    val trackId = (track.originalYandexTrackId ?: track.id).takeIf { it.isNotBlank() && it.all(Char::isDigit) }
    val pending = trackId != null && state.lyricsTrackId != trackId
    val parsed = remember(state.lyricsText, state.lyricsFormat) {
        state.lyricsText?.let { parseLyrics(it, state.lyricsFormat) }
    }

    // Smooth local clock between ViewModel's 500ms progress polls while the lyrics view is open.
    val livePositionMs by produceState(
        initialValue = positionMs,
        key1 = positionMs,
        key2 = isPlaying,
        key3 = isBuffering
    ) {
        value = positionMs
        if (isPlaying && !isBuffering) {
            val baseClock = SystemClock.elapsedRealtime()
            while (true) {
                delay(90L)
                value = positionMs + (SystemClock.elapsedRealtime() - baseClock)
            }
        }
    }

    val activeIndex = remember(parsed, livePositionMs) {
        if (parsed != null && parsed.isSynced) findActiveLyricIndex(parsed.lines, livePositionMs) else -1
    }

    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var followPlayback by remember(track.id) { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(dragged) {
        if (dragged) followPlayback = false
    }

    LaunchedEffect(track.id) {
        followPlayback = true
        listState.scrollToItem(0)
    }

    LaunchedEffect(activeIndex, followPlayback, parsed?.isSynced) {
        if (!followPlayback || parsed?.isSynced != true || activeIndex < 0) return@LaunchedEffect
        val viewport = listState.layoutInfo.viewportSize.height
        val targetOffset = if (viewport > 0) -(viewport / 3) else 0
        listState.animateScrollToItem(index = activeIndex, scrollOffset = targetOffset)
    }

    val consumeVerticalScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput) Offset(0f, available.y) else Offset.Zero

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                Velocity(0f, available.y)
        }
    }

    val cardColor = lerp(BgDark, tintColor, 0.24f).copy(alpha = 0.72f)
    val shape = RoundedCornerShape(20.dp)

    Surface(
        modifier = modifier.testTag("inline-lyrics"),
        shape = shape,
        color = cardColor,
        border = BorderStroke(1.dp, Ink.copy(alpha = 0.1f))
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        pending || state.lyricsLoading -> "Текст трека"
                        parsed?.isSynced == true -> "Живой текст"
                        parsed != null && parsed.lines.isNotEmpty() -> "Текст · без таймингов"
                        else -> "Текст трека"
                    },
                    modifier = Modifier.weight(1f),
                    color = Muted,
                    style = MaterialTheme.typography.labelMedium
                )
                IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Вернуть обложку", tint = Muted, modifier = Modifier.size(20.dp))
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    pending || state.lyricsLoading -> {
                        Column(
                            Modifier.align(Alignment.Center).padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(24.dp), color = Accent, strokeWidth = 2.dp)
                            Text("Загружаем текст…", color = Muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    state.lyricsError != null -> {
                        Column(
                            Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                state.lyricsError,
                                color = Ink,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(onClick = onLoad) { Text("Повторить") }
                        }
                    }

                    parsed == null || parsed.lines.isEmpty() -> {
                        Text(
                            text = state.lyricsUnavailable ?: "Текст для этой записи не найден",
                            modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                            color = Muted,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .nestedScroll(consumeVerticalScroll)
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            0.12f to Color.Black,
                                            0.88f to Color.Black,
                                            1f to Color.Transparent
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                },
                            contentPadding = PaddingValues(start = 16.dp, end = 24.dp, top = 28.dp, bottom = 44.dp),
                            verticalArrangement = Arrangement.spacedBy(if (parsed.isSynced) 12.dp else 8.dp)
                        ) {
                            itemsIndexed(
                                items = parsed.lines,
                                key = { index, line -> "${line.timeMs ?: -1L}:$index" }
                            ) { index, line ->
                                if (parsed.isSynced && line.timeMs != null) {
                                    val isActive = index == activeIndex
                                    val distance = if (activeIndex >= 0) abs(index - activeIndex) else 2
                                    val targetColor = when {
                                        isActive -> Ink
                                        distance == 1 -> Ink.copy(alpha = 0.62f)
                                        else -> Ink.copy(alpha = 0.34f)
                                    }
                                    val textColor by animateColorAsState(
                                        targetValue = targetColor,
                                        animationSpec = tween(220),
                                        label = "lyric-color"
                                    )
                                    val textScale by animateFloatAsState(
                                        targetValue = if (isActive) 1.05f else 0.96f,
                                        animationSpec = tween(220),
                                        label = "lyric-scale"
                                    )
                                    Text(
                                        text = line.text,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                followPlayback = true
                                                onSeek(line.timeMs)
                                            }
                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                            .graphicsLayer {
                                                scaleX = textScale
                                                scaleY = textScale
                                                transformOrigin = TransformOrigin(0f, 0.5f)
                                            },
                                        color = textColor,
                                        fontSize = 18.sp,
                                        lineHeight = 25.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                    )
                                } else {
                                    Text(
                                        text = line.text,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                        color = Ink.copy(alpha = 0.88f),
                                        fontSize = 16.sp,
                                        lineHeight = 23.sp
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = !followPlayback && parsed.isSynced && activeIndex >= 0,
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(150)),
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                        ) {
                            Surface(
                                onClick = {
                                    followPlayback = true
                                    scope.launch {
                                        val viewport = listState.layoutInfo.viewportSize.height
                                        val targetOffset = if (viewport > 0) -(viewport / 3) else 0
                                        listState.animateScrollToItem(activeIndex, targetOffset)
                                    }
                                },
                                shape = CircleShape,
                                color = CardDark.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, Accent.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.MyLocation, null, tint = Accent, modifier = Modifier.size(14.dp))
                                    Text("К текущей строке", color = Ink, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
