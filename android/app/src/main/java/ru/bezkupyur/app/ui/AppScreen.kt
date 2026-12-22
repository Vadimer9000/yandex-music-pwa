package ru.bezkupyur.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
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

    val backgroundColor = BgDark
    val headerTint = when {
        state.selectedArtist != null -> rememberArtworkColor(state.selectedArtist.coverUrl)
        state.selectedAlbum != null -> rememberArtworkColor(state.selectedAlbum.coverUrl)
        state.activeTab == AppTab.MY -> rememberArtworkColor(state.selectedPlaylist?.coverUrl)
        else -> artworkColor.value
    }
    val safeHeaderTint = artworkTintForSurface(headerTint, backgroundColor)
    val atmosphereHeight = with(LocalDensity.current) { 360.dp.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize().background(backgroundColor).drawBehind {
        if (!settingsOpen) {
            drawRect(Brush.verticalGradient(
                listOf(safeHeaderTint.copy(alpha = 0.19f), Color.Transparent),
                endY = atmosphereHeight))
        }
    }) {
        val fullHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
        Scaffold(containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground, snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Surface(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = CardDark,
                    contentColor = Ink,
                    border = BorderStroke(1.dp, Hairline),
                    shadowElevation = 12.dp
                ) {
                    Snackbar(data, shape = RoundedCornerShape(16.dp), containerColor = Color.Transparent,
                        contentColor = Ink, actionColor = Accent, dismissActionContentColor = Muted)
                }
            }
        }, topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding()
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (!settingsOpen && state.selectedAlbum != null) IconButton(onClick = vm::closeAlbum) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                } else if (!settingsOpen && state.selectedArtist != null) IconButton(onClick = backFromArtist) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, if (artistTracksOpen) "Назад к артисту" else "Назад к результатам поиска")
                } else if (state.activeTab == AppTab.OFFLINE) IconButton(onClick = { vm.selectTab(AppTab.MY) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад к медиатеке")
                }
                Text(if (settingsOpen) "Настройки" else if (state.selectedAlbum != null) "Альбом" else if (state.selectedArtist != null) { if (artistTracksOpen) "Все треки" else "Артист" } else state.activeTab.title, style = MaterialTheme.typography.headlineLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).testTag("screen-title").semantics { heading() })
                if (!settingsOpen && (state.activeTab == AppTab.UNCENSORED ||
                        (state.activeTab == AppTab.WAVE && state.account == null))) IconButton(onClick = vm::refreshCatalog, enabled = !state.isRefreshingCatalog) {
                    if (state.isRefreshingCatalog) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.Refresh, "Обновить каталог", tint = Muted)
                }
                if (!settingsOpen && state.activeTab == AppTab.OFFLINE) IconButton(onClick = { storageManager = true }) {
                    Icon(Icons.Default.Storage, "Управление хранилищем", tint = Muted)
                }
                if (settingsOpen) IconButton(onClick = { settingsOpen = false }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Muted)
                } else IconButton(onClick = { settingsOpen = true }) {
                    Icon(Icons.Default.Settings, "Настройки", tint = Muted)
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
                        AppTab.MY -> Collection(state, vm)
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
private fun SettingsScreen(state: MainUiState, vm: PlayerViewModel, onClearCache: () -> Unit, onOpenAccount: () -> Unit, onOpenCatalog: () -> Unit) {
    val context = LocalContext.current
    val cacheLimits = AppSettings.cacheLimitsMb
    val cacheIndex = cacheLimits.indexOf(state.settings.cacheLimitMb).coerceAtLeast(0)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "theme") {
            SettingsCard {
                Text("Оформление", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ThemeMode.SYSTEM to "Системная", ThemeMode.LIGHT to "Светлая", ThemeMode.DARK to "Тёмная").forEach { (mode, label) ->
                        val selected = state.settings.themeMode == mode
                        Surface(
                            onClick = { vm.updateSettings(state.settings.copy(themeMode = mode)) },
                            modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else Hairline)
                        ) {
                            Column(Modifier.padding(horizontal = 4.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center) {
                                Text(if (selected) "✓" else "○", color = if (selected) MaterialTheme.colorScheme.primary else Muted)
                                Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        item(key = "offline") {
            SettingsCard {
                Text("Офлайн и кэш", style = MaterialTheme.typography.titleMedium)
                SettingsSwitchRow("Офлайн-режим", state.settings.offlineMode) {
                    vm.updateSettings(state.settings.copy(offlineMode = it))
                }
                SettingsSwitchRow("Скачивать понравившиеся треки", state.settings.autoDownload) {
                    vm.updateSettings(state.settings.copy(autoDownload = it))
                }
                Text("Сохранять треки офлайн при лайке и синхронизации «Мне нравится». После снятия лайка скачанный трек остаётся в кэше до очистки.",
                    color = Muted, style = MaterialTheme.typography.bodySmall)
                Text("Лимит кэша · ${formatCacheLimitMb(state.settings.cacheLimitMb)}", color = Muted,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                Slider(
                    value = cacheIndex.toFloat(),
                    onValueChange = { value -> vm.updateSettings(state.settings.copy(cacheLimitMb = cacheLimits[value.toInt().coerceIn(cacheLimits.indices)])) },
                    valueRange = 0f..(cacheLimits.lastIndex.toFloat()), steps = cacheLimits.size - 2
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("500 МБ", color = Muted, style = MaterialTheme.typography.labelSmall)
                    Text("Без ограничений", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onClearCache, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Default.DeleteSweep, null)
                    Text("Очистить память (${formatMegabytes(state.offlineBytes)})", Modifier.padding(start = 8.dp))
                }
            }
        }
        item(key = "sound") {
            SettingsCard {
                Text("Звук", style = MaterialTheme.typography.titleMedium)
                var qualityMenu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().clickable { qualityMenu = true }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Качество звука")
                        Text(qualityTitle(state.settings.audioQuality), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Default.ExpandMore, "Выбрать качество", tint = Muted)
                    DropdownMenu(expanded = qualityMenu, onDismissRequest = { qualityMenu = false }) {
                        AudioQuality.values().forEach { quality ->
                            DropdownMenuItem(text = { Text(qualityTitle(quality)) }, onClick = {
                                vm.updateSettings(state.settings.copy(audioQuality = quality)); qualityMenu = false
                            })
                        }
                    }
                }
                SettingsActionRow("Эквалайзер", "Открыть системный эквалайзер") {
                    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    }
                    try { context.startActivity(intent) }
                    catch (_: ActivityNotFoundException) { Toast.makeText(context, "Эквалайзер не найден", Toast.LENGTH_SHORT).show() }
                }
                SettingsSwitchRow(
                    title = "Автозапуск Bluetooth",
                    checked = state.settings.autoPlayBluetooth,
                    subtitle = "Возобновлять последний трек при подключении наушников"
                ) {
                    vm.updateSettings(state.settings.copy(autoPlayBluetooth = it))
                }
                SettingsSwitchRow("Встряхивание для Волны", state.settings.shakeForWave) {
                    vm.updateSettings(state.settings.copy(shakeForWave = it))
                }
                SettingsSwitchRow("Показать список «Моя волна»", state.settings.showMyWaveList) {
                    vm.updateSettings(state.settings.copy(showMyWaveList = it))
                }
            }
        }
        item(key = "uncensored") {
            SettingsCard {
                Text("Без купюр", style = MaterialTheme.typography.titleMedium)
                SettingsSwitchRow("Показывать вкладку «Без купюр»", state.settings.showUncensoredTab) {
                    vm.updateSettings(state.settings.copy(showUncensoredTab = it))
                }
                SettingsActionRow("Открыть каталог", "Все записи «Без купюр»", onOpenCatalog)
                SettingsSwitchRow("Автозамена треков", state.settings.autoReplaceUncensored) {
                    vm.updateSettings(state.settings.copy(autoReplaceUncensored = it))
                }
                SettingsActionRow("Обновить базы каталога", "${state.uncensoredSourceCount} источников") { vm.refreshCatalog() }
            }
        }
        item(key = "account") {
            SettingsCard {
                Text("Аккаунт Яндекс ID", style = MaterialTheme.typography.titleMedium)
                SettingsActionRow(
                    state.account?.displayName ?: "Войти в Яндекс ID",
                    state.account?.login?.takeIf(String::isNotBlank) ?: "Синхронизация и персональная Волна"
                ) { onOpenAccount() }
                val appVersion = remember(context) {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull().orEmpty().ifBlank { "2.2.2" }
                }
                Text("Версия $appVersion", Modifier.fillMaxWidth().padding(top = 8.dp), color = Muted,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = CardDark, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Hairline)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Default.ChevronRight, null, tint = Muted)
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
    val tracks = if (state.account != null) state.waveTracks else state.catalogTracks
    val loading = if (state.account != null) state.isLoadingWave else state.isRefreshingCatalog
    val listHidden = state.account != null && !state.settings.showMyWaveList
    val header: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = 16.dp)) {
            WaveArtworkCard(artworkColor, expanded = listHidden,
                isPlaying = state.isPlaying && backgroundVisible) {
                Column(Modifier.fillMaxWidth()
                    .heightIn(min = if (listHidden) 380.dp else 0.dp)
                    .padding(horizontal = 20.dp, vertical = if (listHidden) 28.dp else 20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (state.account == null) "Музыка без пауз" else "В вашем ритме",
                                style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(if (state.account == null) "Войдите, чтобы открыть персональную волну" else "Персональная подборка Яндекс Музыки",
                                color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        val heroTrack = state.currentTrack ?: tracks.firstOrNull()
                        CoverArt(
                            heroTrack?.coverUrl,
                            Modifier.size(56.dp),
                            radius = 12,
                            title = heroTrack?.title.orEmpty(),
                            artists = heroTrack?.artists.orEmpty(),
                            id = heroTrack?.id.orEmpty()
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    ArtworkWaveVisualizer(artworkColor, active = state.isPlaying)
                    if (state.account != null) {
                        Text(state.waveStation.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (state.waveStation.id != "user:onyourwave") TextButton(onClick = { vm.startWave() }) { Text("Вернуться к Моей волне") }
                        WaveMoodChips(
                            settings = state.pendingWaveSettings ?: state.waveStation.settings,
                            enabled = !state.settings.offlineMode,
                            onSettingsChange = vm::updateWaveSettings
                        )
                        WaveSettingsControls(state, vm)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (state.account == null) {
                        Text("Войдите в Яндекс ID для персональных рекомендаций, избранного и плейлистов. Каталог открытых версий доступен сразу.",
                            Modifier.fillMaxWidth(), color = Muted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { vm.openAuthDialog(true) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text("Войти в Яндекс ID")
                            }
                            if (state.settings.showUncensoredTab) {
                                TextButton(onClick = { vm.selectTab(AppTab.UNCENSORED) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("Каталог")
                                }
                            }
                        }
                    } else {
                        Button(onClick = {
                            if (state.waveTracks.isEmpty()) vm.loadWave() else vm.playQueue(state.waveTracks, 0)
                        }, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 20.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !state.isLoadingWave) {
                            Icon(Icons.Default.PlayArrow, null, Modifier.size(24.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (state.waveTracks.isEmpty()) "Моя волна" else "Слушать волну")
                        }
                    }
                }
            }
            if (state.settings.showUncensoredTab) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp))
                    .clickable { vm.selectTab(AppTab.UNCENSORED) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, null, tint = Ink)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text("Без купюр", style = MaterialTheme.typography.titleMedium)
                        Text("${trackCount(state.uncensoredCount)} · ${databaseCount(state.uncensoredSourceCount)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Default.ChevronRight, "Открыть каталог", tint = Muted)
                }
            }
            if (!listHidden) Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (state.account == null) "Из каталога" else "Сейчас в волне", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (state.account != null) IconButton(onClick = vm::refreshWave, enabled = !state.isLoadingWave) {
                    if (state.isLoadingWave) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.Refresh, "Обновить волну", tint = Muted)
                }
            }
            if (state.account != null && state.waveError != null) {
                Text(state.waveError, color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = vm::refreshWave, enabled = !state.isLoadingWave) { Text("Повторить") }
            }
        }
    }
    if (listHidden) {
        // The parent reserves space for the mini-player. Center in the remaining viewport,
        // but allow scrolling when controls exceed the height (small screens / large fonts).
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewportHeight = maxHeight
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(Modifier.fillMaxWidth().heightIn(min = viewportHeight).padding(vertical = 24.dp),
                    verticalArrangement = Arrangement.Center) {
                    header()
                }
            }
        }
    } else {
        TrackList(tracks, state, vm, loading = loading,
            empty = if (state.account != null) "Волна пока пуста. Попробуйте обновить её"
                else "Каталог обновляется. Попробуйте позже", header = header)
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

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = query,
                onValueChange = if (catalog) vm::filterCatalog else { value ->
                    vm.search(value)
                },
                modifier = Modifier.weight(1f),
                placeholder = { Text(if (catalog) "Искать по названию или артисту" else "Трек, исполнитель или ссылка", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(12.dp),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            if (catalog) vm.filterCatalog("") else vm.search("")
                        }) {
                            Icon(Icons.Default.Close, "Очистить поиск")
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CardDark, focusedContainerColor = CardDark,
                    unfocusedBorderColor = Hairline, focusedBorderColor = Muted))
            if (!catalog) IconButton(onClick = {
                val text = clipboard.getText()?.text?.trim().orEmpty()
                if (text.isNotBlank()) {
                    if (text !in recent) recent = (listOf(text) + recent).take(8)
                    vm.search(text)
                }
            }, enabled = clipboard.getText()?.text?.isNotBlank() == true) {
                Icon(Icons.Default.ContentPaste, "Вставить ссылку из буфера", tint = Muted)
            }
        }

        if (!catalog && query.isNotBlank()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                searchSections.forEachIndexed { index, label ->
                    val count = when (index) {
                        1 -> state.searchTotals[SearchSection.TRACKS] ?: state.searchResults.size
                        2 -> state.searchTotals[SearchSection.ARTISTS] ?: state.searchArtists.size
                        3 -> state.searchTotals[SearchSection.ALBUMS] ?: state.searchAlbums.size
                        else -> null
                    }
                    FilterChip(selected = selectedSearchSection == index,
                        onClick = { selectedSearchSection = index },
                        modifier = Modifier.testTag("search-tab-$index"),
                        label = { Text(if (count == null || index == 0) label else "$label · $count") })
                }
            }
        }

        if (catalog) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${trackCount(catalogRows.size)} · ${databaseCount(state.uncensoredSourceCount)}",
                        color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { if (catalogRows.isNotEmpty()) vm.playQueue(catalogRows.shuffled(), 0) }, enabled = catalogRows.isNotEmpty()) {
                    Icon(Icons.Default.Shuffle, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Перемешать")
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedSource.isBlank(), onClick = { selectedSource = "" }, label = { Text("Все базы") })
                sources.forEach { source -> FilterChip(selected = selectedSource == source, onClick = { selectedSource = source }, label = { Text(source) }) }
                FilterChip(selected = downloadedOnly, onClick = { downloadedOnly = !downloadedOnly }, label = { Text("Скачанные") })
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = sortMode == 0, onClick = { sortMode = 0 }, label = { SortChipLabel("По дате добавления") })
                FilterChip(selected = sortMode == 1, onClick = { sortMode = 1 }, label = { SortChipLabel("А–Я") })
                FilterChip(selected = sortMode == 2, onClick = { sortMode = 2 }, label = { SortChipLabel("По исполнителю") })
            }
            TrackList(catalogRows, state, vm, loading = state.isRefreshingCatalog && state.uncensoredList.isEmpty(),
                empty = if (state.isRefreshingCatalog) "Каталог обновляется" else "По этим фильтрам треков нет")
        } else if (query.isBlank()) {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (recent.isNotEmpty()) {
                    item(key = "recent-title") {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Недавние запросы", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { recent = emptyList() }) { Text("Очистить") }
                        }
                    }
                    item(key = "recent-chips") {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            recent.forEach { value -> AssistChip(onClick = { vm.search(value) }, label = { Text(value, maxLines = 1) }) }
                        }
                    }
                }
                if (state.settings.showUncensoredTab) {
                    item(key = "catalog-title") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Каталог «Без купюр»", style = MaterialTheme.typography.titleMedium)
                                Text("Доступно без входа в аккаунт", color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { vm.selectTab(AppTab.UNCENSORED) }) { Text("Открыть") }
                        }
                    }
                }
                itemsIndexed(state.catalogTracks.take(16), key = { _, track -> track.id }) { index, track ->
                    TrackRow(track, state, vm, onPlay = { vm.playQueue(state.catalogTracks.take(16), index) })
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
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
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (artist.coverUrl != null) {
            AsyncImage(model = artist.coverUrl, contentDescription = "Фото: ${artist.ref.name}",
                modifier = Modifier.size(48.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Default.Person, null, tint = Muted,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(CardDark).padding(10.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(artist.ref.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge)
            Text("Артист", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ArtistTracksScreen(state: MainUiState, vm: PlayerViewModel) {
    val artist = state.selectedArtist ?: return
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
        contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "artist-tracks-controls") {
            Column(Modifier.testTag("artist-full-tracks")) {
                SectionTitle("Все треки")
                Text(artist.ref.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
                OutlinedTextField(value = trackQuery, onValueChange = {
                    trackQuery = it
                    scope.launch { listState.scrollToItem(0) }
                }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    label = { Text("Найти трек") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (trackQuery.isNotEmpty()) IconButton(onClick = {
                            trackQuery = ""
                            scope.launch { listState.scrollToItem(0) }
                        }) { Icon(Icons.Default.Close, "Очистить поиск треков") }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("artist-track-search"))
                if (state.artistTracksHasMore) Text("Поиск и сортировка по загруженным трекам",
                    style = MaterialTheme.typography.bodySmall, color = Muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    TextButton(onClick = { sortExpanded = true }, modifier = Modifier.testTag("artist-track-sort")) {
                        Icon(Icons.Default.Sort, null)
                        Spacer(Modifier.width(6.dp))
                        Text(trackSortLabels[trackSort])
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
    LazyColumn(modifier = Modifier.fillMaxSize().testTag("artist-screen"),
        contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "artist-header") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                var failed by remember(artist.coverUrl) { mutableStateOf(false) }
                Box(Modifier.size(156.dp).clip(CircleShape).background(CardDark), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, null, Modifier.size(64.dp), tint = Muted)
                    if (!failed && artist.coverUrl != null) AsyncImage(model = artist.coverUrl,
                        contentDescription = "Фото: ${artist.ref.name}", contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(), onError = { failed = true })
                }
                Text(artist.ref.name, style = MaterialTheme.typography.headlineLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 16.dp).semantics { heading() })
                Text("Артист", color = Muted, modifier = Modifier.padding(top = 4.dp))
                if (artist.genres.isNotEmpty()) Text(artist.genres.take(3).joinToString(" · "), color = Muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                artist.likesCount?.let { Text("${it} отметок нравится", color = Muted, style = MaterialTheme.typography.bodySmall) }
                ArtistWaveform(Modifier.padding(top = 14.dp).testTag("artist-waveform"))
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { vm.playArtistTracks() }, enabled = state.artistTracks.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("artist-listen")) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Слушать", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(onClick = { vm.startArtistWave(artist.ref) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp), modifier = Modifier.weight(1f)
                        .heightIn(min = 48.dp).testTag("artist-wave")) {
                        Icon(Icons.Default.GraphicEq, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Волна", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = vm::toggleArtistLike, modifier = Modifier.testTag("artist-like")) {
                        Icon(if (artist.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (artist.isLiked) "Убрать из любимых артистов" else "Добавить в любимые артисты",
                            tint = if (artist.isLiked) MaterialTheme.colorScheme.primary else Muted)
                    }
                }
                artist.description?.takeIf(String::isNotBlank)?.let { description ->
                    Text(description, maxLines = if (descriptionExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                            .animateContentSize(tween(240)).testTag("artist-description"))
                    TextButton(onClick = { descriptionExpanded = !descriptionExpanded }, modifier = Modifier.align(Alignment.Start)) {
                        Text(if (descriptionExpanded) "Свернуть" else "Читать полностью")
                    }
                }
            }
        }
        newestFirstReleases.firstOrNull()?.let { newest ->
            item(key = "artist-new-release") {
                Column(Modifier.testTag("artist-new-release")) {
                    SectionTitle("Новый релиз")
                    SearchAlbumRow(newest) { vm.openAlbum(newest) }
                }
            }
        }
        item(key = "popular-title") {
            Column(Modifier.testTag("artist-popular")) {
                Row(Modifier.fillMaxWidth().clickable(onClick = onOpenTracks)
                    .padding(horizontal = 16.dp, vertical = 12.dp).testTag("artist-open-tracks"),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Популярные", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).semantics { heading() })
                    Icon(Icons.Default.ChevronRight, contentDescription = "Все треки артиста")
                }
                if (state.artistTracks.isNotEmpty()) Text(
                    if (state.artistSourceRanked) "По популярности в каталоге" else "По прослушиваниям в приложении",
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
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
            item(key = "artist-familiar-title") { SectionTitle("Знакомое вам") }
            itemsIndexed(familiarTracks, key = { _, track -> "artist-familiar:${track.id}" }) { _, track ->
                TrackRow(track, state, vm, onPlay = { vm.playQueue(familiarTracks, familiarTracks.indexOf(track)) })
            }
        }

        item(key = "artist-releases-heading") {
            Column(Modifier.testTag("artist-releases")) {
                SectionTitle("Релизы")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Все", "Альбомы", "Синглы", "Сборники").forEachIndexed { index, title ->
                        FilterChip(selected = releaseFilter == index, onClick = { releaseFilter = index },
                            label = { Text(title) }, modifier = Modifier.testTag("artist-release-filter:$index"))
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
                Column(Modifier.testTag("artist-similar-artists")) {
                    SectionTitle("Похожие исполнители")
                    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.artistSimilar, key = { "similar:${it.ref.id}" }) { similar ->
                            Column(Modifier.width(112.dp).clickable { vm.openArtist(similar) }.padding(bottom = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(88.dp).clip(CircleShape).background(CardDark), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Person, null, tint = Muted)
                                    similar.coverUrl?.let { AsyncImage(it, "Фото: ${similar.ref.name}",
                                        Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                }
                                Text(similar.ref.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall)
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
    val heights = listOf(10, 18, 25, 14, 30, 20, 12, 27, 16, 32, 18, 24, 11, 28, 16, 22, 9)
    Row(modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        heights.forEachIndexed { index, height ->
            Box(Modifier.padding(horizontal = 2.dp).width(3.dp).height(height.dp)
                .clip(RoundedCornerShape(2.dp)).background(if (index % 3 == 0) MaterialTheme.colorScheme.primary else Muted))
        }
    }
}

@Composable
private fun SearchAlbumRow(album: SearchAlbum, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("album-card:${album.ref.id}")
        .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (album.coverUrl != null) {
            AsyncImage(model = album.coverUrl, contentDescription = "Обложка: ${album.ref.title}",
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Default.Album, null, tint = Muted,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(CardDark).padding(10.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(album.ref.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge)
            val artists = album.artists.joinToString(", ") { it.name }
            val details = listOfNotNull(artists.takeIf(String::isNotBlank), album.year?.toString(), album.type).joinToString(" · ")
            Text(details.ifBlank { "Альбом" }, color = Muted, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AlbumScreen(state: MainUiState, vm: PlayerViewModel) {
    val album = state.selectedAlbum ?: return
    val context = LocalContext.current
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
            // Header and search precede the tracks; each visible disc adds one heading.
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
    LazyColumn(Modifier.fillMaxSize().testTag("album-screen"), state = listState,
        contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "album-header") {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CoverArt(album.coverUrl, Modifier.size(240.dp))
                Text(album.ref.title, style = MaterialTheme.typography.headlineLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 16.dp).semantics { heading() })
                album.artists.forEach { artist ->
                    TextButton(onClick = { vm.openArtist(SearchArtist(artist)) },
                        modifier = Modifier.testTag("album-artist:${artist.id}")) {
                        Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(album.year?.toString() ?: "Год выпуска неизвестен", color = Muted,
                    modifier = Modifier.testTag("album-year"))
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { vm.playAlbumTracks() }, enabled = state.albumTracks.isNotEmpty(),
                        modifier = Modifier.weight(1f).testTag("album-play")) {
                        Text("Слушать альбом", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = vm::toggleAlbumLike,
                        enabled = !state.albumLoading && !state.albumLikeLoading && !state.settings.offlineMode,
                        modifier = Modifier.testTag("album-like")) {
                        Icon(if (album.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            if (album.isLiked) "Убрать из любимых альбомов" else "Добавить в любимые альбомы",
                            tint = if (album.isLiked) Accent else Muted)
                    }
                    IconButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "https://music.yandex.ru/album/${album.ref.id}")
                        }
                        runCatching { context.startActivity(Intent.createChooser(send, "Поделиться альбомом")) }
                    }, modifier = Modifier.testTag("album-share")) {
                        Icon(Icons.Default.Share, "Поделиться альбомом", tint = Muted)
                    }
                }
            }
        }
        item(key = "album-search") {
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                label = { Text("Найти трек в альбоме") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("album-track-search"))
        }
        if (state.albumLoading) item(key = "album-loading") { LoadingTracks() }
        state.albumError?.let { error ->
            item(key = "album-error") { SearchErrorRow(error) { vm.openAlbum(album) } }
        }
        // Track data stays in the flat API queue; volumes supply disc boundaries and numbering.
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
                    if (linked) Accent.copy(alpha = 0.12f) else Color.Transparent,
                    animationSpec = tween(350), label = "linked-track-highlight")
                TrackRow(track, state, vm, onPlay = { vm.playAlbumTracks(index) },
                    trackNumber = index - start + 1,
                    currentOverride = if (albumQueue) state.currentIndex == index else state.currentTrack?.id == track.id,
                    modifier = Modifier.testTag("album-track:$index")
                        .background(highlight, RoundedCornerShape(12.dp)))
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
private fun Collection(state: MainUiState, vm: PlayerViewModel) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var selectedArtist by rememberSaveable { mutableStateOf("") }
    val artistGroups = remember(state.likedTracks) { state.likedTracks.groupBy { it.artists.split(',').firstOrNull()?.trim().orEmpty() }.filterKeys(String::isNotBlank) }
    val sectionNames = listOf("Мне нравится", "Плейлисты", "Исполнители", "История", "Загрузки")
    Column(Modifier.fillMaxSize()) {
        AssistChip(onClick = { vm.selectTab(AppTab.OFFLINE) },
            modifier = Modifier.padding(horizontal = 16.dp).testTag("offline-chip"),
            leadingIcon = { Icon(Icons.Default.OfflinePin, null, Modifier.size(18.dp)) },
            label = { Text("Офлайн · ${formatBytes(state.offlineBytes)}", maxLines = 1, softWrap = false) })
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sectionNames.forEachIndexed { index, label ->
                FilterChip(selected = section == index, onClick = {
                    section = index
                    selectedArtist = ""
                    vm.openPlaylist(null)
                    if (index == 4) vm.selectTab(AppTab.OFFLINE)
                }, shape = RoundedCornerShape(50), label = { Text(label) })
            }
        }
        if (state.account == null) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AccountCircle, null, tint = Muted, modifier = Modifier.size(48.dp))
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("Яндекс ID не подключён", style = MaterialTheme.typography.titleMedium)
                        Text("Локальная медиатека доступна в загрузках", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Войдите, чтобы синхронизировать избранное и плейлисты.", color = Muted, modifier = Modifier.padding(vertical = 16.dp))
                Button(onClick = { vm.openAuthDialog(true) }) { Text("Войти через Яндекс ID") }
            }
        } else if (state.selectedPlaylist != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.openPlaylist(null) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад к коллекции") }
            }
            TrackList(state.playlistTracks, state, vm, loading = state.isLoadingLibrary,
                header = { CollectionHeader(state.selectedPlaylist.title, state.selectedPlaylist.coverUrl,
                    state.playlistTracks, state, vm) { vm.startPlaylistWave(state.selectedPlaylist) } })
        } else if (section == 1 && state.isLoadingLibrary) {
            LoadingTracks()
        } else if (section == 1) {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                if (state.playlists.isEmpty()) item(key = "empty", contentType = "empty") {
                    Text(if (state.isLoadingLibrary) "Загружаем плейлисты…" else "У вас пока нет плейлистов",
                        Modifier.padding(vertical = 16.dp), color = Muted)
                }
                items(state.playlists, key = { "${it.uid}:${it.kind}" }, contentType = { "playlist" }) { playlist ->
                    Row(Modifier.fillMaxWidth().clickable { vm.openPlaylist(playlist) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CoverArt(playlist.coverUrl, Modifier.size(56.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(playlist.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(trackCount(playlist.trackCount), color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = Muted)
                    }
                }
            }
        } else if (section == 2 && selectedArtist.isBlank()) {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                if (artistGroups.isEmpty()) item { EmptyState("Исполнителей пока нет", "Отметьте треки, чтобы собрать медиатеку") }
                items(artistGroups.toList(), key = { it.first }) { (artist, tracks) ->
                    Row(Modifier.fillMaxWidth().clickable { selectedArtist = artist }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CoverArt(tracks.firstOrNull()?.coverUrl, Modifier.size(52.dp), radius = 26)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(artist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Text(trackCount(tracks.size), color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = Muted)
                    }
                }
            }
        } else if (section == 3) {
            TrackList(state.historyTracks, state, vm, empty = "История появится после первого прослушивания")
        } else if (section == 2 && selectedArtist.isNotBlank()) {
            Column {
                TextButton(onClick = { selectedArtist = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null); Text("$selectedArtist") }
                val tracks = artistGroups[selectedArtist].orEmpty()
                TrackList(tracks, state, vm, empty = "Нет треков")
            }
        } else {
            TrackList(state.likedTracks, state, vm, loading = state.isLoadingLibrary,
                empty = "Здесь появятся треки с отметкой «Мне нравится»",
                header = { CollectionHeader("Мне нравится", state.likedTracks.firstOrNull()?.coverUrl,
                    state.likedTracks, state, vm, likedCollection = true) { vm.startPlaylistWave() } })
        }
    }
}

@Composable
private fun CollectionHeader(title: String, coverUrl: String?, tracks: List<Track>,
    state: MainUiState, vm: PlayerViewModel, likedCollection: Boolean = false, onWave: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (likedCollection) LikedCoverArt(Modifier.size(112.dp))
        else CoverArt(coverUrl, Modifier.size(112.dp), radius = 16)
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(trackCount(tracks.size), color = Muted, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.playQueue(tracks, 0) }, enabled = tracks.isNotEmpty()) {
                Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Text("Слушать")
            }
            OutlinedButton(onClick = { vm.downloadTracks(tracks) },
                enabled = tracks.any { track -> track.id !in state.downloadingIds &&
                    state.offlineTracks.none { it.id == track.id } }) {
                Icon(Icons.Default.CloudDownload, null, Modifier.size(18.dp)); Text("Скачать")
            }
        }
        OutlinedButton(onClick = onWave, enabled = tracks.isNotEmpty()) {
            Icon(Icons.Default.GraphicEq, null, Modifier.size(18.dp))
            Text("Моя волна по плейлисту", Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun LikedCoverArt(modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(
        listOf(Color(0xFFE85B83), Color(0xFF9B438A), Color(0xFF4B3A78)))),
        contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Favorite, contentDescription = null, tint = Color.White,
            modifier = Modifier.size(44.dp))
    }
}

@Composable
private fun TrackList(tracks: List<Track>, state: MainUiState, vm: PlayerViewModel,
    empty: String = "Здесь пока нет треков", loading: Boolean = false, onDelete: ((Track) -> Unit)? = null, header: (@Composable () -> Unit)? = null) {
    // Catalog/search results are unique by ID. Playlist occurrences may repeat and need occurrence keys.
    val keys = remember(tracks) {
        val seen = HashMap<String, Int>()
        tracks.map { track -> val n = seen.getOrDefault(track.id, 0); seen[track.id] = n + 1; "${track.id}:$n" }
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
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
    val context = LocalContext.current
    val rowShape = RoundedCornerShape(12.dp)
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

    Box(modifier.semantics { selected = current }.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp).clip(rowShape)
        .background(when {
            swipeDirection > 0 -> OfflineGreen.copy(alpha = 0.18f * swipeProgress)
            swipeDirection < 0 -> Accent.copy(alpha = 0.16f * swipeProgress)
            else -> Color.Transparent
        })) {
        Box(Modifier.matchParentSize()) {
            if (swipeDirection > 0) Row(Modifier.align(Alignment.CenterStart).padding(start = 16.dp).alpha(swipeProgress),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.QueueMusic, null, tint = OfflineGreen, modifier = Modifier.size(20.dp))
                Text("Следующим", Modifier.padding(start = 8.dp), color = OfflineGreen, style = MaterialTheme.typography.labelMedium)
            } else if (swipeDirection < 0) Row(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).alpha(swipeProgress),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(if (track.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    null, tint = Accent, modifier = Modifier.size(20.dp))
                Text(if (track.isLiked) "Убрать лайк" else "Мне нравится",
                    Modifier.padding(start = 8.dp), color = Accent, style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(Modifier.fillMaxWidth()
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
            .clip(rowShape).background(if (current) CardDark else Color.Transparent)
            .then(if (current) Modifier.border(1.dp, Accent.copy(alpha = 0.28f), rowShape) else Modifier)
            .clickable(onClick = onPlay).padding(start = 8.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (trackNumber != null) Text(trackNumber.toString(),
                modifier = Modifier.width(32.dp).testTag("track-number"),
                color = if (current) Accent else Muted, maxLines = 1,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
            else CoverArt(
                track.coverUrl,
                Modifier.size(if (featured) 60.dp else 48.dp),
                radius = if (featured) 12 else 8,
                title = track.title,
                artists = track.artists,
                id = track.id
            )
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(track.title, color = if (current) Accent else Ink,
                    style = if (featured) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    if (track.isUncensored && state.activeTab != AppTab.UNCENSORED) {
                        Text("Без купюр", color = Ink, style = MaterialTheme.typography.labelSmall,
                            maxLines = 1, softWrap = false,
                            modifier = Modifier.padding(end = 6.dp).clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 5.dp, vertical = 1.dp))
                    }
                    Text(track.artists.ifBlank { "Неизвестный исполнитель" }, color = Muted,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (current && state.isPlaying) MiniEqualizer(Modifier.padding(end = 8.dp), Accent)
            if (track.durationMs > 0 && !featured) Text(formatTime(track.durationMs), color = Muted,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
            Box {
                IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Default.MoreVert, "Действия с треком", tint = Muted) }
                if (menuExpanded) TrackActionSheet(track, state, vm, onDismiss = { menuExpanded = false },
                    onDownload = { if (onDelete != null) onDelete(track) else if (downloaded) vm.deleteOffline(track.id) else vm.downloadTrack(track) },
                    onSource = { showSource = true }, onArtist = { vm.openArtist(SearchArtist(it)) },
                    onAlbum = { vm.openAlbum(SearchAlbum(it)) }, onLyrics = {
                        showLyrics = true
                    })
            }
            if (downloading) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), strokeWidth = 2.dp)
            else if (onDelete != null) IconButton(onClick = { onDelete(track) }) { Icon(Icons.Default.Delete, "Удалить загрузку", tint = Muted) }
            else if (downloaded) Icon(Icons.Default.OfflinePin, "Сохранено офлайн",
                Modifier.padding(end = 12.dp).size(16.dp), tint = OfflineGreen)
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
                    action("Исполнитель: ${artist.name}", Icons.Default.Person) { onArtist(artist) }
                }
            } else action("Перейти к исполнителю", Icons.Default.Person,
                click = { artists.firstOrNull()?.let(onArtist) }, enabled = artists.isNotEmpty())
            action("Перейти к альбому", Icons.Default.Album,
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
            action("Моя волна по треку", Icons.Default.GraphicEq) { vm.startTrackWave(track) }
            action("Текст песни", PlayerIcons.LyricsText) { onLyrics() }
            action(if (isDownloaded) "Удалить офлайн" else "Скачать офлайн",
                if (isDownloaded) PlayerIcons.DownloadCheckOutline else PlayerIcons.DownloadOutline) { onDownload() }
            if (track.isUncensored) action("Информация о версии", Icons.Default.Info) { onSource() }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Закрыть") }
        }
    }
}

@Composable
private fun EmptyState(title: String, message: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.MusicNote, null, tint = Muted, modifier = Modifier.size(36.dp))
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
private fun ArtworkWaveVisualizer(artworkColor: State<Color>, active: Boolean) {
    WaveVisualizer(color = artworkColor.value, background = CardDark, active = active)
}

@Composable
private fun WaveVisualizer(color: Color, background: Color, active: Boolean) {
    // Check every stop of the card gradient, including artwork-derived colors.
    val backgrounds = listOf(background, lerp(background, color, 0.16f), lerp(background, color, 0.38f))
    fun contrast(candidate: Color): Float = backgrounds.minOf { surface ->
        val foregroundLuminance = candidate.luminance()
        val backgroundLuminance = surface.luminance()
        (maxOf(foregroundLuminance, backgroundLuminance) + 0.05f) /
            (minOf(foregroundLuminance, backgroundLuminance) + 0.05f)
    }
    val target = if (contrast(Color.White) >= contrast(Color.Black)) Color.White else Color.Black
    val strokeColor = (0..20).asSequence()
        .map { lerp(color.copy(alpha = 1f), target, it / 20f) }
        .firstOrNull { contrast(it) >= 3f } ?: target
    val transition = rememberInfiniteTransition(label = "wave-visualizer")
    val phase = if (active) transition.animateFloat(0f, (2 * PI).toFloat(), animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing)), label = "phase").value else 0f
    Canvas(Modifier.fillMaxWidth().height(92.dp).padding(vertical = 8.dp)) {
        val p = if (active) phase else 0f
        for (line in 0..2) {
            val path = Path()
            val center = size.height / 2f + (line - 1) * 9.dp.toPx()
            for (step in 0..100) {
                val x = size.width * step / 100f
                val envelope = sin(PI * step / 100.0).toFloat()
                val y = center + sin(step / 8.0 + p + line * 0.8).toFloat() * envelope * (10 + line * 2).dp.toPx()
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            // Layer translucent strokes to form a soft halo without a platform blur.
            for (halo in 3 downTo 1) {
                drawPath(path, strokeColor.copy(alpha = 0.035f * (4 - halo)),
                    style = Stroke(width = (4 + halo * 5).dp.toPx(), cap = StrokeCap.Round))
            }
            drawPath(path, strokeColor, style = Stroke(width = (2.5f - line * 0.5f).dp.toPx(), cap = StrokeCap.Round))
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
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(formatBytes(state.offlineBytes), style = MaterialTheme.typography.titleLarge)
                    Text("${trackCount(state.offlineTracks.size)} сохранено офлайн", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (state.offlineTracks.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.playQueue(state.offlineTracks, 0) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Слушать всё")
                    }
                    OutlinedButton(onClick = { vm.playQueue(state.offlineTracks.shuffled(), 0) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Перемешать")
                    }
                }
            }
        }
        if (state.offlineTracks.isEmpty()) {
            Column(Modifier.fillMaxWidth().weight(1f).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.OfflinePin, null, tint = Muted, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("Загрузок пока нет", style = MaterialTheme.typography.titleMedium)
                Text("Сохраняйте треки из каталога, чтобы слушать их без сети", color = Muted, modifier = Modifier.padding(top = 6.dp))
                Button(onClick = { vm.selectTab(AppTab.UNCENSORED) }, modifier = Modifier.padding(top = 16.dp)) { Text("Перейти в каталог") }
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
    Surface(color = CardDark, shape = RoundedCornerShape(16.dp), shadowElevation = 8.dp,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth()
            .semantics { contentDescription = "Открыть плеер" }
            .playerSwipes(track.id,
                onLeft = if (state.hasNextTrack) vm::playNext else null,
                onRight = if (state.hasPreviousTrack) vm::swipePreviousTrack else null,
                onVerticalDrag = onVerticalDrag,
                onVerticalDragEnd = onVerticalDragEnd,
                hapticFeedback = false)
            .clickable(onClick = onOpen)) {
        val surfaceColor = CardDark
        val safeArtworkTint = artworkTintForSurface(artworkColor.value, surfaceColor)
        Box(Modifier.clip(RoundedCornerShape(16.dp)).drawBehind {
            drawRect(Brush.horizontalGradient(
                listOf(lerp(surfaceColor, safeArtworkTint, 0.18f), surfaceColor)))
        }) {
            Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(targetState = track.coverUrl, modifier = Modifier.size(44.dp),
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) },
                    label = "mini-cover") { url ->
                    CoverArt(url, Modifier.fillMaxSize(), title = track.title, artists = track.artists, id = track.id)
                }
                Column(Modifier.weight(1f).padding(start = 8.dp, end = 4.dp).widthIn(min = 0.dp)) {
                    AnimatedContent(targetState = track, transitionSpec = {
                        (fadeIn(tween(180)) + slideInHorizontally(tween(180)) { it / 5 }) togetherWith
                            (fadeOut(tween(120)) + slideOutHorizontally(tween(120)) { -it / 5 })
                    }, contentKey = { it.id }, label = "mini-track") { id ->
                        MiniTrackText(id)
                    }
                }
                if (state.account != null) IconButton(onClick = { vm.toggleLike(track) }) {
                    PlayerLikeIcon(track.isLiked, if (track.isLiked) "Убрать из избранного" else "Мне нравится",
                        Modifier.size(20.dp))
                }
                IconButton(onClick = vm::togglePlayPause) {
                    if (state.isLoadingTrack) CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp)
                    else PlayerPlayPauseIcon(state.isPlaying, "Пуск/Пауза", Modifier.size(22.dp))
                }
                IconButton(onClick = vm::playNext, enabled = state.hasNextTrack) {
                    Icon(PlayerIcons.SkipNextFilled, "Следующий", Modifier.size(22.dp))
                }
            }
            val progressTrackColor = Ink
            val progressColor = Accent
            Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp)) {
                val fraction = if (progress.durationMs > 0) (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f) else 0f
                drawRect(progressTrackColor.copy(alpha = 0.12f))
                drawRect(progressColor, size = androidx.compose.ui.geometry.Size(size.width * fraction, size.height))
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
    val openAudioOutput: () -> Unit = {
        val candidates = listOf(
            Intent("com.android.settings.panel.action.MEDIA_OUTPUT"),
            Intent(Settings.ACTION_SOUND_SETTINGS)
        )
        for (intent in candidates) {
            if (runCatching { context.startActivity(intent) }.isSuccess) break
        }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = openAudioOutput, modifier = Modifier.size(40.dp)) {
                        Icon(
                            PlayerIcons.OutputDevice,
                            contentDescription = "Устройства вывода",
                            tint = inactiveIcon,
                            modifier = Modifier.size(21.dp)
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
            .shadow(16.dp, shape, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
            .clip(shape)
            .background(Color(0xFF1A1617).copy(alpha = 0.78f))
            .background(Color.White.copy(alpha = 0.05f))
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
            Icon(Icons.Default.MusicNote, null, tint = Muted, modifier = Modifier.size(24.dp))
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
            Icon(Icons.Default.MusicNote, null, tint = Muted, modifier = Modifier.size(24.dp))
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
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("all" to "Любой", "active" to "Бодрое", "calm" to "Спокойное").forEach { (value, label) ->
            FilterChip(
                selected = settings.moodEnergy == value,
                onClick = { onSettingsChange(settings.copy(moodEnergy = value)) },
                enabled = enabled,
                label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("wave-mood-$value")
            )
        }
    }
}

@Composable
private fun WaveSettingsControls(state: MainUiState, vm: PlayerViewModel) {
    val s = state.pendingWaveSettings ?: state.waveStation.settings
    val groups = listOf("Характер" to listOf("default", "favorite", "discover", "popular"), "Настроение" to listOf("all", "active", "fun", "calm", "sad"), "Язык" to listOf("any", "russian", "not-russian", "without-words"))
    val labels = listOf(listOf("Любой", "Любимое", "Открытия", "Популярное"), listOf("Любое", "Бодрое", "Весёлое", "Спокойное", "Грустное"), listOf("Любой", "Русский", "Иностранный", "Без слов"))
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        groups.forEachIndexed { index, (title, values) ->
            var expanded by remember { mutableStateOf(false) }
            Box {
                val selected = when (index) { 0 -> s.diversity; 1 -> s.moodEnergy; else -> s.language }
                TextButton(enabled = !state.settings.offlineMode, onClick = { expanded = true }) { Text("$title: ${labels[index][values.indexOf(selected)]}") }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    values.forEachIndexed { n, value ->
                        DropdownMenuItem(text = { Text(labels[index][n]) }, onClick = {
                            expanded = false
                            vm.updateWaveSettings(when (index) { 0 -> s.copy(diversity = value); 1 -> s.copy(moodEnergy = value); else -> s.copy(language = value) })
                        })
                    }
                }
            }
        }
        TextButton(enabled = !state.settings.offlineMode, onClick = { vm.updateWaveSettings(WaveSettings()) }) { Text("Сбросить") }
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
