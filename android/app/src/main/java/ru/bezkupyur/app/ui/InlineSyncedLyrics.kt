package ru.bezkupyur.app.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.bezkupyur.app.data.Track
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Four-dot pulsing indicator used for intro, instrumental breaks, pause, and loading. */
@Composable
internal fun InstrumentalDots(
    animated: Boolean,
    modifier: Modifier = Modifier,
    dotSize: Dp = 8.dp,
    spacing: Dp = 8.dp,
    color: Color = Color.White
) {
    val transition = rememberInfiniteTransition(label = "instrumental-dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "instrumental-phase"
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(4) { index ->
            Box(
                Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        if (animated) {
                            val wave = (sin(phase - index * 0.78f) + 1f) * 0.5f
                            alpha = 0.28f + wave * 0.68f
                            val scale = 0.84f + wave * 0.24f
                            scaleX = scale
                            scaleY = scale
                        } else {
                            alpha = 0.36f
                            scaleX = 0.9f
                            scaleY = 0.9f
                        }
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Shared synced lyrics view used both in the compact main-screen rounded card
 * and in the full-screen lyrics mode.
 */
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
    modifier: Modifier = Modifier,
    fullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null
) {
    LaunchedEffect(track.id, track.originalYandexTrackId, state.settings.offlineMode) { onLoad() }

    val trackId = (track.originalYandexTrackId ?: track.id).takeIf { it.isNotBlank() && it.all(Char::isDigit) }
    val pending = trackId != null && state.lyricsTrackId != trackId
    val parsed = remember(state.lyricsText, state.lyricsFormat) {
        state.lyricsText?.let { parseLyrics(it, state.lyricsFormat) }
    }

    // Smooth local clock between ViewModel's 500ms progress polls while the lyrics view is open.
    var livePositionMs by remember(positionMs) { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, isPlaying, isBuffering) {
        livePositionMs = positionMs
        if (isPlaying && !isBuffering) {
            val baseClock = SystemClock.elapsedRealtime()
            while (true) {
                delay(90L)
                livePositionMs = positionMs + (SystemClock.elapsedRealtime() - baseClock)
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

    LaunchedEffect(activeIndex, followPlayback, parsed?.isSynced, fullscreen) {
        if (!followPlayback || parsed?.isSynced != true || activeIndex < 0) return@LaunchedEffect
        val viewport = listState.layoutInfo.viewportSize.height
        val targetOffset = if (viewport > 0) -(viewport / (if (fullscreen) 3 else 3)) else 0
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

    val bodyContent: @Composable () -> Unit = {
        LyricsBody(
            state = state,
            pending = pending,
            parsed = parsed,
            activeIndex = activeIndex,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            livePositionMs = livePositionMs,
            listState = listState,
            followPlayback = followPlayback,
            fullscreen = fullscreen,
            consumeVerticalScroll = consumeVerticalScroll,
            onRetry = onLoad,
            onSeek = { ms ->
                followPlayback = true
                onSeek(ms)
            },
            onReturnToActive = {
                followPlayback = true
                scope.launch {
                    val viewport = listState.layoutInfo.viewportSize.height
                    val targetOffset = if (viewport > 0) -(viewport / 3) else 0
                    listState.animateScrollToItem(activeIndex.coerceAtLeast(0), targetOffset)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }

    if (fullscreen) {
        Box(modifier.fillMaxSize().testTag("fullscreen-lyrics")) {
            bodyContent()
            // Dense soft scrim beneath the floating mini-player so scrolled lines never muddy text behind it.
            Box(
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(116.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.45f to Color(0xFF0C0A0C).copy(alpha = 0.72f),
                            1f to Color(0xFF0C0A0C).copy(alpha = 0.96f)
                        )
                    )
            )
        }
    } else {
        val cardShape = RoundedCornerShape(26.dp)
        // Soft translucent dark glass tinted subtly by the artwork palette without harsh borders.
        val glassBrush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.085f),
                Color.White.copy(alpha = 0.055f),
                tintColor.copy(alpha = 0.06f)
            )
        )
        Box(
            modifier = modifier
                .testTag("inline-lyrics")
                .clip(cardShape)
                .background(glassBrush)
                .border(
                    width = 0.75.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.11f),
                            Color.White.copy(alpha = 0.03f)
                        )
                    ),
                    shape = cardShape
                )
        ) {
            bodyContent()

            // Compact top-right expand control (no "Живой текст" title and no "×" button).
            val expandAction = onToggleFullscreen ?: onClose
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                    .clickable(onClick = expandAction)
                    .semantics { contentDescription = "Развернуть текст на весь экран" }
                    .testTag("lyrics-expand-button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PlayerIcons.ExpandDiagonal,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun LyricsBody(
    state: MainUiState,
    pending: Boolean,
    parsed: ParsedLyrics?,
    activeIndex: Int,
    isPlaying: Boolean,
    isBuffering: Boolean,
    livePositionMs: Long,
    listState: androidx.compose.foundation.lazy.LazyListState,
    followPlayback: Boolean,
    fullscreen: Boolean,
    consumeVerticalScroll: NestedScrollConnection,
    onRetry: () -> Unit,
    onSeek: (Long) -> Unit,
    onReturnToActive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFontSize: TextUnit = if (fullscreen) 25.sp else 21.sp
    val activeLineHeight: TextUnit = if (fullscreen) 33.sp else 27.sp
    val lineSpacing = if (fullscreen) 20.dp else 14.dp
    val contentPad = if (fullscreen) {
        PaddingValues(start = 24.dp, end = 24.dp, top = 64.dp, bottom = 168.dp)
    } else {
        PaddingValues(start = 20.dp, end = 46.dp, top = 44.dp, bottom = 44.dp)
    }
    val fadeTop = if (fullscreen) 0.12f else 0.16f
    val fadeBottom = if (fullscreen) 0.68f else 0.82f

    Box(modifier) {
        when {
            pending || state.lyricsLoading -> {
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    InstrumentalDots(
                        animated = true,
                        dotSize = 9.dp,
                        spacing = 9.dp,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Text(
                        "Загружаем текст…",
                        color = Color.White.copy(alpha = 0.62f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            state.lyricsError != null -> {
                Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        state.lyricsError,
                        color = Color.White.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(onClick = onRetry) {
                        Text("Повторить", color = PlayerAccent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            parsed == null || parsed.lines.isEmpty() -> {
                Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InstrumentalDots(
                        animated = isPlaying && !isBuffering,
                        dotSize = 7.dp,
                        spacing = 7.dp,
                        color = Color.White.copy(alpha = 0.45f)
                    )
                    Text(
                        text = state.lyricsUnavailable ?: "Текст для этого трека не найден",
                        color = Color.White.copy(alpha = 0.62f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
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
                                    fadeTop to Color.Black,
                                    fadeBottom to Color.Black,
                                    1f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        },
                    contentPadding = contentPad,
                    verticalArrangement = Arrangement.spacedBy(if (parsed.isSynced) lineSpacing else 10.dp)
                ) {
                    itemsIndexed(
                        items = parsed.lines,
                        key = { index, line -> "lyric:${line.timeMs ?: -1L}:$index" }
                    ) { index, line ->
                        if (parsed.isSynced && line.timeMs != null) {
                            val isActive = index == activeIndex
                            val distance = if (activeIndex >= 0) abs(index - activeIndex) else index + 1
                            val targetColor = when {
                                isActive -> Color.White
                                distance == 1 -> Color.White.copy(alpha = if (fullscreen) 0.56f else 0.54f)
                                distance == 2 -> Color.White.copy(alpha = if (fullscreen) 0.34f else 0.32f)
                                distance == 3 -> Color.White.copy(alpha = if (fullscreen) 0.22f else 0.20f)
                                else -> Color.White.copy(alpha = if (fullscreen) 0.14f else 0.16f)
                            }
                            val textColor by animateColorAsState(
                                targetValue = targetColor,
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                label = "lyric-color"
                            )
                            val textScale by animateFloatAsState(
                                targetValue = if (isActive) 1.0f else 0.96f,
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                label = "lyric-scale"
                            )
                            val showIntroDots = index == 0 && (
                                activeIndex < 0 ||
                                    (line.timeMs >= 2_500L && livePositionMs < line.timeMs)
                                )
                            val nextTimeMs = parsed.lines.getOrNull(index + 1)?.timeMs
                            val showBreakDots = isActive && nextTimeMs != null &&
                                (nextTimeMs - line.timeMs) >= 6_500L &&
                                (livePositionMs - line.timeMs) >= 2_500L &&
                                livePositionMs < nextTimeMs

                            Column(Modifier.fillMaxWidth()) {
                                if (showIntroDots) {
                                    InstrumentalDots(
                                        animated = isPlaying && !isBuffering && activeIndex < 0,
                                        dotSize = if (fullscreen) 10.dp else 8.dp,
                                        spacing = if (fullscreen) 9.dp else 7.dp,
                                        color = Color.White,
                                        modifier = Modifier.padding(start = 2.dp, bottom = if (fullscreen) 16.dp else 12.dp)
                                    )
                                }
                                Text(
                                    text = line.text,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSeek(line.timeMs) }
                                        .padding(vertical = 2.dp)
                                        .graphicsLayer {
                                            scaleX = textScale
                                            scaleY = textScale
                                            transformOrigin = TransformOrigin(0f, 0.5f)
                                        },
                                    color = textColor,
                                    fontSize = activeFontSize,
                                    lineHeight = activeLineHeight,
                                    fontWeight = FontWeight.Bold
                                )
                                if (showBreakDots) {
                                    Spacer(Modifier.height(if (fullscreen) 14.dp else 10.dp))
                                    InstrumentalDots(
                                        animated = isPlaying && !isBuffering,
                                        dotSize = if (fullscreen) 9.dp else 7.dp,
                                        spacing = if (fullscreen) 8.dp else 6.dp,
                                        color = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.padding(start = 2.dp)
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = line.text,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = if (fullscreen) 21.sp else 18.sp,
                                lineHeight = if (fullscreen) 29.sp else 25.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !followPlayback && parsed.isSynced && activeIndex >= 0,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (fullscreen) 118.dp else 12.dp)
                ) {
                    Surface(
                        onClick = onReturnToActive,
                        shape = CircleShape,
                        color = Color(0xFF1A1718).copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, PlayerAccent.copy(alpha = 0.48f))
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                PlayerIcons.TargetLine,
                                contentDescription = null,
                                tint = PlayerAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                "К текущей строке",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
