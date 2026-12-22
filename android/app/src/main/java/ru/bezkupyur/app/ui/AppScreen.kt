package ru.bezkupyur.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.media3.common.Player
import android.net.Uri
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.bezkupyur.app.data.AlbumVolume
import ru.bezkupyur.app.data.AlbumRef
import ru.bezkupyur.app.data.sortArtistCatalog
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.SearchArtist
import ru.bezkupyur.app.data.SearchAlbum
import ru.bezkupyur.app.data.ArtistRef
import ru.bezkupyur.app.data.navigationArtists
import ru.bezkupyur.app.data.SearchSection
import ru.bezkupyur.app.data.AppSettings
import ru.bezkupyur.app.data.WaveSettings
import ru.bezkupyur.app.data.AudioQuality
import ru.bezkupyur.app.data.ThemeMode
import ru.bezkupyur.app.data.formatCacheLimitMb

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(state: MainUiState, vm: PlayerViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val pages = rememberSaveableStateHolder()
    val artwork = state.currentTrack ?: (if (state.account != null) state.waveTracks else state.catalogTracks).firstOrNull()
    val artworkColor = rememberArtworkColorState(artwork?.coverUrl)
    var fullPlayer by rememberSaveable { mutableStateOf(false) }
    val playerProgress = remember { Animatable(if (fullPlayer) 1f else 0f) }
    val scope = rememberCoroutineScope()
    var account by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var libraryHeaderCollapsed by remember { mutableStateOf(false) }
    var artistTracksOpen by rememberSaveable(state.selectedArtist?.ref?.source, state.selectedArtist?.ref?.id) { mutableStateOf(false) }
    val closePlayerForNavigation: () -> Unit = {
        fullPlayer = false
        scope.launch { playerProgress.snapTo(0f) }
        settingsOpen = false
    }
    val backFromArtist: () -> Unit = {
        if (artistTracksOpen) artistTracksOpen = false else vm.closeArtist()
    }
    var clearCacheConfirmation by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Track?>(null) }
    var storageManager by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { snackbar.showSnackbar(it); vm.clearMessage() }
    }
    LaunchedEffect(state.currentTrack == null) {
        if (state.currentTrack == null) {
            fullPlayer = false
            playerProgress.snapTo(0f)
        }
    }
    LaunchedEffect(fullPlayer) {
        val target = if (fullPlayer) 1f else 0f
        if (playerProgress.value != target) {
            playerProgress.animateTo(target, tween(if (fullPlayer) 280 else 240, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(state.linkNavigationId) {
        if (state.linkNavigationId > 0) {
            closePlayerForNavigation()
            account = false
            storageManager = false
            artistTracksOpen = false
        }
    }
    BackHandler(!settingsOpen && (state.activeTab == AppTab.UNCENSORED || state.activeTab == AppTab.OFFLINE || (state.activeTab == AppTab.MY && state.selectedPlaylist != null))) {
        if (state.activeTab == AppTab.MY && state.selectedPlaylist != null) vm.openPlaylist(null)
        else vm.selectTab(if (state.activeTab == AppTab.UNCENSORED) AppTab.WAVE else AppTab.MY)
    }
    BackHandler(settingsOpen) { settingsOpen = false }
    BackHandler(!settingsOpen && state.selectedArtist != null, onBack = backFromArtist)
    BackHandler(!settingsOpen && state.selectedAlbum != null) { vm.closeAlbum() }
    BackHandler(fullPlayer && state.currentTrack != null) { fullPlayer = false }
    if (account) AlertDialog(onDismissRequest = { account = false },
        title = { Text(state.account?.displayName ?: "Яндекс ID") },
        text = { Text("Выйти из аккаунта Яндекс Музыки?") },
        confirmButton = { TextButton(onClick = { account = false; vm.logout() }) { Text("Выйти") } },
        dismissButton = { TextButton(onClick = { account = false }) { Text("Остаться") } })
    if (storageManager) AlertDialog(onDismissRequest = { storageManager = false },
        title = { Text("Хранилище офлайн") },
        text = { Text("Загрузки занимают ${formatBytes(state.offlineBytes)}. ${trackCount(state.offlineTracks.size)}.") },
        confirmButton = { TextButton(onClick = { storageManager = false; vm.selectTab(AppTab.OFFLINE) }) { Text("Открыть загрузки") } },
        dismissButton = { TextButton(onClick = { storageManager = false }) { Text("Готово") } })
    if (clearCacheConfirmation) AlertDialog(
        onDismissRequest = { clearCacheConfirmation = false },
        title = { Text("Очистить офлайн-память?") },
        text = { Text("Будут удалены все скачанные треки (${formatMegabytes(state.offlineBytes)}).") },
        confirmButton = { TextButton(onClick = { clearCacheConfirmation = false; vm.clearOfflineCache() }) { Text("Очистить") } },
        dismissButton = { TextButton(onClick = { clearCacheConfirmation = false }) { Text("Отмена") } }
    )
    pendingDelete?.let { track ->
        AlertDialog(onDismissRequest = { pendingDelete = null }, title = { Text("Удалить загрузку?") },
            text = { Text(track.title) },
            confirmButton = { TextButton(onClick = { pendingDelete = null; vm.deleteOffline(track.id) }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Отмена") } })
    }
    if (state.showAuthDialog) YandexAuthDialog(vm::onTokenReceived) { vm.openAuthDialog(false) }

    val palette = LocalMusicPalette.current
    val backgroundColor = palette.background
    val headerTint = when {
        state.selectedArtist != null -> rememberArtworkColor(state.selectedArtist.coverUrl)
        state.selectedAlbum != null -> rememberArtworkColor(state.selectedAlbum.coverUrl)
        state.activeTab == AppTab.MY -> rememberArtworkColor(state.selectedPlaylist?.coverUrl)
        else -> artworkColor.value
    }
    val safeHeaderTint = artworkTintForSurface(headerTint, backgroundColor)
    val atmosphereHeight = with(LocalDensity.current) { 380.dp.toPx() }
    val context = LocalContext.current
    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.verticalGradient(listOf(palette.bgTop, palette.background, palette.bgBottom)))
            if (!settingsOpen) {
                drawRect(
                    Brush.verticalGradient(
                        listOf(safeHeaderTint.copy(alpha = 0.22f), Color.Transparent),
                        endY = atmosphereHeight
                    )
                )
            }
        }
    ) {
        val fullHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
        Scaffold(containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground, snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Surface(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = palette.floatingBar,
                    contentColor = Ink,
                    border = BorderStroke(0.75.dp, palette.glassBorder),
                    shadowElevation = 12.dp
                ) {
                    Snackbar(
                        data,
                        shape = RoundedCornerShape(18.dp),
                        containerColor = Color.Transparent,
                        contentColor = Ink,
                        actionColor = Accent,
                        dismissActionContentColor = Muted
                    )
                }
            }
        }, topBar = {
            val isDetailScreen = !settingsOpen && (state.selectedAlbum != null || state.selectedArtist != null || state.activeTab == AppTab.OFFLINE)
            val showTopBar = !(libraryHeaderCollapsed && state.activeTab == AppTab.MY && !settingsOpen && state.selectedAlbum == null && state.selectedArtist == null)
            Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                AnimatedVisibility(
                    visible = showTopBar,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(
                                start = if (settingsOpen || isDetailScreen) 8.dp else 18.dp,
                                end = 12.dp,
                                top = 6.dp,
                                bottom = 6.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (settingsOpen) {
                            IconButton(onClick = { settingsOpen = false }, modifier = Modifier.size(42.dp)) {
                                Icon(PlayerIcons.ArrowBack, "Назад", tint = Ink, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                        } else if (state.selectedAlbum != null) {
                            IconButton(onClick = vm::closeAlbum, modifier = Modifier.size(42.dp)) {
                                Icon(PlayerIcons.ArrowBack, "Назад", tint = Ink, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                        } else if (state.selectedArtist != null) {
                            IconButton(onClick = backFromArtist, modifier = Modifier.size(42.dp)) {
                                Icon(
                                    PlayerIcons.ArrowBack,
                                    if (artistTracksOpen) "Назад к артисту" else "Назад к результатам поиска",
                                    tint = Ink,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        } else if (state.activeTab == AppTab.OFFLINE) {
                            IconButton(onClick = { vm.selectTab(AppTab.MY) }, modifier = Modifier.size(42.dp)) {
                                Icon(PlayerIcons.ArrowBack, "Назад к медиатеке", tint = Ink, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                        }

                        Text(
                            text = when {
                                settingsOpen -> "Настройки"
                                state.selectedAlbum != null -> "Альбом"
                                state.selectedArtist != null -> if (artistTracksOpen) "Все треки" else "Артист"
                                else -> state.activeTab.title
                            },
                            style = if (isDetailScreen || settingsOpen) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).testTag("screen-title").semantics { heading() }
                        )

                        // Top-level tabs: optional refresh + minimal circular settings gear (borderless).
                        // Detail screens ("Альбом", "Артист", "Загрузки"): NO settings gear!
                        if (!settingsOpen && state.selectedAlbum == null && state.selectedArtist == null) {
                            if (state.activeTab == AppTab.UNCENSORED || (state.activeTab == AppTab.WAVE && state.account == null)) {
                                AppCircleIconButton(
                                    onClick = vm::refreshCatalog,
                                    enabled = !state.isRefreshingCatalog,
                                    contentDescription = "Обновить каталог",
                                    modifier = Modifier.padding(end = 6.dp)
                                ) {
                                    if (state.isRefreshingCatalog) {
                                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Accent)
                                    } else {
                                        Icon(PlayerIcons.RefreshOutline, null, tint = Ink.copy(alpha = 0.72f), modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                            if (state.activeTab == AppTab.OFFLINE) {
                                AppCircleIconButton(
                                    onClick = { storageManager = true },
                                    contentDescription = "Управление хранилищем"
                                ) {
                                    Icon(PlayerIcons.StorageOutline, null, tint = Ink.copy(alpha = 0.72f), modifier = Modifier.size(19.dp))
                                }
                            } else {
                                AppCircleIconButton(
                                    onClick = { settingsOpen = true },
                                    contentDescription = "Настройки"
                                ) {
                                    Icon(PlayerIcons.SettingsGear, null, tint = Ink.copy(alpha = 0.76f), modifier = Modifier.size(20.dp))
                                }
                            }
                        } else if (!settingsOpen && state.selectedAlbum != null) {
                            val album = state.selectedAlbum
                            AppCircleIconButton(
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "https://music.yandex.ru/album/${album.ref.id}")
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(send, "Поделиться альбомом")) }
                                },
                                contentDescription = "Поделиться альбомом"
                            ) {
                                Icon(PlayerIcons.ShareUp, null, tint = Ink.copy(alpha = 0.76f), modifier = Modifier.size(19.dp))
                            }
                        } else if (!settingsOpen && state.selectedArtist != null && !artistTracksOpen) {
                            val artist = state.selectedArtist
                            AppCircleIconButton(
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "https://music.yandex.ru/artist/${artist.ref.id}")
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(send, "Поделиться артистом")) }
                                },
                                contentDescription = "Поделиться артистом"
                            ) {
                                Icon(PlayerIcons.ShareUp, null, tint = Ink.copy(alpha = 0.76f), modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }, bottomBar = {
            Column {
                // Retain content until the disappearance transition has finished.
                var lastMiniState by remember { mutableStateOf(state) }
                SideEffect { if (state.currentTrack != null) lastMiniState = state }
                AnimatedVisibility(visible = state.currentTrack != null,
                    enter = fadeIn(tween(180)) + slideInVertically(tween(240)) { it },
                    exit = fadeOut(tween(120)) + slideOutVertically(tween(200)) { it }) {
                    MiniPlayer(
                        state = if (state.currentTrack != null) state else lastMiniState,
                        vm = vm,
                        artworkColor = artworkColor,
                        onOpen = { fullPlayer = true },
                        onVerticalDrag = { dy ->
                            val next = (playerProgress.value - dy / fullHeightPx).coerceIn(0f, 1f)
                            scope.launch { playerProgress.snapTo(next) }
                        },
                        onVerticalDragEnd = {
                            if (playerProgress.value > 0.12f) {
                                if (!fullPlayer) fullPlayer = true
                                else scope.launch { playerProgress.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
                            } else {
                                if (fullPlayer) fullPlayer = false
                                else scope.launch { playerProgress.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
                            }
                        }
                    )
                }
                PrimaryNavigation(state.activeTab, state.settings.showUncensoredTab) { tab -> settingsOpen = false; vm.selectTab(tab) }
            }
        }) { padding ->
            // Scaffold reserves the measured mini-player + navigation height; lists add breathing room inside it.
            val route = when {
                settingsOpen -> "settings"
                state.selectedAlbum != null -> "album:${state.selectedAlbum.ref.source}:${state.selectedAlbum.ref.id}"
                state.selectedArtist != null -> "artist:${state.selectedArtist.ref.source}:${state.selectedArtist.ref.id}:$artistTracksOpen"
                else -> state.activeTab.name
            }
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
                .screenEntrance(route)) {
                if (settingsOpen) {
                    SettingsScreen(state, vm, onClearCache = { clearCacheConfirmation = true }, onOpenAccount = {
                        if (state.account == null) vm.openAuthDialog(true) else account = true
                    }, onOpenCatalog = { settingsOpen = false; vm.selectTab(AppTab.UNCENSORED) })
                } else if (state.selectedAlbum != null) {
                    pages.SaveableStateProvider("album:${state.selectedAlbum.ref.source}:${state.selectedAlbum.ref.id}") {
                        AlbumScreen(state, vm)
                    }
                } else if (state.selectedArtist != null) {
                    val artistKey = "artist:${state.selectedArtist.ref.source}:${state.selectedArtist.ref.id}"
                    pages.SaveableStateProvider("$artistKey:${if (artistTracksOpen) "tracks" else "card"}") {
                        if (artistTracksOpen) ArtistTracksScreen(state, vm)
                        else ArtistScreen(state, vm, onOpenTracks = { artistTracksOpen = true })
                    }
                } else pages.SaveableStateProvider(state.activeTab.name) {
                    when (state.activeTab) {
                        AppTab.WAVE -> Home(state, vm, artworkColor, backgroundVisible = playerProgress.value < 1f)
                        AppTab.SEARCH -> Search(state, vm, catalog = false)
                        AppTab.UNCENSORED -> Search(state, vm, catalog = true)
                        AppTab.MY -> Collection(state, vm, onCollapseTopBar = { libraryHeaderCollapsed = it })
                        AppTab.OFFLINE -> OfflineScreen(state, vm) { pendingDelete = it }
                    }
                }
                if (state.linkLoading) LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).testTag("track-link-loading"))
            }
        }
        if ((fullPlayer || playerProgress.value > 0f) && state.currentTrack != null) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationY = (1f - playerProgress.value) * fullHeightPx }) {
                CompositionLocalProvider(LocalContentColor provides Ink) {
                    FullPlayer(
                        state = state,
                        vm = vm,
                        artworkColor = artworkColor,
                        onClose = { fullPlayer = false },
                        progressProvider = { playerProgress.value },
                        onVerticalDrag = { dy ->
                            val current = playerProgress.value
                            val next = (current - dy / fullHeightPx).coerceIn(0f, 1f)
                            val consumed = (current - next) * fullHeightPx
                            if (consumed != 0f) scope.launch { playerProgress.snapTo(next) }
                            consumed
                        },
                        onVerticalDragEnd = { velocityY ->
                            if (playerProgress.value < 0.82f || velocityY > 800f) {
                                if (fullPlayer) fullPlayer = false
                                else scope.launch { playerProgress.animateTo(0f, tween(240, easing = FastOutSlowInEasing)) }
                            } else {
                                if (!fullPlayer) fullPlayer = true
                                else scope.launch { playerProgress.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
                            }
                        },
                        onOpenArtist = { artist ->
                            closePlayerForNavigation()
                            artistTracksOpen = false
                            vm.openArtist(SearchArtist(artist))
                        },
                        onOpenAlbum = { album ->
                            closePlayerForNavigation()
                            vm.openAlbum(SearchAlbum(album))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppCircleIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = LocalMusicPalette.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = palette.glassStrong,
        modifier = modifier.size(40.dp).semantics { this.contentDescription = contentDescription }
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun AppPillChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable () -> Unit
) {
    val palette = LocalMusicPalette.current
    val bg by animateColorAsState(
        targetValue = when {
            selected -> palette.accent.copy(alpha = 0.20f)
            else -> palette.glass
        },
        animationSpec = tween(180),
        label = "chip-bg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> palette.muted.copy(alpha = 0.45f)
            selected -> palette.text
            else -> palette.text.copy(alpha = 0.72f)
        },
        animationSpec = tween(180),
        label = "chip-content"
    )
    Surface(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = bg,
        contentColor = contentColor,
        modifier = modifier.heightIn(min = 36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                label()
            }
        }
    }
}

@Composable
private fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMusicPalette.current
    val trackColor by animateColorAsState(
        if (checked) palette.accent else palette.glassStrong,
        tween(180),
        label = "switch-track"
    )
    val borderColor by animateColorAsState(
        if (checked) palette.accent.copy(alpha = 0.4f) else palette.glassBorder,
        tween(180),
        label = "switch-border"
    )
    val thumbBias by animateFloatAsState(
        if (checked) 1f else 0f,
        tween(180, easing = FastOutSlowInEasing),
        label = "switch-thumb"
    )
    Box(
        modifier = modifier
            .size(width = 46.dp, height = 26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(0.75.dp, borderColor, CircleShape)
            .clickable { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    translationX = thumbBias * 20.dp.toPx()
                }
                .size(20.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(if (checked) Color.White else palette.text.copy(alpha = 0.85f))
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CacheLimitSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    val palette = LocalMusicPalette.current
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        steps = steps,
        modifier = Modifier.fillMaxWidth().height(32.dp),
        thumb = {
            Box(
                Modifier
                    .size(14.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
        },
        track = { sliderState ->
            val rangeSpan = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
            val fraction = ((sliderState.value - valueRange.start) / rangeSpan).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxWidth().height(16.dp)) {
                val centerY = size.height / 2f
                val stroke = 3.dp.toPx()
                drawLine(
                    palette.text.copy(alpha = 0.14f),
                    Offset(0f, centerY),
                    Offset(size.width, centerY),
                    stroke,
                    StrokeCap.Round
                )
                if (fraction > 0f) {
                    drawLine(
                        palette.accent,
                        Offset(0f, centerY),
                        Offset(size.width * fraction, centerY),
                        stroke,
                        StrokeCap.Round
                    )
                }
                val tickCount = steps + 2
                if (tickCount >= 2) {
                    for (i in 0 until tickCount) {
                        val t = i.toFloat() / (tickCount - 1)
                        val x = size.width * t
                        drawCircle(
                            color = if (t <= fraction) Color.White.copy(alpha = 0.55f) else palette.text.copy(alpha = 0.25f),
                            radius = 2.dp.toPx(),
                            center = Offset(x, centerY)
                        )
                    }
                }
            }
        }
    )
}

/** Soft fade mask at the right edge of horizontal scrollable chip rows. */
private fun Modifier.horizontalEdgeFade(): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.horizontalGradient(
                0f to Color.Black,
                0.88f to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

@Composable
private fun SettingsScreen(state: MainUiState, vm: PlayerViewModel, onClearCache: () -> Unit, onOpenAccount: () -> Unit, onOpenCatalog: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalMusicPalette.current
    val cacheLimits = AppSettings.cacheLimitsMb
    val cacheIndex = cacheLimits.indexOf(state.settings.cacheLimitMb).coerceAtLeast(0)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "theme") {
            SettingsCard {
                Text("Оформление", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(ThemeMode.SYSTEM to "Системная", ThemeMode.LIGHT to "Светлая", ThemeMode.DARK to "Тёмная").forEach { (mode, label) ->
                        val selected = state.settings.themeMode == mode
                        val tileBg by animateColorAsState(
                            if (selected) palette.accent.copy(alpha = 0.14f) else palette.glass,
                            tween(180),
                            label = "theme-tile-bg"
                        )
                        val tileBorder by animateColorAsState(
                            if (selected) palette.accent.copy(alpha = 0.56f) else palette.glassBorder,
                            tween(180),
                            label = "theme-tile-border"
                        )
                        Surface(
                            onClick = { vm.updateSettings(state.settings.copy(themeMode = mode)) },
                            modifier = Modifier.weight(1f).heightIn(min = 68.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = tileBg,
                            border = BorderStroke(if (selected) 1.25.dp else 0.75.dp, tileBorder)
                        ) {
                            Column(
                                Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                            ) {
                                Box(
                                    Modifier.size(20.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) palette.accent.copy(alpha = 0.2f) else Color.Transparent)
                                        .border(1.25.dp, if (selected) palette.accent else palette.muted.copy(alpha = 0.5f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(PlayerIcons.Checkmark, null, tint = palette.accent, modifier = Modifier.size(12.dp))
                                    }
                                }
                                Text(
                                    label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) palette.text else palette.muted
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "offline") {
            SettingsCard {
                Text("Офлайн и кэш", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                SettingsSwitchRow("Офлайн-режим", state.settings.offlineMode) {
                    vm.updateSettings(state.settings.copy(offlineMode = it))
                }
                SettingsDivider()
                SettingsSwitchRow("Скачивать понравившиеся треки", state.settings.autoDownload) {
                    vm.updateSettings(state.settings.copy(autoDownload = it))
                }
                Text(
                    "Сохранять треки офлайн при лайке и синхронизации «Мне нравится». После снятия лайка скачанный трек остаётся в кэше до очистки.",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
                )
                SettingsDivider()
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Лимит кэша", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        formatCacheLimitMb(state.settings.cacheLimitMb),
                        color = palette.accent,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                CacheLimitSlider(
                    value = cacheIndex.toFloat(),
                    onValueChange = { value ->
                        vm.updateSettings(state.settings.copy(cacheLimitMb = cacheLimits[value.toInt().coerceIn(cacheLimits.indices)]))
                    },
                    valueRange = 0f..(cacheLimits.lastIndex.toFloat()),
                    steps = cacheLimits.size - 2
                )
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("500 МБ", color = Muted, style = MaterialTheme.typography.labelSmall)
                    Text("Без ограничений", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                Surface(
                    onClick = onClearCache,
                    shape = CircleShape,
                    color = palette.glassStrong,
                    border = BorderStroke(0.75.dp, palette.glassBorder),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(PlayerIcons.TrashOutline, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Очистить память (${formatMegabytes(state.offlineBytes)})",
                            color = palette.text,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
        item(key = "sound") {
            SettingsCard {
                Text("Звук", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                var qualityMenu by remember { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().clickable { qualityMenu = true }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Качество звука", style = MaterialTheme.typography.bodyMedium)
                        Text(qualityTitle(state.settings.audioQuality), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(PlayerIcons.ChevronDown, "Выбрать качество", tint = Muted, modifier = Modifier.size(20.dp))
                    DropdownMenu(expanded = qualityMenu, onDismissRequest = { qualityMenu = false }) {
                        AudioQuality.values().forEach { quality ->
                            DropdownMenuItem(text = { Text(qualityTitle(quality)) }, onClick = {
                                vm.updateSettings(state.settings.copy(audioQuality = quality)); qualityMenu = false
                            })
                        }
                    }
                }
                SettingsDivider()
                SettingsActionRow("Эквалайзер", "Открыть системный эквалайзер") {
                    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    }
                    try { context.startActivity(intent) }
                    catch (_: ActivityNotFoundException) { Toast.makeText(context, "Эквалайзер не найден", Toast.LENGTH_SHORT).show() }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Автозапуск Bluetooth",
                    checked = state.settings.autoPlayBluetooth,
                    subtitle = "Возобновлять последний трек при подключении наушников"
                ) {
                    vm.updateSettings(state.settings.copy(autoPlayBluetooth = it))
                }
                SettingsDivider()
                SettingsSwitchRow("Встряхивание для Волны", state.settings.shakeForWave) {
                    vm.updateSettings(state.settings.copy(shakeForWave = it))
                }
                SettingsDivider()
                SettingsSwitchRow("Показать список «Моя волна»", state.settings.showMyWaveList) {
                    vm.updateSettings(state.settings.copy(showMyWaveList = it))
                }
            }
        }
        item(key = "uncensored") {
            SettingsCard {
                Text("Без купюр", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                SettingsSwitchRow("Показывать вкладку «Без купюр»", state.settings.showUncensoredTab) {
                    vm.updateSettings(state.settings.copy(showUncensoredTab = it))
                }
                SettingsDivider()
                SettingsActionRow("Открыть каталог", "Все записи «Без купюр»", onOpenCatalog)
                SettingsDivider()
                SettingsSwitchRow("Автозамена треков", state.settings.autoReplaceUncensored) {
                    vm.updateSettings(state.settings.copy(autoReplaceUncensored = it))
                }
                SettingsDivider()
                SettingsActionRow("Обновить базы каталога", "${state.uncensoredSourceCount} источников") { vm.refreshCatalog() }
            }
        }
        item(key = "account") {
            SettingsCard {
                Text("Аккаунт Яндекс ID", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                SettingsActionRow(
                    state.account?.displayName ?: "Войти в Яндекс ID",
                    state.account?.login?.takeIf(String::isNotBlank) ?: "Синхронизация и персональная Волна"
                ) { onOpenAccount() }
                val appVersion = remember(context) {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull().orEmpty().ifBlank { "2.2.2" }
                }
                SettingsDivider()
                Text(
                    "Версия $appVersion",
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = LocalMusicPalette.current.divider, thickness = 0.75.dp)
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalMusicPalette.current
    Surface(
        color = palette.glass,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(0.75.dp, palette.glassBorder)
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), content = content)
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        AppSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Icon(PlayerIcons.ChevronRight, null, tint = Muted, modifier = Modifier.size(18.dp))
    }
}

private fun qualityTitle(quality: AudioQuality): String = when (quality) {
    AudioQuality.AUTO -> "Автоматически"
    AudioQuality.HIGH -> "Высокое · максимум"
    AudioQuality.OPTIMAL -> "Оптимальное · до 192 кбит/с"
    AudioQuality.ECONOMY -> "Экономное · до 128 кбит/с"
}

private fun formatMegabytes(bytes: Long): String =
    String.format(java.util.Locale.ROOT, "%.1f МБ", bytes.coerceAtLeast(0L) / (1024.0 * 1024.0))

@Composable
private fun Home(state: MainUiState, vm: PlayerViewModel, artworkColor: State<Color>, backgroundVisible: Boolean) {
    val palette = LocalMusicPalette.current
    val tracks = if (state.account != null) state.waveTracks else state.catalogTracks
    val loading = if (state.account != null) state.isLoadingWave else state.isRefreshingCatalog
    val listHidden = state.account != null && !state.settings.showMyWaveList
    val safeGlowTint = artworkTintForSurface(artworkColor.value, palette.background)
    val header: @Composable () -> Unit = {
        // Open-canvas layout: no enclosing card or border, full-bleed atmospheric wave & edge-to-edge filters.
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = if (listHidden) 20.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Centered title & subtle station subtitle (no distracting cover square).
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (state.account == null) "Музыка без пауз" else "В вашем ритме",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (state.account == null) "Войдите, чтобы открыть персональную волну"
                        else state.waveStation.title.ifBlank { "Персональная подборка Яндекс Музыки" },
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (state.account != null && state.waveStation.id != "user:onyourwave") {
                    TextButton(onClick = { vm.startWave() }) {
                        Text("Вернуться к Моей волне", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Wide edge-to-edge atmospheric wave over soft radial cover/terracotta glow.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (listHidden) 14.dp else 6.dp)
                    .drawBehind {
                        val glowColor = lerp(safeGlowTint, palette.accent, 0.35f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(glowColor.copy(alpha = 0.28f), Color.Transparent),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = size.width * 0.56f
                            ),
                            radius = size.width * 0.56f,
                            center = Offset(size.width / 2f, size.height / 2f)
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                ArtworkWaveVisualizer(
                    artworkColor = artworkColor,
                    active = state.isPlaying && backgroundVisible,
                    expanded = listHidden
                )
            }

            if (state.account != null) {
                // Primary quick presets row (borderless soft pills with subtle active dot).
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    WaveMoodChips(
                        settings = state.pendingWaveSettings ?: state.waveStation.settings,
                        enabled = !state.settings.offlineMode,
                        onSettingsChange = vm::updateWaveSettings
                    )
                }
                Spacer(Modifier.height(10.dp))
                // Secondary full-width parameter strip (edge-to-edge horizontal scroll with fade).
                WaveSettingsControls(state, vm)
            }

            Spacer(Modifier.height(if (listHidden) 22.dp else 16.dp))

            if (state.account == null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Text(
                        "Войдите в Яндекс ID для персональных рекомендаций, избранного и плейлистов. Каталог открытых версий доступен сразу.",
                        Modifier.fillMaxWidth(),
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { vm.openAuthDialog(true) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 54.dp)
                        ) {
                            Text("Войти в Яндекс ID", fontWeight = FontWeight.SemiBold)
                        }
                        if (state.settings.showUncensoredTab) {
                            Surface(
                                onClick = { vm.selectTab(AppTab.UNCENSORED) },
                                shape = CircleShape,
                                color = palette.glassStrong,
                                modifier = Modifier.heightIn(min = 54.dp)
                            ) {
                                Box(Modifier.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                                    Text("Каталог", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            } else {
                Button(
                    onClick = {
                        if (state.waveTracks.isEmpty()) vm.loadWave() else vm.playQueue(state.waveTracks, 0)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accent,
                        contentColor = palette.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 56.dp),
                    enabled = !state.isLoadingWave
                ) {
                    Icon(PlayerIcons.PlayFilled, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (state.waveTracks.isEmpty()) "Моя волна" else "Слушать волну",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                }
            }

            // Optional compact borderless quick-access shelf when wave list is hidden.
            if (listHidden && (state.likedTracks.isNotEmpty() || state.historyTracks.isNotEmpty())) {
                Column(Modifier.fillMaxWidth().padding(top = 28.dp)) {
                    Text(
                        "Быстрый доступ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    Row(
                        Modifier.fillMaxWidth()
                            .horizontalEdgeFade()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (state.likedTracks.isNotEmpty()) {
                            Column(
                                modifier = Modifier.width(104.dp).clickable { vm.selectTab(AppTab.MY) },
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LikedCoverArt(Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)))
                                Text("Мне нравится", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                                Text(trackCount(state.likedTracks.size), color = Muted, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        state.historyTracks.take(5).forEachIndexed { index, item ->
                            Column(
                                modifier = Modifier.width(104.dp).clickable { vm.playQueue(state.historyTracks, index) },
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CoverArt(item.coverUrl, Modifier.size(104.dp), radius = 14, title = item.title, artists = item.artists, id = item.id)
                                Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                                Text(item.artists, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            if (state.settings.showUncensoredTab) {
                Surface(
                    onClick = { vm.selectTab(AppTab.UNCENSORED) },
                    shape = RoundedCornerShape(20.dp),
                    color = palette.glass,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(palette.glassStrong),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(PlayerIcons.ShieldNav, null, tint = palette.text, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text("Без купюр", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${trackCount(state.uncensoredCount)} · ${databaseCount(state.uncensoredSourceCount)}",
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Icon(PlayerIcons.ChevronRight, "Открыть каталог", tint = Muted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (!listHidden) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (state.account == null) "Из каталога" else "Сейчас в волне",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.account != null) {
                        AppCircleIconButton(
                            onClick = vm::refreshWave,
                            enabled = !state.isLoadingWave,
                            contentDescription = "Обновить волну"
                        ) {
                            if (state.isLoadingWave) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                            } else {
                                Icon(PlayerIcons.RefreshOutline, null, tint = Muted, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
            if (state.account != null && state.waveError != null) {
                Text(
                    state.waveError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
                )
                TextButton(onClick = vm::refreshWave, enabled = !state.isLoadingWave) {
                    Text("Повторить", color = palette.accent)
                }
            }
        }
    }
    if (listHidden) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewportHeight = maxHeight
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = viewportHeight).padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    header()
                }
            }
        }
    } else {
        TrackList(
            tracks, state, vm, loading = loading,
            empty = if (state.account != null) "Волна пока пуста. Попробуйте обновить её"
            else "Каталог обновляется. Попробуйте позже",
            header = header
        )
    }
}

@Composable
private fun Search(state: MainUiState, vm: PlayerViewModel, catalog: Boolean) {
    val clipboard = LocalClipboardManager.current
    var recent by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var selectedSource by rememberSaveable { mutableStateOf("") }
    var downloadedOnly by rememberSaveable { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableIntStateOf(0) }
    var selectedSearchSection by rememberSaveable { mutableIntStateOf(0) }
    val query = if (catalog) state.catalogQuery else state.searchQuery
    val downloaded = remember(state.offlineTracks) { state.offlineTracks.mapTo(HashSet()) { it.id } }
    val sources = remember(state.catalogTracks) {
        state.catalogTracks.flatMap { it.uncensoredUrls }.mapNotNull(::catalogSourceLabel).distinct().sorted()
    }
    val catalogRows = remember(state.uncensoredList, selectedSource, downloadedOnly, sortMode, downloaded) {
        state.uncensoredList.asSequence()
            .filter { selectedSource.isBlank() || it.uncensoredUrls.any { url -> catalogSourceLabel(url) == selectedSource } }
            .filter { !downloadedOnly || it.id in downloaded }
            .let { rows -> when (sortMode) {
                1 -> rows.sortedWith(compareBy<Track> { it.title.lowercase(java.util.Locale.ROOT) }.thenBy { it.artists.lowercase(java.util.Locale.ROOT) })
                2 -> rows.sortedWith(compareBy<Track> { it.artists.lowercase(java.util.Locale.ROOT) }.thenBy { it.title.lowercase(java.util.Locale.ROOT) })
                else -> rows.sortedWith(compareByDescending<Track> { it.catalogAddedAtMs }.thenBy { it.title.lowercase(java.util.Locale.ROOT) })
            } }
            .toList()
    }
    val searchSections = listOf("Все", "Треки", "Артисты", "Альбомы")
    LaunchedEffect(query, catalog) {
        if (!catalog && query.isNotBlank()) {
            delay(700)
            if (query !in recent) recent = (listOf(query) + recent).take(8)
        }
    }

    val palette = LocalMusicPalette.current
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = if (catalog) vm::filterCatalog else { value -> vm.search(value) },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        if (catalog) "Искать по названию или артисту" else "Трек, исполнитель или ссылка",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted
                    )
                },
                leadingIcon = { Icon(PlayerIcons.SearchNav, null, tint = Muted, modifier = Modifier.size(19.dp)) },
                singleLine = true,
                shape = CircleShape,
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { if (catalog) vm.filterCatalog("") else vm.search("") }) {
                            Icon(PlayerIcons.CloseX, "Очистить поиск", tint = Muted, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = palette.glass,
                    focusedContainerColor = palette.glassStrong,
                    unfocusedBorderColor = palette.glassBorder,
                    focusedBorderColor = palette.accent.copy(alpha = 0.55f),
                    cursorColor = palette.accent
                )
            )
            if (!catalog) {
                AppCircleIconButton(
                    onClick = {
                        val text = clipboard.getText()?.text?.trim().orEmpty()
                        if (text.isNotBlank()) {
                            if (text !in recent) recent = (listOf(text) + recent).take(8)
                            vm.search(text)
                        }
                    },
                    enabled = clipboard.getText()?.text?.isNotBlank() == true,
                    contentDescription = "Вставить ссылку из буфера"
                ) {
                    Icon(PlayerIcons.PasteOutline, null, tint = Muted, modifier = Modifier.size(19.dp))
                }
            }
        }

        if (!catalog && query.isNotBlank()) {
            Row(
                Modifier.fillMaxWidth()
                    .horizontalEdgeFade()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 32.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                searchSections.forEachIndexed { index, label ->
                    val count = when (index) {
                        1 -> state.searchTotals[SearchSection.TRACKS] ?: state.searchResults.size
                        2 -> state.searchTotals[SearchSection.ARTISTS] ?: state.searchArtists.size
                        3 -> state.searchTotals[SearchSection.ALBUMS] ?: state.searchAlbums.size
                        else -> null
                    }
                    AppPillChip(
                        selected = selectedSearchSection == index,
                        onClick = { selectedSearchSection = index },
                        modifier = Modifier.testTag("search-tab-$index"),
                        label = {
                            Text(
                                if (count == null || index == 0) label else "$label · $count",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }

        if (catalog) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${trackCount(catalogRows.size)} · ${databaseCount(state.uncensoredSourceCount)}",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(
                    onClick = { if (catalogRows.isNotEmpty()) vm.playQueue(catalogRows.shuffled(), 0) },
                    enabled = catalogRows.isNotEmpty()
                ) {
                    Icon(PlayerIcons.ShuffleOutline, null, Modifier.size(18.dp), tint = palette.accent)
                    Spacer(Modifier.width(6.dp))
                    Text("Перемешать", color = palette.text)
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .horizontalEdgeFade()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 32.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppPillChip(
                    selected = selectedSource.isBlank(),
                    onClick = { selectedSource = "" },
                    label = { Text("Все базы", style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                )
                sources.forEach { source ->
                    AppPillChip(
                        selected = selectedSource == source,
                        onClick = { selectedSource = source },
                        label = { Text(source, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                    )
                }
                AppPillChip(
                    selected = downloadedOnly,
                    onClick = { downloadedOnly = !downloadedOnly },
                    label = { Text("Скачанные", style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                )
            }
            Row(
                Modifier.fillMaxWidth()
                    .horizontalEdgeFade()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 32.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppPillChip(selected = sortMode == 0, onClick = { sortMode = 0 }, label = { SortChipLabel("По дате добавления") })
                AppPillChip(selected = sortMode == 1, onClick = { sortMode = 1 }, label = { SortChipLabel("А–Я") })
                AppPillChip(selected = sortMode == 2, onClick = { sortMode = 2 }, label = { SortChipLabel("По исполнителю") })
            }
            TrackList(catalogRows, state, vm, loading = state.isRefreshingCatalog && state.uncensoredList.isEmpty(),
                empty = if (state.isRefreshingCatalog) "Каталог обновляется" else "По этим фильтрам треков нет")
        } else if (query.isBlank()) {
            LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
                if (recent.isNotEmpty()) {
                    item(key = "recent-title") {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Недавние запросы", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { recent = emptyList() }) { Text("Очистить", color = palette.accent) }
                        }
                    }
                    item(key = "recent-chips") {
                        Row(
                            Modifier.fillMaxWidth()
                                .horizontalEdgeFade()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 32.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recent.forEach { value ->
                                AppPillChip(
                                    selected = false,
                                    onClick = { vm.search(value) },
                                    label = { Text(value, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                                )
                            }
                        }
                    }
                }
                if (state.settings.showUncensoredTab) {
                    item(key = "catalog-title") {
                        Surface(
                            onClick = { vm.selectTab(AppTab.UNCENSORED) },
                            shape = RoundedCornerShape(20.dp),
                            color = palette.glass,
                            border = BorderStroke(0.75.dp, palette.glassBorder),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Каталог «Без купюр»", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Доступно без входа в аккаунт", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                                Icon(PlayerIcons.ChevronRight, null, tint = Muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                itemsIndexed(state.catalogTracks.take(16), key = { _, track -> track.id }) { index, track ->
                    TrackRow(track, state, vm, onPlay = { vm.playQueue(state.catalogTracks.take(16), index) })
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
                val showAll = selectedSearchSection == 0
                val showTracks = showAll || selectedSearchSection == 1
                val showArtists = showAll || selectedSearchSection == 2
                val showAlbums = showAll || selectedSearchSection == 3

                if (showAll && state.isLoadingList && state.searchLoadingSections.isEmpty() && state.searchResults.isEmpty() &&
                    state.searchArtists.isEmpty() && state.searchAlbums.isEmpty()) {
                    item(key = "search-loading") { LoadingTracks() }
                }

                if (showTracks) {
                    val tracks = if (showAll) state.searchResults.take(5) else state.searchResults
                    val showSection = tracks.isNotEmpty() || SearchSection.TRACKS in state.searchLoadingSections ||
                        SearchSection.TRACKS in state.searchErrors
                    if (showSection) item(key = "tracks-title") { SectionTitle("Треки") }
                    if (tracks.isNotEmpty()) {
                        itemsIndexed(tracks, key = { _, track -> "search-track:${track.originalYandexTrackId ?: track.id}" }) { index, track ->
                            TrackRow(track, state, vm, onPlay = { vm.playQueue(tracks, index) })
                        }
                    } else if (SearchSection.TRACKS in state.searchLoadingSections) {
                        item(key = "tracks-loading") { LoadingTracks() }
                    }
                    state.searchErrors[SearchSection.TRACKS]?.let { error ->
                        item(key = "tracks-error") { SearchErrorRow(error) { vm.search(state.searchQuery) } }
                    }
                    if (showAll && (state.searchResults.isNotEmpty() || SearchSection.TRACKS in state.searchHasMore)) {
                        item(key = "tracks-more") {
                            TextButton(onClick = { selectedSearchSection = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Показать все треки") }
                        }
                    } else if (!showAll && SearchSection.TRACKS in state.searchHasMore) {
                        item(key = "tracks-next") { SearchMoreButton(SearchSection.TRACKS in state.searchLoadingSections) { vm.loadMoreSearch(SearchSection.TRACKS) } }
                    }
                }

                if (showArtists) {
                    val artists = if (showAll) state.searchArtists.take(5) else state.searchArtists
                    val showSection = artists.isNotEmpty() || SearchSection.ARTISTS in state.searchLoadingSections ||
                        SearchSection.ARTISTS in state.searchErrors
                    if (showSection) item(key = "artists-title") { SectionTitle("Артисты") }
                    if (artists.isNotEmpty()) {
                        items(artists, key = { "search-artist:${it.ref.source}:${it.ref.id}" }) { artist -> SearchArtistRow(artist) { vm.openArtist(artist) } }
                    } else if (SearchSection.ARTISTS in state.searchLoadingSections) {
                        item(key = "artists-loading") { LoadingTracks() }
                    }
                    state.searchErrors[SearchSection.ARTISTS]?.let { error ->
                        item(key = "artists-error") { SearchErrorRow(error) { vm.search(state.searchQuery) } }
                    }
                    if (showAll && (state.searchArtists.isNotEmpty() || SearchSection.ARTISTS in state.searchHasMore)) {
                        item(key = "artists-more") {
                            TextButton(onClick = { selectedSearchSection = 2 }, modifier = Modifier.fillMaxWidth()) { Text("Показать всех артистов") }
                        }
                    } else if (!showAll && SearchSection.ARTISTS in state.searchHasMore) {
                        item(key = "artists-next") { SearchMoreButton(SearchSection.ARTISTS in state.searchLoadingSections) { vm.loadMoreSearch(SearchSection.ARTISTS) } }
                    }
                }

                if (showAlbums) {
                    val albums = if (showAll) state.searchAlbums.take(5) else state.searchAlbums
                    val showSection = albums.isNotEmpty() || SearchSection.ALBUMS in state.searchLoadingSections ||
                        SearchSection.ALBUMS in state.searchErrors
                    if (showSection) item(key = "albums-title") { SectionTitle("Альбомы") }
                    if (albums.isNotEmpty()) {
                        items(albums, key = { "search-album:${it.ref.source}:${it.ref.id}" }) { album -> SearchAlbumRow(album) { vm.openAlbum(album) } }
                    } else if (SearchSection.ALBUMS in state.searchLoadingSections) {
                        item(key = "albums-loading") { LoadingTracks() }
                    }
                    state.searchErrors[SearchSection.ALBUMS]?.let { error ->
                        item(key = "albums-error") { SearchErrorRow(error) { vm.search(state.searchQuery) } }
                    }
                    if (showAll && (state.searchAlbums.isNotEmpty() || SearchSection.ALBUMS in state.searchHasMore)) {
                        item(key = "albums-more") {
                            TextButton(onClick = { selectedSearchSection = 3 }, modifier = Modifier.fillMaxWidth()) { Text("Показать все альбомы") }
                        }
                    } else if (!showAll && SearchSection.ALBUMS in state.searchHasMore) {
                        item(key = "albums-next") { SearchMoreButton(SearchSection.ALBUMS in state.searchLoadingSections) { vm.loadMoreSearch(SearchSection.ALBUMS) } }
                    }
                }

                val hasVisibleResults = when (selectedSearchSection) {
                    1 -> state.searchResults.isNotEmpty()
                    2 -> state.searchArtists.isNotEmpty()
                    3 -> state.searchAlbums.isNotEmpty()
                    else -> state.searchResults.isNotEmpty() || state.searchArtists.isNotEmpty() || state.searchAlbums.isNotEmpty()
                }
                val visibleSections = when (selectedSearchSection) {
                    1 -> setOf(SearchSection.TRACKS)
                    2 -> setOf(SearchSection.ARTISTS)
                    3 -> setOf(SearchSection.ALBUMS)
                    else -> SearchSection.values().toSet()
                }
                val visibleLoading = state.searchLoadingSections.any { it in visibleSections } ||
                    (state.isLoadingList && state.searchLoadingSections.isEmpty())
                val visibleError = state.searchErrors.keys.any { it in visibleSections }
                if (!hasVisibleResults && !visibleLoading && !visibleError) item(key = "no-result") {
                    val message = when {
                        selectedSearchSection == 2 && state.settings.offlineMode -> "Поиск артистов недоступен в офлайн-режиме"
                        selectedSearchSection == 3 && state.settings.offlineMode -> "Поиск альбомов недоступен в офлайн-режиме"
                        selectedSearchSection == 2 && state.account == null -> "Подключите аккаунт, чтобы искать артистов в каталоге"
                        selectedSearchSection == 3 && state.account == null -> "Подключите аккаунт, чтобы искать альбомы в каталоге"
                        else -> "Проверьте название трека, артиста или альбома"
                    }
                    EmptyState("Ничего не найдено", message)
                }
            }
        }
    }
}

@Composable
private fun SearchArtistRow(artist: SearchArtist, onClick: () -> Unit) {
    val palette = LocalMusicPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (artist.coverUrl != null) {
            AsyncImage(model = artist.coverUrl, contentDescription = "Фото: ${artist.ref.name}",
                modifier = Modifier.size(48.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        } else {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(palette.glassStrong)
                    .border(0.75.dp, palette.glassBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(PlayerIcons.UserCircle, null, tint = Muted, modifier = Modifier.size(24.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(artist.ref.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text("Артист", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Icon(PlayerIcons.ChevronRight, null, tint = Muted.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ArtistTracksScreen(state: MainUiState, vm: PlayerViewModel) {
    val artist = state.selectedArtist ?: return
    val palette = LocalMusicPalette.current
    var trackQuery by rememberSaveable(artist.ref.id) { mutableStateOf("") }
    var trackSort by rememberSaveable(artist.ref.id) { mutableIntStateOf(0) }
    var sortExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val trackSortLabels = listOf("Порядок каталога", "По названию", "По длительности", "По прослушиваниям")
    val filteredTracks = remember(state.artistAllTracks, trackQuery, trackSort, state.artistListenCounts) {
        sortArtistCatalog(state.artistAllTracks, trackQuery, trackSort, state.artistListenCounts)
    }
    LazyColumn(modifier = Modifier.fillMaxSize().testTag("artist-tracks-screen"), state = listState,
        contentPadding = PaddingValues(bottom = 32.dp)) {
        item(key = "artist-tracks-controls") {
            Column(Modifier.testTag("artist-full-tracks")) {
                SectionTitle("Все треки")
                Text(artist.ref.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                OutlinedTextField(
                    value = trackQuery,
                    onValueChange = {
                        trackQuery = it
                        scope.launch { listState.scrollToItem(0) }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    placeholder = { Text("Найти трек", color = Muted, style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(PlayerIcons.SearchNav, null, tint = Muted, modifier = Modifier.size(19.dp)) },
                    trailingIcon = {
                        if (trackQuery.isNotEmpty()) IconButton(onClick = {
                            trackQuery = ""
                            scope.launch { listState.scrollToItem(0) }
                        }) { Icon(PlayerIcons.CloseX, "Очистить поиск треков", tint = Muted, modifier = Modifier.size(18.dp)) }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = palette.glass,
                        focusedContainerColor = palette.glassStrong,
                        unfocusedBorderColor = palette.glassBorder,
                        focusedBorderColor = palette.accent.copy(alpha = 0.55f),
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("artist-track-search")
                )
                if (state.artistTracksHasMore) Text("Поиск и сортировка по загруженным трекам",
                    style = MaterialTheme.typography.bodySmall, color = Muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Surface(
                        onClick = { sortExpanded = true },
                        shape = CircleShape,
                        color = palette.glass,
                        border = BorderStroke(0.75.dp, palette.glassBorder),
                        modifier = Modifier.testTag("artist-track-sort")
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(PlayerIcons.QueueList, null, tint = palette.accent, modifier = Modifier.size(17.dp))
                            Text(trackSortLabels[trackSort], style = MaterialTheme.typography.labelMedium, color = palette.text)
                            Icon(PlayerIcons.ChevronDown, null, tint = Muted, modifier = Modifier.size(16.dp))
                        }
                    }
                    DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                        trackSortLabels.forEachIndexed { index, label ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                trackSort = index
                                sortExpanded = false
                                scope.launch { listState.scrollToItem(0) }
                            })
                        }
                    }
                }
            }
        }
        if (state.artistTracksLoading && state.artistAllTracks.isEmpty()) item(key = "artist-full-loading") { LoadingTracks() }
        itemsIndexed(filteredTracks, key = { _, track -> "artist-full:${track.originalYandexTrackId ?: track.id}" }) { index, track ->
            TrackRow(track, state, vm, onPlay = { vm.playQueue(filteredTracks, index, source = artist.ref.name) })
        }
        if (!state.artistTracksLoading && filteredTracks.isEmpty() && state.artistTracksError == null) {
            item(key = "artist-full-empty") {
                EmptyState("Треков не найдено", if (state.artistTracksHasMore)
                    "В загруженных треках нет совпадений. Загрузите ещё или измените запрос"
                    else "Измените запрос или проверьте список треков артиста")
            }
        }
        if (state.artistTracksLoading && state.artistAllTracks.isNotEmpty()) item(key = "artist-full-loading-more") { LoadingTracks() }
        state.artistTracksError?.let { error ->
            item(key = "artist-full-error") { SearchErrorRow(error, vm::loadArtistTracks) }
        }
        if (state.artistTracksHasMore && !state.artistTracksLoading && state.artistTracksError == null) {
            item(key = "artist-full-more") { SearchMoreButton(false, vm::loadArtistTracks) }
        }
    }
}

@Composable
private fun ArtistScreen(state: MainUiState, vm: PlayerViewModel, onOpenTracks: () -> Unit) {
    val artist = state.selectedArtist ?: return
    var releaseFilter by rememberSaveable(artist.ref.id) { mutableIntStateOf(0) }
    var descriptionExpanded by rememberSaveable(artist.ref.id) { mutableStateOf(false) }
    val familiarTracks = remember(state.artistAllTracks, state.artistListenCounts) {
        state.artistAllTracks.filter { (state.artistListenCounts[it.originalYandexTrackId ?: it.id] ?: 0L) > 0L }
    }
    // direct-albums?sort-by=year supplies the release order, including ties and partial dates.
    val newestFirstReleases = state.artistAlbums
    val releases = remember(newestFirstReleases, releaseFilter) {
        newestFirstReleases.filter { album ->
            val type = album.type.orEmpty().lowercase(java.util.Locale.ROOT)
            when (releaseFilter) {
                1 -> !album.isCompilation && !type.contains("single") && !type.contains("сингл") && !type.contains("compilation")
                2 -> type.contains("single") || type.contains("сингл")
                3 -> album.isCompilation || type.contains("compilation") || type.contains("сборник")
                else -> true
            }
        }
    }
    val palette = LocalMusicPalette.current
    val artistTint = rememberArtworkColor(artist.coverUrl)
    val safeArtistTint = artworkTintForSurface(artistTint, palette.background)
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("artist-screen"),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item(key = "artist-header") {
            Box(
                Modifier.fillMaxWidth().drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(safeArtistTint.copy(alpha = 0.28f), Color.Transparent),
                            center = Offset(size.width / 2f, 96.dp.toPx()),
                            radius = 190.dp.toPx()
                        ),
                        radius = 190.dp.toPx(),
                        center = Offset(size.width / 2f, 96.dp.toPx())
                    )
                }
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    var failed by remember(artist.coverUrl) { mutableStateOf(false) }
                    Box(
                        Modifier.size(152.dp)
                            .shadow(20.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.45f))
                            .clip(CircleShape)
                            .background(palette.surface)
                            .border(1.dp, palette.glassBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(PlayerIcons.UserCircle, null, Modifier.size(64.dp), tint = Muted)
                        if (!failed && artist.coverUrl != null) {
                            AsyncImage(
                                model = artist.coverUrl,
                                contentDescription = "Фото: ${artist.ref.name}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                onError = { failed = true }
                            )
                        }
                    }
                    Text(
                        artist.ref.name,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 18.dp).semantics { heading() }
                    )
                    val metaParts = buildList {
                        add("Артист")
                        if (artist.genres.isNotEmpty()) addAll(artist.genres.take(2))
                    }.joinToString(" · ")
                    Text(
                        metaParts,
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    artist.likesCount?.let {
                        Text(
                            "$it отметок нравится",
                            color = Muted.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    ArtistWaveform(Modifier.padding(top = 14.dp).testTag("artist-waveform"))
                    Row(
                        Modifier.fillMaxWidth().padding(top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { vm.playArtistTracks() },
                            enabled = state.artistTracks.isNotEmpty(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = palette.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("artist-listen")
                        ) {
                            Icon(PlayerIcons.PlayFilled, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Слушать", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        }
                        Surface(
                            onClick = { vm.startArtistWave(artist.ref) },
                            shape = CircleShape,
                            color = palette.glassStrong,
                            border = BorderStroke(0.75.dp, palette.glassBorder),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("artist-wave")
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(PlayerIcons.WavePulse, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Волна", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        AppCircleIconButton(
                            onClick = vm::toggleArtistLike,
                            contentDescription = if (artist.isLiked) "Убрать из любимых артистов" else "Добавить в любимые артисты",
                            modifier = Modifier.size(48.dp).testTag("artist-like")
                        ) {
                            Icon(
                                if (artist.isLiked) PlayerIcons.HeartFilled else PlayerIcons.HeartOutline,
                                contentDescription = null,
                                tint = if (artist.isLiked) palette.accent else palette.text.copy(alpha = 0.78f),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    artist.description?.takeIf(String::isNotBlank)?.let { description ->
                        Text(
                            description,
                            maxLines = if (descriptionExpanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            color = palette.text.copy(alpha = 0.84f),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                                .animateContentSize(tween(240)).testTag("artist-description")
                        )
                        TextButton(
                            onClick = { descriptionExpanded = !descriptionExpanded },
                            modifier = Modifier.align(Alignment.Start)
                        ) {
                            Text(if (descriptionExpanded) "Свернуть" else "Читать полностью", color = palette.accent)
                        }
                    }
                }
            }
        }
        newestFirstReleases.firstOrNull()?.let { newest ->
            item(key = "artist-new-release") {
                Column(Modifier.padding(top = 12.dp).testTag("artist-new-release")) {
                    SectionTitle("Новый релиз")
                    SearchAlbumRow(newest) { vm.openAlbum(newest) }
                }
            }
        }
        item(key = "popular-title") {
            Column(Modifier.padding(top = 12.dp).testTag("artist-popular")) {
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(onClick = onOpenTracks)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("artist-open-tracks"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Популярные",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    Icon(PlayerIcons.ChevronRight, contentDescription = "Все треки артиста", tint = Muted, modifier = Modifier.size(20.dp))
                }
                if (state.artistTracks.isNotEmpty()) {
                    Text(
                        if (state.artistSourceRanked) "По популярности в каталоге" else "По прослушиваниям в приложении",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                    )
                }
            }
        }
        if (state.artistLoading) item(key = "artist-loading") { LoadingTracks() }
        state.artistError?.let { error ->
            item(key = "artist-error") { SearchErrorRow(error) { vm.openArtist(artist) } }
        }
        itemsIndexed(state.artistTracks.take(5), key = { _, track -> "artist-popular:${track.id}" }) { index, track ->
            TrackRow(track, state, vm, onPlay = { vm.playArtistTracks(index) })
        }
        if (!state.artistLoading && state.artistError == null && state.artistTracks.isEmpty()) {
            item(key = "artist-no-tracks") { EmptyState("Треков пока нет", "В каталоге нет доступных треков артиста") }
        }
        if (familiarTracks.isNotEmpty()) {
            item(key = "artist-familiar-title") {
                Box(Modifier.padding(top = 12.dp)) { SectionTitle("Знакомое вам") }
            }
            itemsIndexed(familiarTracks, key = { _, track -> "artist-familiar:${track.id}" }) { _, track ->
                TrackRow(track, state, vm, onPlay = { vm.playQueue(familiarTracks, familiarTracks.indexOf(track)) })
            }
        }

        item(key = "artist-releases-heading") {
            Column(Modifier.padding(top = 14.dp).testTag("artist-releases")) {
                SectionTitle("Релизы")
                Row(
                    Modifier.fillMaxWidth()
                        .horizontalEdgeFade()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 32.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Все", "Альбомы", "Синглы", "Сборники").forEachIndexed { index, title ->
                        AppPillChip(
                            selected = releaseFilter == index,
                            onClick = { releaseFilter = index },
                            label = { Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                            modifier = Modifier.testTag("artist-release-filter:$index")
                        )
                    }
                }
            }
        }
        items(releases, key = { "artist-release:${it.ref.id}" }) { album ->
            Box(Modifier.animateItem()) { SearchAlbumRow(album) { vm.openAlbum(album) } }
        }
        if (state.artistAlbums.isNotEmpty() && releases.isEmpty()) {
            item(key = "artist-releases-filter-empty") { EmptyState("Нет релизов этой категории", "Выберите другой фильтр") }
        }
        if (state.artistAlbumsLoading) item(key = "artist-albums-loading") { LoadingTracks() }
        state.artistAlbumsError?.let { error ->
            item(key = "artist-albums-error") { SearchErrorRow(error, vm::loadArtistAlbums) }
        }
        if (!state.artistAlbumsLoading && state.artistAlbumsError == null && state.artistAlbumsHasMore) {
            item(key = "artist-albums-more") { SearchMoreButton(false, vm::loadArtistAlbums) }
        }
        if (!state.artistLoading && !state.artistAlbumsLoading && state.artistAlbumsError == null &&
            state.artistError == null && state.artistAlbums.isEmpty()) {
            item(key = "artist-no-albums") { EmptyState("Альбомов пока нет", "Релизы появятся здесь, когда будут доступны в каталоге") }
        }
        if (state.artistSimilar.isNotEmpty()) {
            item(key = "artist-similar") {
                Column(Modifier.padding(top = 12.dp).testTag("artist-similar-artists")) {
                    SectionTitle("Похожие исполнители")
                    androidx.compose.foundation.lazy.LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(state.artistSimilar, key = { "similar:${it.ref.id}" }) { similar ->
                            Column(
                                Modifier.width(104.dp).clickable { vm.openArtist(similar) }.padding(bottom = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    Modifier.size(86.dp).clip(CircleShape).background(palette.glassStrong)
                                        .border(0.75.dp, palette.glassBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(PlayerIcons.UserCircle, null, tint = Muted, modifier = Modifier.size(36.dp))
                                    similar.coverUrl?.let {
                                        AsyncImage(
                                            it,
                                            "Фото: ${similar.ref.name}",
                                            Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                                Text(
                                    similar.ref.name,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistWaveform(modifier: Modifier = Modifier) {
    val palette = LocalMusicPalette.current
    val heights = listOf(8, 14, 21, 11, 24, 16, 9, 22, 13, 26, 15, 20, 9, 22, 13, 17, 7)
    Row(
        modifier.fillMaxWidth().height(28.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEachIndexed { index, height ->
            Box(
                Modifier.padding(horizontal = 2.dp)
                    .width(2.dp)
                    .height(height.dp)
                    .clip(CircleShape)
                    .background(if (index % 3 == 0) palette.accent.copy(alpha = 0.85f) else palette.text.copy(alpha = 0.24f))
            )
        }
    }
}

@Composable
private fun SearchAlbumRow(album: SearchAlbum, onClick: () -> Unit) {
    val palette = LocalMusicPalette.current
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("album-card:${album.ref.id}")
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (album.coverUrl != null) {
            AsyncImage(
                model = album.coverUrl,
                contentDescription = "Обложка: ${album.ref.title}",
                modifier = Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier.size(50.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.glassStrong)
                    .border(0.75.dp, palette.glassBorder, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(PlayerIcons.AlbumDisc, null, tint = Muted, modifier = Modifier.size(24.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(album.ref.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            val artists = album.artists.joinToString(", ") { it.name }
            val details = listOfNotNull(artists.takeIf(String::isNotBlank), album.year?.toString(), album.type).joinToString(" · ")
            Text(details.ifBlank { "Альбом" }, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(PlayerIcons.ChevronRight, null, tint = Muted.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AlbumScreen(state: MainUiState, vm: PlayerViewModel) {
    val album = state.selectedAlbum ?: return
    val context = LocalContext.current
    val palette = LocalMusicPalette.current
    val focusManager = LocalFocusManager.current
    var query by rememberSaveable(album.ref.id, state.linkNavigationId) { mutableStateOf("") }
    val matchingIndices = remember(state.albumTracks, query) {
        val search = query.trim()
        state.albumTracks.indices.filter { index ->
            val track = state.albumTracks[index]
            search.isBlank() || track.title.contains(search, ignoreCase = true) ||
                track.artists.contains(search, ignoreCase = true)
        }.toSet()
    }
    val albumQueue = state.currentQueue.map { it.id } == state.albumTracks.map { it.id }
    val listState = rememberLazyListState()
    LaunchedEffect(state.linkNavigationId, state.linkedTrackId) {
        val id = state.linkedTrackId ?: return@LaunchedEffect
        query = ""
        val index = state.albumTracks.indexOfFirst { (it.originalYandexTrackId ?: it.id) == id }
        if (index >= 0) {
            var offset = 0
            var headings = 0
            if (state.albumVolumes.size > 1) {
                for (volume in state.albumVolumes) {
                    if (volume.tracks.isNotEmpty()) headings++
                    offset += volume.tracks.size
                    if (index < offset) break
                }
            }
            listState.scrollToItem(index + 2 + headings)
        }
        delay(3000)
        vm.clearLinkedTrack(state.linkNavigationId)
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("album-screen"),
        state = listState,
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item(key = "album-header") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(232.dp)
                        .shadow(24.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black.copy(alpha = 0.5f))
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    CoverArt(album.coverUrl, Modifier.fillMaxSize(), radius = 24, title = album.ref.title, id = album.ref.id)
                }
                Text(
                    album.ref.title,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 20.dp).semantics { heading() }
                )
                album.artists.forEach { artist ->
                    TextButton(
                        onClick = { vm.openArtist(SearchArtist(artist)) },
                        modifier = Modifier.testTag("album-artist:${artist.id}")
                    ) {
                        Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = palette.accent, fontWeight = FontWeight.Medium)
                    }
                }
                Text(
                    album.year?.toString() ?: "Год выпуска неизвестен",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("album-year")
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { vm.playAlbumTracks() },
                        enabled = state.albumTracks.isNotEmpty(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.onAccent
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("album-play")
                    ) {
                        Icon(PlayerIcons.PlayFilled, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Слушать альбом", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    }
                    AppCircleIconButton(
                        onClick = vm::toggleAlbumLike,
                        enabled = !state.albumLoading && !state.albumLikeLoading && !state.settings.offlineMode,
                        contentDescription = if (album.isLiked) "Убрать из любимых альбомов" else "Добавить в любимые альбомы",
                        modifier = Modifier.size(50.dp).testTag("album-like")
                    ) {
                        Icon(
                            if (album.isLiked) PlayerIcons.HeartFilled else PlayerIcons.HeartOutline,
                            contentDescription = null,
                            tint = if (album.isLiked) palette.accent else palette.text.copy(alpha = 0.78f),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    AppCircleIconButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "https://music.yandex.ru/album/${album.ref.id}")
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, "Поделиться альбомом")) }
                        },
                        contentDescription = "Поделиться альбомом",
                        modifier = Modifier.size(50.dp).testTag("album-share")
                    ) {
                        Icon(PlayerIcons.ShareUp, null, tint = palette.text.copy(alpha = 0.78f), modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
        item(key = "album-search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                shape = CircleShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                placeholder = { Text("Найти трек в альбоме", color = Muted, style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(PlayerIcons.SearchNav, null, tint = Muted, modifier = Modifier.size(19.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(PlayerIcons.CloseX, "Очистить", tint = Muted, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = palette.glass,
                    focusedContainerColor = palette.glassStrong,
                    unfocusedBorderColor = palette.glassBorder,
                    focusedBorderColor = palette.accent.copy(alpha = 0.55f),
                    cursorColor = palette.accent
                ),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp).testTag("album-track-search")
            )
        }
        if (state.albumLoading) item(key = "album-loading") { LoadingTracks() }
        state.albumError?.let { error ->
            item(key = "album-error") { SearchErrorRow(error) { vm.openAlbum(album) } }
        }
        val volumes = state.albumVolumes.ifEmpty { listOf(AlbumVolume(1, state.albumTracks)) }
        var offset = 0
        volumes.forEachIndexed { discIndex, volume ->
            val start = offset
            offset += volume.tracks.size
            val indices = (start until offset).filter { it in matchingIndices }
            if (indices.isNotEmpty() && volumes.size > 1) item(key = "album-disc:$discIndex") {
                SectionTitle("Диск ${volume.number}")
            }
            items(indices, key = { "album-track:$it" }) { index ->
                val track = state.albumTracks[index]
                val linked = state.linkedTrackId == (track.originalYandexTrackId ?: track.id)
                val highlight by animateColorAsState(
                    if (linked) palette.accent.copy(alpha = 0.14f) else Color.Transparent,
                    animationSpec = tween(350), label = "linked-track-highlight"
                )
                TrackRow(
                    track, state, vm,
                    onPlay = { vm.playAlbumTracks(index) },
                    trackNumber = index - start + 1,
                    currentOverride = if (albumQueue) state.currentIndex == index else state.currentTrack?.id == track.id,
                    modifier = Modifier.testTag("album-track:$index")
                        .background(highlight, RoundedCornerShape(16.dp))
                )
            }
        }
        if (!state.albumLoading && state.albumError == null && state.albumTracks.isEmpty()) {
            item(key = "album-empty") { EmptyState("Треков пока нет", "В альбоме нет доступных треков") }
        } else if (!state.albumLoading && state.albumError == null && matchingIndices.isEmpty()) {
            item(key = "album-no-matches") { EmptyState("Треков не найдено", "Измените запрос") }
        }
    }
}

@Composable
private fun SearchErrorRow(message: String, retry: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Не удалось загрузить раздел: $message", Modifier.weight(1f), color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = retry) { Text("Повторить") }
    }
}

@Composable
private fun SearchMoreButton(loading: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
        if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        else Text("Загрузить ещё")
    }
}

@Composable
private fun Collection(
    state: MainUiState,
    vm: PlayerViewModel,
    onCollapseTopBar: (Boolean) -> Unit = {}
) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var selectedArtist by rememberSaveable { mutableStateOf("") }
    var likedQuery by rememberSaveable { mutableStateOf("") }
    val likedListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val searchFocusRequester = remember { FocusRequester() }
    val artistGroups = remember(state.likedTracks) {
        state.likedTracks.groupBy { it.artists.split(',').firstOrNull()?.trim().orEmpty() }.filterKeys(String::isNotBlank)
    }
    val filteredLikedTracks = remember(state.likedTracks, likedQuery) {
        val q = likedQuery.trim()
        if (q.isBlank()) state.likedTracks
        else state.likedTracks.filter {
            it.title.contains(q, ignoreCase = true) || it.artists.contains(q, ignoreCase = true)
        }
    }
    val isScrolledDown by remember {
        derivedStateOf {
            section == 0 && state.selectedPlaylist == null && state.account != null &&
                (likedListState.firstVisibleItemIndex > 0 || likedListState.firstVisibleItemScrollOffset > 96)
        }
    }
    LaunchedEffect(isScrolledDown) { onCollapseTopBar(isScrolledDown) }
    DisposableEffect(Unit) { onDispose { onCollapseTopBar(false) } }

    val sectionNames = listOf("Мне нравится", "Плейлисты", "Исполнители", "История", "Загрузки")
    val palette = LocalMusicPalette.current
    Column(Modifier.fillMaxSize()) {
        // Collapsible offline status chip so scrolled track lists get more vertical space.
        AnimatedVisibility(
            visible = !isScrolledDown,
            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { vm.selectTab(AppTab.OFFLINE) },
                    shape = CircleShape,
                    color = palette.glass,
                    modifier = Modifier.testTag("offline-chip")
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(PlayerIcons.OfflineCheck, null, tint = palette.success, modifier = Modifier.size(16.dp))
                        Text(
                            "Офлайн · ${formatBytes(state.offlineBytes)}",
                            color = palette.text.copy(alpha = 0.86f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Pinned compact category chip strip (+ quick search loupe when scrolled down in "Мне нравится").
        Row(
            Modifier.fillMaxWidth()
                .padding(top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f)
                    .horizontalEdgeFade()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = if (isScrolledDown) 12.dp else 32.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sectionNames.forEachIndexed { index, label ->
                    AppPillChip(
                        selected = section == index,
                        onClick = {
                            section = index
                            selectedArtist = ""
                            vm.openPlaylist(null)
                            if (index == 4) vm.selectTab(AppTab.OFFLINE)
                        },
                        label = {
                            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    )
                }
            }
            AnimatedVisibility(
                visible = isScrolledDown,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140))
            ) {
                AppCircleIconButton(
                    onClick = {
                        scope.launch {
                            likedListState.animateScrollToItem(0)
                            runCatching { searchFocusRequester.requestFocus() }
                        }
                    },
                    contentDescription = "Найти в Мне нравится",
                    modifier = Modifier.padding(end = 12.dp).size(36.dp)
                ) {
                    Icon(PlayerIcons.SearchNav, null, tint = palette.text.copy(alpha = 0.84f), modifier = Modifier.size(18.dp))
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.account == null) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = palette.glass
                    ) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(PlayerIcons.UserCircle, null, tint = Muted, modifier = Modifier.size(46.dp))
                                Column(Modifier.padding(start = 12.dp)) {
                                    Text("Яндекс ID не подключён", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Локальная медиатека доступна в загрузках", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Text("Войдите, чтобы синхронизировать избранное и плейлисты.", color = Muted, modifier = Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodyMedium)
                            Button(
                                onClick = { vm.openAuthDialog(true) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                            ) {
                                Text("Войти через Яндекс ID", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else if (state.selectedPlaylist != null) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { vm.openPlaylist(null) }) {
                            Icon(PlayerIcons.ArrowBack, "Назад к коллекции", tint = Ink, modifier = Modifier.size(22.dp))
                        }
                    }
                    TrackList(state.playlistTracks, state, vm, loading = state.isLoadingLibrary,
                        header = { CollectionHeader(state.selectedPlaylist.title, state.selectedPlaylist.coverUrl,
                            state.playlistTracks, state, vm) { vm.startPlaylistWave(state.selectedPlaylist) } })
                }
            } else if (section == 1 && state.isLoadingLibrary) {
                LoadingTracks()
            } else if (section == 1) {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp)) {
                    if (state.playlists.isEmpty()) item(key = "empty", contentType = "empty") {
                        Text(if (state.isLoadingLibrary) "Загружаем плейлисты…" else "У вас пока нет плейлистов",
                            Modifier.padding(vertical = 16.dp), color = Muted)
                    }
                    items(state.playlists, key = { "${it.uid}:${it.kind}" }, contentType = { "playlist" }) { playlist ->
                        Row(Modifier.fillMaxWidth().clickable { vm.openPlaylist(playlist) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CoverArt(playlist.coverUrl, Modifier.size(56.dp), radius = 12, title = playlist.title, id = "${playlist.uid}:${playlist.kind}")
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(playlist.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(trackCount(playlist.trackCount), color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(PlayerIcons.ChevronRight, null, tint = Muted.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else if (section == 2 && selectedArtist.isBlank()) {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp)) {
                    if (artistGroups.isEmpty()) item { EmptyState("Исполнителей пока нет", "Отметьте треки, чтобы собрать медиатеку") }
                    items(artistGroups.toList(), key = { it.first }) { (artist, tracks) ->
                        Row(Modifier.fillMaxWidth().clickable { selectedArtist = artist }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CoverArt(tracks.firstOrNull()?.coverUrl, Modifier.size(52.dp), radius = 26, title = artist, id = artist)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(trackCount(tracks.size), color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(PlayerIcons.ChevronRight, null, tint = Muted.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else if (section == 3) {
                TrackList(state.historyTracks, state, vm, empty = "История появится после первого прослушивания")
            } else if (section == 2 && selectedArtist.isNotBlank()) {
                Column {
                    TextButton(onClick = { selectedArtist = "" }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Icon(PlayerIcons.ArrowBack, null, modifier = Modifier.size(18.dp), tint = palette.accent)
                        Spacer(Modifier.width(6.dp))
                        Text(selectedArtist, color = palette.text)
                    }
                    val tracks = artistGroups[selectedArtist].orEmpty()
                    TrackList(tracks, state, vm, empty = "Нет треков")
                }
            } else {
                // "Мне нравится" with compact capsule search bar and instant local filtering.
                val keys = remember(filteredLikedTracks) {
                    val seen = HashMap<String, Int>()
                    filteredLikedTracks.map { track -> val n = seen.getOrDefault(track.id, 0); seen[track.id] = n + 1; "${track.id}:$n" }
                }
                LazyColumn(
                    state = likedListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp)
                ) {
                    item(key = "header", contentType = "header") {
                        Column {
                            CollectionHeader(
                                title = "Мне нравится",
                                coverUrl = state.likedTracks.firstOrNull()?.coverUrl,
                                tracks = state.likedTracks,
                                state = state,
                                vm = vm,
                                likedCollection = true
                            ) { vm.startPlaylistWave() }

                            // Compact capsule search bar below "Моя волна по плейлисту".
                            OutlinedTextField(
                                value = likedQuery,
                                onValueChange = { likedQuery = it },
                                singleLine = true,
                                shape = CircleShape,
                                placeholder = {
                                    Text("Найти в Мне нравится", color = Muted, style = MaterialTheme.typography.bodyMedium)
                                },
                                leadingIcon = {
                                    Icon(PlayerIcons.SearchNav, null, tint = Muted, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    if (likedQuery.isNotEmpty()) {
                                        IconButton(onClick = { likedQuery = "" }) {
                                            Icon(PlayerIcons.CloseX, "Очистить поиск", tint = Muted, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    unfocusedContainerColor = palette.glass,
                                    focusedContainerColor = palette.glassStrong,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedBorderColor = palette.accent.copy(alpha = 0.45f),
                                    cursorColor = palette.accent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                                    .focusRequester(searchFocusRequester)
                                    .testTag("liked-search")
                            )
                        }
                    }
                    if (state.isLoadingLibrary && state.likedTracks.isEmpty()) {
                        item(key = "loading", contentType = "loading") { LoadingTracks() }
                    } else if (state.likedTracks.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            EmptyState("Треков пока нет", "Здесь появятся треки с отметкой «Мне нравится»")
                        }
                    } else if (filteredLikedTracks.isEmpty()) {
                        item(key = "no-matches", contentType = "empty") {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(PlayerIcons.SearchNav, null, tint = Muted, modifier = Modifier.size(30.dp))
                                Text("Ничего не найдено", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("Попробуйте другой запрос", color = Muted, style = MaterialTheme.typography.bodySmall)
                                Surface(
                                    onClick = { likedQuery = "" },
                                    shape = CircleShape,
                                    color = palette.glassStrong
                                ) {
                                    Text(
                                        "Сбросить поиск",
                                        color = palette.text,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(filteredLikedTracks, key = { index, _ -> keys[index] }, contentType = { _, _ -> "track" }) { index, track ->
                            TrackRow(track, state, vm, onPlay = { vm.playQueue(filteredLikedTracks, index) })
                        }
                    }
                }
            }

            // Soft top fade mask beneath the pinned category strip so scrolling tracks glide smoothly underneath.
            Box(
                Modifier.align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(16.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to palette.background.copy(alpha = 0.88f),
                            1f to Color.Transparent
                        )
                    )
            )
        }
    }
}

@Composable
private fun CollectionHeader(title: String, coverUrl: String?, tracks: List<Track>,
    state: MainUiState, vm: PlayerViewModel, likedCollection: Boolean = false, onWave: () -> Unit) {
    val palette = LocalMusicPalette.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (likedCollection) {
                LikedCoverArt(Modifier.size(116.dp).shadow(18.dp, RoundedCornerShape(22.dp), ambientColor = Color(0xFFE85B83).copy(alpha = 0.35f)))
            } else {
                CoverArt(
                    coverUrl,
                    Modifier.size(116.dp).shadow(16.dp, RoundedCornerShape(22.dp)),
                    radius = 22,
                    title = title,
                    id = title
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(trackCount(tracks.size), color = Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { vm.playQueue(tracks, 0) },
                enabled = tracks.isNotEmpty(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                modifier = Modifier.heightIn(min = 46.dp)
            ) {
                Icon(PlayerIcons.PlayFilled, null, Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Слушать", fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            val canDownload = tracks.any { track ->
                track.id !in state.downloadingIds && state.offlineTracks.none { it.id == track.id }
            }
            Surface(
                onClick = { vm.downloadTracks(tracks) },
                enabled = canDownload,
                shape = CircleShape,
                color = palette.glassStrong,
                border = BorderStroke(0.75.dp, palette.glassBorder),
                modifier = Modifier.heightIn(min = 46.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        PlayerIcons.DownloadOutline,
                        null,
                        tint = if (canDownload) palette.text else Muted.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Скачать",
                        color = if (canDownload) palette.text else Muted.copy(alpha = 0.5f),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }
        Surface(
            onClick = onWave,
            enabled = tracks.isNotEmpty(),
            shape = CircleShape,
            color = palette.glass,
            border = BorderStroke(0.75.dp, palette.glassBorder),
            modifier = Modifier.heightIn(min = 44.dp)
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(PlayerIcons.WavePulse, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Моя волна по плейлисту", style = MaterialTheme.typography.labelLarge, color = palette.text, maxLines = 1)
            }
        }
    }
}

@Composable
private fun LikedCoverArt(modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(22.dp)).background(
            Brush.linearGradient(listOf(Color(0xFFE86A5E), Color(0xFFC45276), Color(0xFF5E396E)))
        ),
        contentAlignment = Alignment.Center
    ) {
        Icon(PlayerIcons.HeartFilled, contentDescription = null, tint = Color.White, modifier = Modifier.size(46.dp))
    }
}

@Composable
private fun TrackList(tracks: List<Track>, state: MainUiState, vm: PlayerViewModel,
    empty: String = "Здесь пока нет треков", loading: Boolean = false, onDelete: ((Track) -> Unit)? = null, header: (@Composable () -> Unit)? = null) {
    val keys = remember(tracks) {
        val seen = HashMap<String, Int>()
        tracks.map { track -> val n = seen.getOrDefault(track.id, 0); seen[track.id] = n + 1; "${track.id}:$n" }
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        header?.let { item(key = "header", contentType = "header") { it() } }
        if (loading && tracks.isEmpty()) item(key = "loading", contentType = "loading") {
            LoadingTracks()
        }
        if (tracks.isEmpty() && !loading) item(key = "empty", contentType = "empty") { EmptyState("Треков пока нет", empty) }
        itemsIndexed(tracks, key = { index, _ -> keys[index] }, contentType = { _, _ -> "track" }) { index, track ->
            TrackRow(track, state, vm, onPlay = { vm.playQueue(tracks, index) }, onDelete = onDelete)
        }
    }
}

@Composable
private fun TrackRow(
    track: Track,
    state: MainUiState,
    vm: PlayerViewModel,
    onPlay: () -> Unit,
    onDelete: ((Track) -> Unit)? = null,
    featured: Boolean = false,
    trackNumber: Int? = null,
    currentOverride: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val current = currentOverride ?: (state.currentTrack?.id == track.id)
    val downloaded = track.isDownloaded || state.offlineTracks.any { it.id == track.id }
    val downloading = track.id in state.downloadingIds
    var menuExpanded by remember { mutableStateOf(false) }
    var showSource by remember { mutableStateOf(false) }
    var showLyrics by remember(track.id) { mutableStateOf(false) }
    var swipeOffset by remember(track.id) { mutableFloatStateOf(0f) }
    var swipeDirection by remember(track.id) { mutableIntStateOf(0) }
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    val swipeProgress by animateFloatAsState(
        targetValue = (abs(swipeOffset) / swipeThreshold).coerceIn(0f, 1f),
        animationSpec = tween(90), label = "track-row-swipe"
    )
    val palette = LocalMusicPalette.current
    val context = LocalContext.current
    val rowShape = RoundedCornerShape(16.dp)
    LaunchedEffect(swipeProgress == 0f) {
        if (swipeProgress == 0f) swipeDirection = 0
    }
    if (showSource) AlertDialog(onDismissRequest = { showSource = false },
        title = { Text("Версия без купюр") },
        text = { Text("Запись доступна в открытом каталоге. Источник: ${track.sourceTag.ifBlank { "Без купюр" }}.") },
        confirmButton = {
            TextButton(onClick = {
                showSource = false
                val source = track.uncensoredUrls.firstOrNull()?.let(::catalogRepositoryUrl)
                if (source != null) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source))) }
            }, enabled = track.uncensoredUrls.isNotEmpty()) { Text("Источник базы") }
        }, dismissButton = { TextButton(onClick = { showSource = false }) { Text("Закрыть") } })
    if (showLyrics) LyricsDialog(state, track, onRetry = { vm.loadLyrics(track) },
        onDismiss = { showLyrics = false })

    Box(modifier.semantics { selected = current }.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).clip(rowShape)
        .background(when {
            swipeDirection > 0 -> OfflineGreen.copy(alpha = 0.18f * swipeProgress)
            swipeDirection < 0 -> palette.accent.copy(alpha = 0.16f * swipeProgress)
            else -> Color.Transparent
        })) {
        Box(Modifier.matchParentSize()) {
            if (swipeDirection > 0) Row(Modifier.align(Alignment.CenterStart).padding(start = 16.dp).alpha(swipeProgress),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(PlayerIcons.QueueList, null, tint = OfflineGreen, modifier = Modifier.size(19.dp))
                Text("Следующим", Modifier.padding(start = 8.dp), color = OfflineGreen, style = MaterialTheme.typography.labelMedium)
            } else if (swipeDirection < 0) Row(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).alpha(swipeProgress),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(if (track.isLiked) PlayerIcons.HeartFilled else PlayerIcons.HeartOutline,
                    null, tint = palette.accent, modifier = Modifier.size(19.dp))
                Text(if (track.isLiked) "Убрать лайк" else "Мне нравится",
                    Modifier.padding(start = 8.dp), color = palette.accent, style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .playerSwipes(track.id,
                    onLeft = {
                        if (state.account != null) vm.toggleLike(track)
                        else Toast.makeText(context, "Войдите, чтобы отмечать треки", Toast.LENGTH_SHORT).show()
                    },
                    onRight = { vm.enqueue(track, playNext = true) },
                    onHorizontalOffset = { offset ->
                        swipeOffset = offset
                        if (offset != 0f) swipeDirection = if (offset < 0f) -1 else 1
                    })
                .clip(rowShape)
                .background(if (current) palette.accent.copy(alpha = 0.12f) else Color.Transparent)
                .then(if (current) Modifier.border(1.dp, palette.accent.copy(alpha = 0.20f), rowShape) else Modifier)
                .clickable(onClick = onPlay)
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (trackNumber != null) {
                Text(
                    trackNumber.toString(),
                    modifier = Modifier.width(30.dp).testTag("track-number"),
                    color = if (current) palette.accent else Muted,
                    maxLines = 1,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                )
            } else {
                CoverArt(
                    track.coverUrl,
                    Modifier.size(if (featured) 60.dp else 48.dp),
                    radius = if (featured) 12 else 10,
                    title = track.title,
                    artists = track.artists,
                    id = track.id
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    track.title,
                    color = if (current) palette.text else Ink,
                    style = if (featured) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    if (track.isUncensored && state.activeTab != AppTab.UNCENSORED) {
                        Text(
                            "Без купюр",
                            color = palette.text.copy(alpha = 0.84f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(end = 6.dp).clip(RoundedCornerShape(5.dp))
                                .background(palette.glassStrong).padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        track.artists.ifBlank { "Неизвестный исполнитель" },
                        color = Muted,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (current && state.isPlaying) MiniEqualizer(Modifier.padding(end = 8.dp), palette.accent)
            if (track.durationMs > 0 && !featured) {
                Text(
                    formatTime(track.durationMs),
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(40.dp)) {
                    Icon(PlayerIcons.MoreVertical, "Действия с треком", tint = Muted, modifier = Modifier.size(20.dp))
                }
                if (menuExpanded) TrackActionSheet(
                    track, state, vm,
                    onDismiss = { menuExpanded = false },
                    onDownload = { if (onDelete != null) onDelete(track) else if (downloaded) vm.deleteOffline(track.id) else vm.downloadTrack(track) },
                    onSource = { showSource = true },
                    onArtist = { vm.openArtist(SearchArtist(it)) },
                    onAlbum = { vm.openAlbum(SearchAlbum(it)) },
                    onLyrics = { showLyrics = true }
                )
            }
            if (downloading) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), strokeWidth = 2.dp, color = palette.accent)
            else if (onDelete != null) IconButton(onClick = { onDelete(track) }, modifier = Modifier.size(38.dp)) {
                Icon(PlayerIcons.TrashOutline, "Удалить загрузку", tint = Muted, modifier = Modifier.size(18.dp))
            }
            else if (downloaded) Icon(PlayerIcons.OfflineCheck, "Сохранено офлайн",
                Modifier.padding(end = 10.dp).size(16.dp), tint = OfflineGreen)
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        style = MaterialTheme.typography.titleMedium)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackActionSheet(track: Track, state: MainUiState, vm: PlayerViewModel,
    onDismiss: () -> Unit, onDownload: () -> Unit, onSource: () -> Unit,
    onArtist: (ArtistRef) -> Unit, onAlbum: (AlbumRef) -> Unit, onLyrics: () -> Unit) {
    val context = LocalContext.current
    val artists by trackArtists(track, state, vm)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CardDark, contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(track.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artists, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            @Composable fun action(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, click: () -> Unit) {
                TextButton(onClick = { onDismiss(); click() }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Icon(icon, null); Spacer(Modifier.width(12.dp)); Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (artists.size > 1) {
                artists.forEach { artist ->
                    action("Исполнитель: ${artist.name}", PlayerIcons.UserCircle) { onArtist(artist) }
                }
            } else action("Перейти к исполнителю", PlayerIcons.UserCircle,
                click = { artists.firstOrNull()?.let(onArtist) }, enabled = artists.isNotEmpty())
            action("Перейти к альбому", PlayerIcons.AlbumDisc,
                click = { onAlbum(track.albumRefs.first()) }, enabled = track.albumRefs.isNotEmpty())
            val isDownloaded = track.isDownloaded || state.offlineTracks.any { it.id == track.id }
            val isLikedTrack = state.likedTracks.any { it.id == track.id } || track.isLiked
            action(
                if (isLikedTrack) "Убрать из любимых" else "Добавить в любимые",
                if (isLikedTrack) PlayerIcons.HeartFilled else PlayerIcons.HeartOutline,
                enabled = state.account != null
            ) {
                vm.toggleLike(track)
            }
            action("Поделиться", PlayerIcons.ShareUp) {
                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "https://music.yandex.ru/track/${track.originalYandexTrackId ?: track.id}") }
                runCatching { context.startActivity(Intent.createChooser(send, "Поделиться треком")) }
            }
            action("Добавить в очередь", PlayerIcons.QueueList) { vm.enqueue(track) }
            action("Играть следующим", PlayerIcons.SkipNextFilled) { vm.enqueue(track, playNext = true) }
            action("Моя волна по треку", PlayerIcons.WavePulse) { vm.startTrackWave(track) }
            action("Текст песни", PlayerIcons.LyricsText) { onLyrics() }
            action(if (isDownloaded) "Удалить офлайн" else "Скачать офлайн",
                if (isDownloaded) PlayerIcons.DownloadCheckOutline else PlayerIcons.DownloadOutline) { onDownload() }
            if (track.isUncensored) action("Информация о версии", PlayerIcons.InfoOutline) { onSource() }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Закрыть") }
        }
    }
}

@Composable
private fun EmptyState(title: String, message: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(PlayerIcons.MusicNoteOutline, null, tint = Muted, modifier = Modifier.size(34.dp))
        Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        Text(message, Modifier.padding(top = 4.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MiniEqualizer(modifier: Modifier = Modifier, color: Color) {
    val transition = rememberInfiniteTransition(label = "track-equalizer")
    val phase by transition.animateFloat(0f, (2 * PI).toFloat(), animationSpec = infiniteRepeatable(tween(680, easing = FastOutSlowInEasing)), label = "equalizer-phase")
    Row(modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { index ->
            val height = (5f + 8f * abs(sin(phase + index * 1.7f))).dp
            Box(Modifier.width(2.dp).height(height).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

@Composable
private fun ArtworkWaveVisualizer(artworkColor: State<Color>, active: Boolean, expanded: Boolean = false) {
    WaveVisualizer(color = artworkColor.value, background = BgDark, active = active, expanded = expanded)
}

@Composable
private fun WaveVisualizer(color: Color, background: Color, active: Boolean, expanded: Boolean = false) {
    val palette = LocalMusicPalette.current
    val baseStroke = artworkTintForSurface(color, background).let { safe ->
        lerp(palette.text, safe, 0.35f)
    }
    val accentStroke = lerp(baseStroke, palette.accent, 0.55f)
    val transition = rememberInfiniteTransition(label = "wave-visualizer")
    val phase = if (active) transition.animateFloat(
        0f,
        (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing)),
        label = "phase"
    ).value else 0f
    val height = if (expanded) 156.dp else 112.dp
    Canvas(
        Modifier.fillMaxWidth()
            .height(height)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Transparent,
                        0.12f to Color.Black,
                        0.88f to Color.Black,
                        1f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    ) {
        val p = if (active) phase else 0f
        val lineCount = 4
        val ampScale = if (expanded) 22.dp.toPx() else 14.dp.toPx()
        for (line in 0 until lineCount) {
            val path = Path()
            val offsetFactor = (line - (lineCount - 1) / 2f)
            val center = size.height / 2f + offsetFactor * 10.dp.toPx()
            for (step in 0..120) {
                val t = step / 120f
                val x = size.width * t
                val envelope = sin(PI * t).toFloat()
                val freq = 10.5 - line * 0.7
                val y = center + sin(step / freq + p + line * 0.92).toFloat() * envelope * (ampScale - line * 2.dp.toPx())
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val isHeroLine = line == 1 || line == 2
            val lineColor = if (isHeroLine) accentStroke else baseStroke
            val alphaMult = if (isHeroLine) 0.90f else 0.42f
            for (halo in 2 downTo 1) {
                drawPath(
                    path,
                    lineColor.copy(alpha = (if (active) 0.06f else 0.025f) * (3 - halo)),
                    style = Stroke(width = (3.5f + halo * 5.5f).dp.toPx(), cap = StrokeCap.Round)
                )
            }
            drawPath(
                path,
                lineColor.copy(alpha = alphaMult),
                style = Stroke(width = (if (isHeroLine) 2.2f else 1.4f).dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

private fun catalogSourceLabel(url: String): String? = runCatching {
    val uri = java.net.URI(url)
    val parts = uri.path.split('/').filter(String::isNotBlank)
    if (uri.host != "raw.githubusercontent.com" || parts.size < 2) null else "${parts[0]}/${parts[1]}"
}.getOrNull()

private fun catalogRepositoryUrl(url: String): String? = catalogSourceLabel(url)?.let { "https://github.com/$it" }

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f ГБ".format(java.util.Locale.ROOT, bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f МБ".format(java.util.Locale.ROOT, bytes / (1024.0 * 1024))
    else -> "${(bytes / 1024).coerceAtLeast(0)} КБ"
}

private fun databaseCount(count: Int): String {
    val lastTwo = count % 100
    val word = when {
        lastTwo in 11..14 -> "баз"
        count % 10 == 1 -> "база"
        count % 10 in 2..4 -> "базы"
        else -> "баз"
    }
    return "$count $word"
}

@Composable
private fun OfflineScreen(state: MainUiState, vm: PlayerViewModel, onDelete: (Track) -> Unit) {
    val palette = LocalMusicPalette.current
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.glass,
                border = BorderStroke(0.75.dp, palette.glassBorder)
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text(formatBytes(state.offlineBytes), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("${trackCount(state.offlineTracks.size)} сохранено офлайн", color = Muted, style = MaterialTheme.typography.bodySmall)
                    if (state.offlineTracks.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { vm.playQueue(state.offlineTracks, 0) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                            ) {
                                Icon(PlayerIcons.PlayFilled, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Слушать всё", maxLines = 1, fontWeight = FontWeight.SemiBold)
                            }
                            Surface(
                                onClick = { vm.playQueue(state.offlineTracks.shuffled(), 0) },
                                shape = CircleShape,
                                color = palette.glassStrong,
                                border = BorderStroke(0.75.dp, palette.glassBorder),
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(PlayerIcons.ShuffleOutline, null, tint = palette.text, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Перемешать", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (state.offlineTracks.isEmpty()) {
            Column(Modifier.fillMaxWidth().weight(1f).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(PlayerIcons.OfflineCheck, null, tint = Muted, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text("Загрузок пока нет", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Сохраняйте треки из каталога, чтобы слушать их без сети", color = Muted, modifier = Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall)
                Button(
                    onClick = { vm.selectTab(AppTab.UNCENSORED) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
                    modifier = Modifier.padding(top = 18.dp).heightIn(min = 46.dp)
                ) {
                    Text("Перейти в каталог", fontWeight = FontWeight.SemiBold)
                }
            }
        } else TrackList(state.offlineTracks, state, vm, onDelete = onDelete)
    }
}

@Composable
private fun MiniPlayer(
    state: MainUiState,
    vm: PlayerViewModel,
    artworkColor: State<Color>,
    onOpen: () -> Unit,
    onVerticalDrag: (Float) -> Unit,
    onVerticalDragEnd: () -> Unit
) {
    val progress by vm.progress.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    val prevTrack = if (state.hasPreviousTrack) state.currentQueue.getOrNull(state.currentIndex - 1) else null
    val nextTrack = if (state.hasNextTrack) state.currentQueue.getOrNull(state.currentIndex + 1) else null
    val prevTint = rememberArtworkColor(prevTrack?.coverUrl)
    val nextTint = rememberArtworkColor(nextTrack?.coverUrl)
    val palette = LocalMusicPalette.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    var switching by remember { mutableStateOf(false) }

    LaunchedEffect(track.id) {
        if (!switching) dragOffset.snapTo(0f)
    }

    val progressFraction = if (progress.durationMs > 0) {
        (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
    } else 0f

    val sideMargin = 12.dp
    val cardGap = 10.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(androidx.compose.ui.graphics.RectangleShape)
    ) {
        val cardWidth = (maxWidth - sideMargin * 2).coerceAtLeast(1.dp)
        val stepPx = with(density) { (cardWidth + cardGap).toPx() }
        val flingThresholdPx = with(density) { 420.dp.toPx() }
        val dragThresholdPx = stepPx * 0.32f
        val currentOffset = dragOffset.value

        val gestureModifier = Modifier.pointerInput(track.id, prevTrack?.id, nextTrack?.id, stepPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val touchSlop = viewConfiguration.touchSlop
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                var axis: Int? = null // 1 = horizontal carousel, 2 = vertical full-player expand
                var lastY = down.position.y
                var completed = false

                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (event.changes.any { it.id != down.id && it.pressed }) break
                    tracker.addPosition(change.uptimeMillis, change.position)
                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y
                    val stepDy = change.position.y - lastY
                    lastY = change.position.y

                    if (axis == null) {
                        if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                            axis = if (abs(dx) >= abs(dy)) 1 else 2
                        }
                    }

                    if (axis == 1) {
                        change.consume()
                        val resisted = when {
                            dx > 0f && prevTrack == null -> dx * 0.24f
                            dx < 0f && nextTrack == null -> dx * 0.24f
                            else -> dx.coerceIn(-stepPx, stepPx)
                        }
                        scope.launch { dragOffset.snapTo(resisted) }
                    } else if (axis == 2) {
                        change.consume()
                        onVerticalDrag(stepDy)
                    }

                    if (!change.pressed) {
                        completed = event.type == PointerEventType.Release
                        break
                    }
                }

                if (axis == 1) {
                    val velocityX = tracker.calculateVelocity().x
                    val current = dragOffset.value
                    val goNext = completed && nextTrack != null && (current <= -dragThresholdPx || velocityX <= -flingThresholdPx)
                    val goPrev = completed && prevTrack != null && (current >= dragThresholdPx || velocityX >= flingThresholdPx)
                    scope.launch {
                        when {
                            goNext -> {
                                switching = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                dragOffset.animateTo(-stepPx, spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium))
                                vm.playNext()
                                dragOffset.snapTo(0f)
                                switching = false
                            }
                            goPrev -> {
                                switching = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                dragOffset.animateTo(stepPx, spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium))
                                vm.swipePreviousTrack()
                                dragOffset.snapTo(0f)
                                switching = false
                            }
                            else -> {
                                dragOffset.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    }
                } else if (axis == 2) {
                    onVerticalDragEnd()
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .semantics { contentDescription = "Открыть плеер" }
                .then(gestureModifier)
        ) {
            if (prevTrack != null) {
                MiniPlayerCard(
                    track = prevTrack,
                    artworkTint = prevTint,
                    isActive = false,
                    progressFraction = 0f,
                    showLike = state.account != null,
                    isPlaying = false,
                    isLoading = false,
                    hasNext = true,
                    onOpen = {},
                    onLike = {},
                    onPlayPause = {},
                    onNext = {},
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = sideMargin)
                        .width(cardWidth)
                        .height(64.dp)
                        .graphicsLayer { translationX = currentOffset - stepPx }
                )
            }
            MiniPlayerCard(
                track = track,
                artworkTint = artworkColor.value,
                isActive = true,
                progressFraction = progressFraction,
                showLike = state.account != null,
                isPlaying = state.isPlaying,
                isLoading = state.isLoadingTrack,
                hasNext = state.hasNextTrack,
                onOpen = onOpen,
                onLike = { vm.toggleLike(track) },
                onPlayPause = vm::togglePlayPause,
                onNext = vm::playNext,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = sideMargin)
                    .width(cardWidth)
                    .height(64.dp)
                    .graphicsLayer { translationX = currentOffset }
            )
            if (nextTrack != null) {
                MiniPlayerCard(
                    track = nextTrack,
                    artworkTint = nextTint,
                    isActive = false,
                    progressFraction = 0f,
                    showLike = state.account != null,
                    isPlaying = false,
                    isLoading = false,
                    hasNext = state.currentQueue.getOrNull(state.currentIndex + 2) != null,
                    onOpen = {},
                    onLike = {},
                    onPlayPause = {},
                    onNext = {},
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = sideMargin)
                        .width(cardWidth)
                        .height(64.dp)
                        .graphicsLayer { translationX = currentOffset + stepPx }
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerCard(
    track: Track,
    artworkTint: Color,
    isActive: Boolean,
    progressFraction: Float,
    showLike: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    hasNext: Boolean,
    onOpen: () -> Unit,
    onLike: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMusicPalette.current
    val shape = RoundedCornerShape(20.dp)
    val safeArtworkTint = artworkTintForSurface(artworkTint, palette.floatingBar)
    Box(
        modifier = modifier
            .shadow(
                elevation = if (isActive) 14.dp else 6.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.42f),
                spotColor = Color.Black.copy(alpha = 0.42f)
            )
            .clip(shape)
            .background(palette.floatingBar)
            .drawBehind {
                drawRect(
                    Brush.horizontalGradient(
                        listOf(safeArtworkTint.copy(alpha = 0.24f), Color.Transparent)
                    )
                )
            }
            .then(if (isActive) Modifier.clickable(onClick = onOpen) else Modifier)
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 9.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverArt(
                track.coverUrl,
                Modifier.size(44.dp),
                radius = 10,
                title = track.title,
                artists = track.artists,
                id = track.id
            )
            Column(Modifier.weight(1f).padding(start = 10.dp, end = 4.dp).widthIn(min = 0.dp)) {
                MiniTrackText(track)
            }
            if (showLike) {
                IconButton(onClick = onLike, enabled = isActive, modifier = Modifier.size(38.dp)) {
                    PlayerLikeIcon(
                        track.isLiked,
                        if (track.isLiked) "Убрать из избранного" else "Мне нравится",
                        Modifier.size(20.dp),
                        inactiveTint = palette.text.copy(alpha = if (isActive) 0.68f else 0.42f),
                        activeTint = palette.accent
                    )
                }
            }
            IconButton(onClick = onPlayPause, enabled = isActive, modifier = Modifier.size(38.dp)) {
                if (isLoading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                } else {
                    PlayerPlayPauseIcon(
                        isPlaying,
                        "Пуск/Пауза",
                        Modifier.size(21.dp),
                        tint = palette.text.copy(alpha = if (isActive) 1f else 0.55f)
                    )
                }
            }
            IconButton(onClick = onNext, enabled = isActive && hasNext, modifier = Modifier.size(36.dp)) {
                Icon(
                    PlayerIcons.SkipNextFilled,
                    "Следующий",
                    Modifier.size(19.dp),
                    tint = palette.text.copy(alpha = if (isActive && hasNext) 0.85f else 0.30f)
                )
            }
        }
        // Progress bar sits strictly inside the active rounded card.
        if (isActive) {
            Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp)) {
                drawRect(palette.text.copy(alpha = 0.12f))
                drawRect(palette.accent, size = androidx.compose.ui.geometry.Size(size.width * progressFraction, size.height))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniTrackText(track: Track) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(track.title, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 300))
        Text(track.artists, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun trackArtists(track: Track, state: MainUiState, vm: PlayerViewModel): State<List<ArtistRef>> =
    key(track, state.settings.offlineMode, state.account, vm) {
        produceState(track.navigationArtists()) { value = vm.resolveTrackArtists(track) }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullPlayer(
    state: MainUiState,
    vm: PlayerViewModel,
    artworkColor: State<Color>,
    onClose: () -> Unit,
    progressProvider: () -> Float,
    onVerticalDrag: (Float) -> Float,
    onVerticalDragEnd: (Float) -> Unit,
    onOpenArtist: (ArtistRef) -> Unit,
    onOpenAlbum: (AlbumRef) -> Unit
) {
    val progress by vm.progress.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    var scrubPreview by remember(track.id) { mutableStateOf<Float?>(null) }
    val artists by trackArtists(track, state, vm)
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSource by remember { mutableStateOf(false) }
    var showActions by remember(track.id) { mutableStateOf(false) }
    var showArtistPicker by remember(track.id) { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(true) }
    var lyricsFullscreen by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = lyricsFullscreen) { lyricsFullscreen = false }

    val openArtist: (ArtistRef) -> Unit = { artist ->
        showActions = false
        showArtistPicker = false
        onOpenArtist(artist)
    }
    val openAlbum: (AlbumRef) -> Unit = { album ->
        showActions = false
        showArtistPicker = false
        onOpenAlbum(album)
    }
    val downloaded = track.isDownloaded || state.offlineTracks.any { it.id == track.id }
    val downloading = track.id in state.downloadingIds
    val context = LocalContext.current
    val playInteraction = remember { MutableInteractionSource() }
    val playPressed by playInteraction.collectIsPressedAsState()
    val playScale = animateFloatAsState(if (playPressed) 0.92f else 1f, tween(120), label = "play press")
    val coverScale = animateFloatAsState(
        if (state.isPlaying) 1f else 0.96f,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "cover-scale"
    )
    val swipeNext: (() -> Unit)? = if (state.hasNextTrack) vm::playNext else null
    val swipePrevious: (() -> Unit)? = if (state.hasPreviousTrack) vm::swipePreviousTrack else null
    val nextTrack = state.currentQueue.getOrNull(state.currentIndex + 1)

    // Always use a deep, warm cover-derived dark atmosphere for both player states.
    val baseDark = Color(0xFF0C0A0C)
    val artworkTint = contrastSafeArtworkColor(artworkColor.value, dark = true)
    val inactiveIcon = Color.White.copy(alpha = 0.68f)

    val shareTrack: () -> Unit = {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://music.yandex.ru/track/${track.originalYandexTrackId ?: track.id}")
        }
        runCatching { context.startActivity(Intent.createChooser(send, "Поделиться треком")) }
        Unit
    }

    if (showArtistPicker) AlertDialog(
        onDismissRequest = { showArtistPicker = false },
        title = { Text("Выберите исполнителя") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                artists.forEach { artist ->
                    TextButton(
                        onClick = { openArtist(artist) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("player-artist:${artist.source}:${artist.id}")
                    ) {
                        Text(artist.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showArtistPicker = false }) { Text("Отмена") } }
    )
    if (showSource) AlertDialog(
        onDismissRequest = { showSource = false },
        title = { Text("Источник версии") },
        text = {
            Text("${track.sourceTag.ifBlank { "Без купюр" }}${track.uncensoredUrls.firstOrNull()?.let { " · ${catalogSourceLabel(it).orEmpty()}" }.orEmpty()}")
        },
        confirmButton = {
            TextButton(onClick = {
                showSource = false
                val url = track.uncensoredUrls.firstOrNull()?.let(::catalogRepositoryUrl)
                if (url != null) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }, enabled = track.uncensoredUrls.isNotEmpty()) { Text("Открыть источник") }
        },
        dismissButton = { TextButton(onClick = { showSource = false }) { Text("Закрыть") } }
    )

    val dismissNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && progressProvider() < 1f) {
                    return Offset(0f, onVerticalDrag(available.y))
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && !lyricsFullscreen) {
                    return Offset(0f, onVerticalDrag(available.y))
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (progressProvider() < 1f) {
                    onVerticalDragEnd(available.y)
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .testTag("full-player")
            .nestedScroll(dismissNestedScroll)
            .drawBehind {
                // Deep dynamic vertical gradient + soft upper radial bloom from the cover palette.
                drawRect(
                    Brush.verticalGradient(
                        listOf(
                            lerp(baseDark, artworkTint, 0.72f),
                            lerp(baseDark, artworkTint, 0.34f),
                            lerp(baseDark, artworkTint, 0.14f),
                            baseDark
                        )
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lerp(artworkTint, PlayerAccent, 0.16f).copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.28f, size.height * 0.22f),
                        radius = size.maxDimension * 0.62f
                    ),
                    radius = size.maxDimension * 0.62f,
                    center = Offset(size.width * 0.28f, size.height * 0.22f)
                )
            }
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Shared clean Top Bar for both main screen and fullscreen lyrics mode.
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .heightIn(min = 48.dp)
                    .playerSwipes(track.id, swipeNext, swipePrevious, hapticFeedback = false),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.size(44.dp)) {
                    Icon(
                        PlayerIcons.ChevronDown,
                        contentDescription = "Закрыть плеер",
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Box(
                    modifier = Modifier.weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            when {
                                state.isWaveQueue -> vm.selectTab(AppTab.WAVE)
                                state.playbackSource == "Без купюр" -> vm.selectTab(AppTab.UNCENSORED)
                                else -> vm.selectTab(AppTab.MY)
                            }
                            onClose()
                        }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.isWaveQueue) "Моя волна" else state.playbackSource,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = { showQueue = !showQueue }, modifier = Modifier.size(44.dp)) {
                    Icon(
                        PlayerIcons.QueueList,
                        contentDescription = "Очередь воспроизведения",
                        tint = if (showQueue) Color.White else inactiveIcon,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Smooth shared-feeling scale + fade transition between State 1 and State 2.
            AnimatedContent(
                targetState = lyricsFullscreen,
                transitionSpec = {
                    val entering = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        scaleIn(tween(300, easing = FastOutSlowInEasing), initialScale = if (targetState) 0.94f else 1.03f)
                    val exiting = fadeOut(tween(190, easing = FastOutSlowInEasing)) +
                        scaleOut(tween(220, easing = FastOutSlowInEasing), targetScale = if (targetState) 1.03f else 0.94f)
                    entering togetherWith exiting
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "player-lyrics-mode"
            ) { isFullscreen ->
                if (isFullscreen) {
                    // STATE 2 — Fullscreen lyrics with top-right collapse button and floating mini-player.
                    Box(Modifier.fillMaxSize()) {
                        InlineSyncedLyrics(
                            state = state,
                            track = track,
                            positionMs = progress.positionMs,
                            isPlaying = state.isPlaying,
                            isBuffering = state.isLoadingTrack,
                            tintColor = artworkTint,
                            onLoad = { vm.loadLyrics(track) },
                            onSeek = vm::seekTo,
                            onClose = { lyricsFullscreen = false },
                            fullscreen = true,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Circular translucent collapse button below the top bar.
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 20.dp)
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                                .clickable { lyricsFullscreen = false }
                                .semantics { contentDescription = "Свернуть полноэкранный текст" }
                                .testTag("lyrics-collapse-button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                PlayerIcons.CollapseDiagonal,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        FullscreenLyricsMiniPlayer(
                            track = track,
                            progressFraction = if (progress.durationMs > 0)
                                (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f) else 0f,
                            isPlaying = state.isPlaying,
                            isLoading = state.isLoadingTrack,
                            canLike = state.account != null,
                            onExpand = { lyricsFullscreen = false },
                            onToggleLike = { vm.toggleLike(track) },
                            onTogglePlayPause = vm::togglePlayPause,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        )
                    }
                } else {
                    // STATE 1 — Main player screen with rounded lyrics card, pills, and peek queue sheet.
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        val usableHeight = (maxHeight - navBarBottom).coerceAtLeast(360.dp)
                        val fixedChrome = 366.dp
                        val cardSize = (usableHeight - fixedChrome)
                            .coerceAtMost(maxWidth - 40.dp)
                            .coerceIn(192.dp, 344.dp)
                        val spareSpace = (usableHeight - fixedChrome - cardSize).coerceAtLeast(0.dp)
                        val topGap = 6.dp + (spareSpace * 0.25f)
                        val underCardGap = 16.dp + (spareSpace * 0.35f)
                        val beforePeekGap = 14.dp + (spareSpace * 0.40f)

                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.height(topGap))

                            // Rounded square-ish lyrics card / cover art container.
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .fillMaxWidth()
                                    .height(cardSize),
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = showLyrics,
                                    transitionSpec = {
                                        (fadeIn(tween(220)) + scaleIn(tween(260), initialScale = 0.97f)) togetherWith
                                            (fadeOut(tween(180)) + scaleOut(tween(220), targetScale = 0.97f))
                                    },
                                    label = "player-cover-or-lyrics"
                                ) { lyricsVisible ->
                                    if (lyricsVisible) {
                                        InlineSyncedLyrics(
                                            state = state,
                                            track = track,
                                            positionMs = progress.positionMs,
                                            isPlaying = state.isPlaying,
                                            isBuffering = state.isLoadingTrack,
                                            tintColor = artworkTint,
                                            onLoad = { vm.loadLyrics(track) },
                                            onSeek = vm::seekTo,
                                            onClose = { showLyrics = false },
                                            fullscreen = false,
                                            onToggleFullscreen = { lyricsFullscreen = true },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Box(
                                                Modifier.sizeIn(maxWidth = cardSize, maxHeight = cardSize)
                                                    .aspectRatio(1f)
                                                    .playerSwipes(track.id, swipeNext, swipePrevious, hapticFeedback = false)
                                                    .graphicsLayer { scaleX = coverScale.value; scaleY = coverScale.value }
                                                    .shadow(28.dp, RoundedCornerShape(26.dp))
                                                    .clip(RoundedCornerShape(26.dp))
                                                    .clickable { showLyrics = true }
                                            ) {
                                                AnimatedContent(targetState = track.coverUrl, transitionSpec = {
                                                    (fadeIn(tween(280)) + scaleIn(tween(280), initialScale = 0.97f)) togetherWith
                                                        fadeOut(tween(180))
                                                }, label = "player-cover") { url ->
                                                    if (url.isNullOrBlank()) {
                                                        FullPlayerVinylDisc(isPlaying = state.isPlaying, modifier = Modifier.fillMaxSize())
                                                    } else {
                                                        CoverArt(
                                                            url,
                                                            Modifier.fillMaxSize(),
                                                            radius = 26,
                                                            title = track.title,
                                                            artists = track.artists,
                                                            id = track.id
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(underCardGap))

                            // Track info row: 2 compact lines (title + artist; album hidden on this screen).
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f).padding(end = 4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = track.title,
                                            modifier = Modifier.weight(1f, fill = false),
                                            color = Color.White,
                                            fontSize = 21.sp,
                                            lineHeight = 26.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = track.artists,
                                        modifier = Modifier.fillMaxWidth()
                                            .testTag("player-artists")
                                            .clickable(enabled = artists.isNotEmpty()) {
                                                if (artists.size == 1) openArtist(artists.first())
                                                else showArtistPicker = true
                                            },
                                        color = Color.White.copy(alpha = 0.64f),
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = shareTrack, modifier = Modifier.size(42.dp)) {
                                    Icon(
                                        PlayerIcons.ShareUp,
                                        contentDescription = "Поделиться",
                                        tint = inactiveIcon,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Box {
                                    IconButton(onClick = { showActions = true }, modifier = Modifier.size(42.dp)) {
                                        Icon(
                                            PlayerIcons.MoreVertical,
                                            contentDescription = "Действия с треком",
                                            tint = inactiveIcon,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    if (showActions) TrackActionSheet(
                                        track, state, vm,
                                        onDismiss = { showActions = false },
                                        onDownload = { if (downloaded) vm.deleteOffline(track.id) else vm.downloadTrack(track) },
                                        onSource = { showSource = true },
                                        onArtist = openArtist,
                                        onAlbum = openAlbum,
                                        onLyrics = { showLyrics = true }
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            // Delicate single micro-wave progress bar + solid small dot thumb.
                            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                                key(track.id) {
                                    PlaybackProgress(
                                        progress = if (progress.durationMs > 0)
                                            (progress.positionMs.toDouble() / progress.durationMs).toFloat() else 0f,
                                        durationMs = progress.durationMs,
                                        playbackState = when {
                                            state.isLoadingTrack -> PlaybackState.Buffering
                                            state.isPlaying -> PlaybackState.Playing
                                            else -> PlaybackState.Paused
                                        },
                                        onScrubPreview = { scrubPreview = it },
                                        onSeek = { fraction ->
                                            if (progress.durationMs > 0) {
                                                vm.seekTo(
                                                    (fraction.toDouble() * progress.durationMs).toLong()
                                                        .coerceIn(0L, progress.durationMs)
                                                )
                                            }
                                        },
                                        activeColor = PlayerAccent,
                                        inactiveColor = Color.White.copy(alpha = 0.18f)
                                    )
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        formatTime(
                                            scrubPreview?.let { (it.toDouble() * progress.durationMs).toLong() }
                                                ?: progress.positionMs
                                        ),
                                        color = Color.White.copy(alpha = 0.60f),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 12.sp,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                    if (progress.durationMs > 0) {
                                        Text(
                                            formatTime(progress.durationMs),
                                            color = Color.White.copy(alpha = 0.60f),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 12.sp,
                                                fontFeatureSettings = "tnum"
                                            )
                                        )
                                    }
                                }
                            }

                            // Main 5-element transport row on a single horizontal axis.
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = vm::dislikeWaveTrack,
                                    enabled = state.isWaveQueue,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        PlayerIcons.HeartOffOutline,
                                        contentDescription = "Дизлайк",
                                        tint = if (state.isWaveQueue) inactiveIcon else Color.White.copy(alpha = 0.24f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                val canPrevious = state.hasPreviousTrack || progress.positionMs > 0
                                IconButton(
                                    onClick = vm::playPrevious,
                                    enabled = canPrevious,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        PlayerIcons.SkipPreviousFilled,
                                        contentDescription = "Предыдущий трек",
                                        modifier = Modifier.size(28.dp),
                                        tint = Color.White.copy(alpha = if (canPrevious) 0.94f else 0.30f)
                                    )
                                }
                                FilledIconButton(
                                    onClick = vm::togglePlayPause,
                                    interactionSource = playInteraction,
                                    modifier = Modifier.size(70.dp).graphicsLayer {
                                        scaleX = playScale.value; scaleY = playScale.value
                                    },
                                    shape = RoundedCornerShape(24.dp),
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = PlayerAccent,
                                        contentColor = Color(0xFF141110)
                                    )
                                ) {
                                    if (state.isLoadingTrack) {
                                        CircularProgressIndicator(
                                            Modifier.size(26.dp),
                                            color = Color(0xFF141110),
                                            strokeWidth = 2.4.dp
                                        )
                                    } else {
                                        PlayerPlayPauseIcon(state.isPlaying, "Пауза/Пуск", Modifier.size(30.dp))
                                    }
                                }
                                val canNext = state.hasNextTrack
                                IconButton(
                                    onClick = vm::playNext,
                                    enabled = canNext,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        PlayerIcons.SkipNextFilled,
                                        contentDescription = "Следующий трек",
                                        modifier = Modifier.size(28.dp),
                                        tint = Color.White.copy(alpha = if (canNext) 0.94f else 0.30f)
                                    )
                                }
                                IconButton(
                                    onClick = { vm.toggleLike(track) },
                                    enabled = state.account != null,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    PlayerLikeIcon(
                                        liked = track.isLiked,
                                        description = "Мне нравится",
                                        modifier = Modifier.size(24.dp),
                                        inactiveTint = if (state.account != null) inactiveIcon else Color.White.copy(alpha = 0.24f),
                                        activeTint = PlayerAccent
                                    )
                                }
                            }

                            // Bottom row of 4 frosted pill capsules (active state via border + subtle tint, no dots).
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val repeatActive = state.repeatMode != Player.REPEAT_MODE_OFF
                                PlayerActionPill(
                                    active = repeatActive,
                                    contentDescription = "Повтор",
                                    stateDesc = when (state.repeatMode) {
                                        Player.REPEAT_MODE_ONE -> "Повтор одного трека"
                                        Player.REPEAT_MODE_ALL -> "Повтор очереди"
                                        else -> "Повтор выключен"
                                    },
                                    onClick = vm::cycleRepeat,
                                    modifier = Modifier.weight(1f)
                                ) { tint ->
                                    Icon(
                                        if (state.repeatMode == Player.REPEAT_MODE_ONE) PlayerIcons.RepeatOneOutline
                                        else PlayerIcons.RepeatOutline,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                PlayerActionPill(
                                    active = showLyrics,
                                    selectedState = showLyrics,
                                    contentDescription = "Текст песни",
                                    stateDesc = if (showLyrics) "Текст песни показан" else "Текст песни скрыт",
                                    onClick = { showLyrics = !showLyrics },
                                    modifier = Modifier.weight(1f)
                                ) { tint ->
                                    Icon(
                                        PlayerIcons.LyricsText,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                PlayerActionPill(
                                    active = state.shuffleEnabled,
                                    selectedState = state.shuffleEnabled,
                                    contentDescription = "Перемешать",
                                    stateDesc = if (state.shuffleEnabled) "Перемешивание включено" else "Перемешивание выключено",
                                    onClick = vm::toggleShuffle,
                                    modifier = Modifier.weight(1f)
                                ) { tint ->
                                    Icon(
                                        PlayerIcons.ShuffleOutline,
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                PlayerActionPill(
                                    active = downloaded,
                                    enabled = !downloading,
                                    contentDescription = if (downloaded) "Удалить офлайн" else "Скачать",
                                    stateDesc = if (downloading) "Загрузка…" else if (downloaded) "Скачано" else "Не скачано",
                                    onClick = { if (downloaded) vm.deleteOffline(track.id) else vm.downloadTrack(track) },
                                    modifier = Modifier.weight(1f)
                                ) { tint ->
                                    if (downloading) {
                                        CircularProgressIndicator(
                                            Modifier.size(18.dp).semantics { contentDescription = "Скачивание трека" },
                                            color = PlayerAccent,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            if (downloaded) PlayerIcons.DownloadCheckOutline else PlayerIcons.DownloadOutline,
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(beforePeekGap))

                            // Peek queue sheet anchored at the bottom edge with safe-area padding.
                            NextInQueuePeekCard(
                                nextTrack = nextTrack,
                                queueSize = state.currentQueue.size,
                                onOpenQueue = { showQueue = true }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQueue) {
        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            containerColor = Color(0xFF171314),
            contentColor = Color.White
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Очередь воспроизведения", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    "${(state.currentIndex + 1).coerceAtLeast(0)} из ${state.currentQueue.size}",
                    color = Color.White.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (state.currentQueue.isEmpty()) EmptyState("Очередь пуста", "Выберите трек в каталоге")
            else LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(state.currentQueue, key = { index, item -> "queue:${item.id}:$index" }) { index, item ->
                    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
                    var dragDistance by remember(index) { mutableFloatStateOf(0f) }
                    val isCurrent = index == state.currentIndex
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (isCurrent) PlayerAccent.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { vm.selectQueueItem(index) }
                            .padding(start = 4.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            PlayerIcons.DragBars,
                            contentDescription = "Удерживайте, чтобы переместить",
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(40.dp).padding(9.dp).pointerInput(index, state.currentQueue.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dragDistance = 0f },
                                    onDrag = { change, amount ->
                                        dragDistance += amount.y
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        val shift = (dragDistance / threshold).toInt()
                                        val target = (index + shift).coerceIn(state.currentQueue.indices)
                                        vm.moveQueueItem(index, target)
                                        dragDistance = 0f
                                    },
                                    onDragCancel = { dragDistance = 0f }
                                )
                            }
                        )
                        CoverArt(item.coverUrl, Modifier.size(40.dp), radius = 8, title = item.title, artists = item.artists, id = item.id)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(
                                item.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.8f),
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Text(
                                item.artists,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = Color.White.copy(alpha = 0.56f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        IconButton(onClick = { vm.removeQueueItem(index) }) {
                            Icon(
                                PlayerIcons.CloseX,
                                contentDescription = "Убрать из очереди",
                                tint = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerActionPill(
    active: Boolean,
    contentDescription: String,
    stateDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selectedState: Boolean? = null,
    icon: @Composable (Color) -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (active) PlayerAccent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.07f),
        animationSpec = tween(180),
        label = "pill-bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) PlayerAccent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.04f),
        animationSpec = tween(180),
        label = "pill-border"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.35f)
            active -> Color.White
            else -> Color.White.copy(alpha = 0.68f)
        },
        animationSpec = tween(180),
        label = "pill-icon"
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(if (active) 1.25.dp else 0.75.dp, borderColor),
        modifier = modifier
            .height(44.dp)
            .semantics {
                this.contentDescription = contentDescription
                this.stateDescription = stateDesc
                if (selectedState != null) selected = selectedState
            }
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            icon(iconTint)
        }
    }
}

@Composable
private fun NextInQueuePeekCard(
    nextTrack: Track?,
    queueSize: Int,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.075f))
            .border(
                width = 0.75.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.12f), Color.Transparent)
                ),
                shape = shape
            )
            .playerSwipes(
                key = nextTrack?.id ?: "queue-peek",
                onUp = onOpenQueue,
                hapticFeedback = false
            )
            .clickable(onClick = onOpenQueue)
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)
            .testTag("queue-peek-card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .size(width = 32.dp, height = 3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.24f))
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (nextTrack != null) {
                    CoverArt(
                        url = nextTrack.coverUrl,
                        modifier = Modifier.size(36.dp),
                        radius = 8,
                        title = nextTrack.title,
                        artists = nextTrack.artists,
                        id = nextTrack.id
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Далее в очереди",
                            color = Color.White.copy(alpha = 0.54f),
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                        Text(
                            text = "${nextTrack.title} · ${nextTrack.artists}",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = if (queueSize > 0) "Очередь · ${trackCount(queueSize)}" else "Очередь воспроизведения",
                        modifier = Modifier.weight(1f),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                Icon(
                    PlayerIcons.ChevronUp,
                    contentDescription = "Открыть очередь",
                    tint = Color.White.copy(alpha = 0.58f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FullscreenLyricsMiniPlayer(
    track: Track,
    progressFraction: Float,
    isPlaying: Boolean,
    isLoading: Boolean,
    canLike: Boolean,
    onExpand: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.55f), spotColor = Color.Black.copy(alpha = 0.55f))
            .clip(shape)
            .background(Color(0xFF151112).copy(alpha = 0.92f))
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onExpand)
            .testTag("lyrics-mini-player")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverArt(
                url = track.coverUrl,
                modifier = Modifier.size(44.dp),
                radius = 10,
                title = track.title,
                artists = track.artists,
                id = track.id
            )
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 400)
                )
                Text(
                    text = track.artists,
                    color = Color.White.copy(alpha = 0.64f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (canLike) {
                IconButton(onClick = onToggleLike, modifier = Modifier.size(40.dp)) {
                    PlayerLikeIcon(
                        liked = track.isLiked,
                        description = "Мне нравится",
                        modifier = Modifier.size(21.dp),
                        inactiveTint = Color.White.copy(alpha = 0.72f),
                        activeTint = PlayerAccent
                    )
                }
            }
            IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(42.dp)) {
                if (isLoading) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    PlayerPlayPauseIcon(
                        isPlaying = isPlaying,
                        description = "Пауза/Пуск",
                        modifier = Modifier.size(24.dp),
                        tint = Color.White
                    )
                }
            }
        }
        // Ultra-thin 2px progress bar along the bottom edge of the floating mini-player.
        Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp)) {
            val fraction = progressFraction.coerceIn(0f, 1f)
            drawRect(Color.White.copy(alpha = 0.14f))
            drawRect(PlayerAccent, size = androidx.compose.ui.geometry.Size(size.width * fraction, size.height))
        }
    }
}

@Composable
internal fun LyricsDialog(state: MainUiState, track: Track, onRetry: () -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(track.id, track.originalYandexTrackId) { onRetry() }
    val trackId = (track.originalYandexTrackId ?: track.id).takeIf { it.isNotBlank() && it.all(Char::isDigit) }
    val pending = state.lyricsTrackId != trackId
    AlertDialog(onDismissRequest = onDismiss,
        title = { Column {
            Text("Текст трека")
            Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        } },
        text = { LyricsContent(state, pending, onRetry) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } })
}

@Composable
private fun LyricsContent(state: MainUiState, pending: Boolean, onRetry: () -> Unit) {
    when {
        pending || state.lyricsLoading -> Column(Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            Text("Загружаем текст…")
        }
        state.lyricsText != null -> Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            Text(plainLyrics(state.lyricsText), style = MaterialTheme.typography.bodyMedium)
        }
        state.lyricsError != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(state.lyricsError)
            TextButton(onClick = onRetry) { Text("Повторить") }
        }
        else -> Text(state.lyricsUnavailable ?: "Текст для этой записи не найден")
    }
}

private fun plainLyrics(value: String): String = formatPlainLyrics(value)

@Composable
private fun PlayerPlayPauseIcon(
    isPlaying: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    AnimatedContent(targetState = isPlaying, transitionSpec = {
        (fadeIn(tween(120)) + scaleIn(initialScale = 0.84f)) togetherWith
            (fadeOut(tween(80)) + scaleOut(targetScale = 0.84f))
    }, label = "play-pause") { playing ->
        Icon(
            if (playing) PlayerIcons.PauseFilled else PlayerIcons.PlayFilled,
            contentDescription = description,
            modifier = modifier,
            tint = tint
        )
    }
}

@Composable
private fun PlayerLikeIcon(
    liked: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    inactiveTint: Color = Muted,
    activeTint: Color = Accent
) {
    val tint by animateColorAsState(if (liked) activeTint else inactiveTint, tween(180), label = "like tint")
    val scale by animateFloatAsState(if (liked) 1.12f else 1f, tween(180), label = "like scale")
    AnimatedContent(targetState = liked, transitionSpec = {
        (fadeIn(tween(100)) + scaleIn(initialScale = 0.8f)) togetherWith
            (fadeOut(tween(80)) + scaleOut(targetScale = 0.8f))
    }, label = "favorite") { isLiked ->
        Icon(
            if (isLiked) PlayerIcons.HeartFilled else PlayerIcons.HeartOutline,
            contentDescription = description,
            modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
            tint = tint
        )
    }
}

private val CoverSwatches = listOf(
    Color(0xFF2B211D) to Color(0xFFE2906D),
    Color(0xFF222823) to Color(0xFF9FC0A4),
    Color(0xFF25232B) to Color(0xFFB5ADD4),
    Color(0xFF2B261D) to Color(0xFFDEC085),
    Color(0xFF1F2729) to Color(0xFF8BC0CC),
    Color(0xFF2A2024) to Color(0xFFD49AA8),
    Color(0xFF252522) to Color(0xFFC2BFA8),
    Color(0xFF242228) to Color(0xFFC4A8D4)
)

private fun coverMonogram(title: String, artists: String): String {
    val source = (artists.ifBlank { title }).trim()
    val words = source.split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
    return when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase()
        words.size == 1 && words[0].length >= 2 -> words[0].take(2).uppercase()
        else -> "♫"
    }
}

@Composable
private fun FullPlayerVinylDisc(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                rotation.animateTo(
                    targetValue = rotation.value + 360f,
                    animationSpec = tween(durationMillis = 16000, easing = LinearEasing)
                )
            }
        }
    }
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(CardDark),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxSize(0.84f)
                .graphicsLayer { rotationZ = rotation.value % 360f }
                .clip(CircleShape)
                .background(Color(0xFF1A1B1E))
                .border(1.dp, Hairline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .fillMaxSize(0.76f)
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .fillMaxSize(0.58f)
                        .clip(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.06f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .fillMaxSize(0.42f)
                            .clip(CircleShape)
                            .background(Color(0xFFB84222))
                            .border(3.dp, Color(0xFFF5F2EB), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF121213))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverArt(
    url: String?,
    modifier: Modifier,
    radius: Int = 8,
    title: String = "",
    artists: String = "",
    id: String = ""
) {
    var loading by remember(url) { mutableStateOf(!url.isNullOrBlank()) }
    val shape = RoundedCornerShape(radius.dp)
    if (!url.isNullOrBlank()) {
        Box(modifier.clip(shape).background(RaisedDark), contentAlignment = Alignment.Center) {
            Icon(PlayerIcons.MusicNoteOutline, null, tint = Muted, modifier = Modifier.size(22.dp))
            if (loading) ShimmerBlock(Modifier.fillMaxSize())
            AsyncImage(model = url, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                onLoading = { loading = true }, onSuccess = { loading = false }, onError = { loading = false })
        }
    } else if (title.isNotBlank() || artists.isNotBlank()) {
        val (bg, fg) = CoverSwatches[abs((id.ifBlank { title }).hashCode()) % CoverSwatches.size]
        Box(modifier.clip(shape).background(bg).border(1.dp, Hairline, shape), contentAlignment = Alignment.Center) {
            Text(
                text = coverMonogram(title, artists),
                color = fg,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    } else {
        Box(modifier.clip(shape).background(RaisedDark), contentAlignment = Alignment.Center) {
            Icon(PlayerIcons.MusicNoteOutline, null, tint = Muted, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun SortChipLabel(label: String) {
    val style = MaterialTheme.typography.labelLarge
    val measured = androidx.compose.ui.text.rememberTextMeasurer().measure(label, style, softWrap = false)
    // Give the label its full measured width plus room for fractional glyph advances.
    val width = with(LocalDensity.current) { measured.size.width.toDp() + 8.dp }
    val height = with(LocalDensity.current) { measured.size.height.toDp() + 2.dp }
    Text(label, modifier = Modifier.requiredWidth(width).heightIn(min = height), style = style, maxLines = 1, softWrap = false)
}

@Composable
internal fun WaveMoodChips(
    settings: WaveSettings,
    enabled: Boolean,
    onSettingsChange: (WaveSettings) -> Unit
) {
    val palette = LocalMusicPalette.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        listOf("all" to "Любой", "active" to "Бодрое", "calm" to "Спокойное").forEach { (value, label) ->
            val selected = settings.moodEnergy == value
            AppPillChip(
                selected = selected,
                onClick = { onSettingsChange(settings.copy(moodEnergy = value)) },
                enabled = enabled,
                label = {
                    if (selected) {
                        Box(
                            Modifier.padding(end = 6.dp).size(6.dp).clip(CircleShape)
                                .background(palette.accent)
                        )
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.testTag("wave-mood-$value")
            )
        }
    }
}

@Composable
private fun WaveSettingsControls(state: MainUiState, vm: PlayerViewModel) {
    val palette = LocalMusicPalette.current
    val s = state.pendingWaveSettings ?: state.waveStation.settings
    val groups = listOf(
        "Характер" to listOf("default", "favorite", "discover", "popular"),
        "Настроение" to listOf("all", "active", "fun", "calm", "sad"),
        "Язык" to listOf("any", "russian", "not-russian", "without-words")
    )
    val labels = listOf(
        listOf("Любой", "Любимое", "Открытия", "Популярное"),
        listOf("Любое", "Бодрое", "Весёлое", "Спокойное", "Грустное"),
        listOf("Любой", "Русский", "Иностранный", "Без слов")
    )
    val defaults = listOf("default", "all", "any")
    Row(
        Modifier.fillMaxWidth()
            .horizontalEdgeFade()
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        groups.forEachIndexed { index, (title, values) ->
            var expanded by remember { mutableStateOf(false) }
            Box {
                val selected = when (index) { 0 -> s.diversity; 1 -> s.moodEnergy; else -> s.language }
                val isCustomized = selected != defaults[index]
                val selectedLabel = labels[index][values.indexOf(selected).coerceAtLeast(0)]
                Surface(
                    onClick = { expanded = true },
                    enabled = !state.settings.offlineMode,
                    shape = CircleShape,
                    color = if (isCustomized) palette.accent.copy(alpha = 0.16f) else palette.glass
                ) {
                    Text(
                        text = androidx.compose.ui.text.buildAnnotatedString {
                            append("$title: ")
                            pushStyle(androidx.compose.ui.text.SpanStyle(color = if (isCustomized) palette.accent else palette.text.copy(alpha = 0.88f), fontWeight = FontWeight.Medium))
                            append(selectedLabel)
                            pop()
                        },
                        color = palette.muted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    values.forEachIndexed { n, value ->
                        DropdownMenuItem(text = { Text(labels[index][n]) }, onClick = {
                            expanded = false
                            vm.updateWaveSettings(when (index) {
                                0 -> s.copy(diversity = value)
                                1 -> s.copy(moodEnergy = value)
                                else -> s.copy(language = value)
                            })
                        })
                    }
                }
            }
        }
        Surface(
            onClick = { vm.updateWaveSettings(WaveSettings()) },
            enabled = !state.settings.offlineMode,
            shape = CircleShape,
            color = Color.Transparent
        ) {
            Text(
                "Сбросить",
                color = palette.muted,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            )
        }
    }
}

/** Animate only a route change; playback progress never restarts the transition.
 * Layer reads keep animation frames out of screen composition and measurement.
 */
@Composable
private fun Modifier.screenEntrance(route: String): Modifier {
    val entrance = remember { Animatable(1f) }
    LaunchedEffect(route) {
        entrance.snapTo(0f)
        entrance.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        alpha = entrance.value
        translationY = (1f - entrance.value) * 12.dp.toPx()
    }
}
