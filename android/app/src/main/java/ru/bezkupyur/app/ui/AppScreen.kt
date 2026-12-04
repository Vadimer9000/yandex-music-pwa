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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.media3.common.Player
import android.net.Uri
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.AppSettings
import ru.bezkupyur.app.data.AudioQuality
import ru.bezkupyur.app.data.ThemeMode
import ru.bezkupyur.app.data.formatCacheLimitMb

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(state: MainUiState, vm: PlayerViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val pages = rememberSaveableStateHolder()
    val artwork = state.currentTrack ?: (if (state.account != null) state.waveTracks else state.catalogTracks).firstOrNull()
    val artworkColor = rememberArtworkColor(artwork?.coverUrl)
    var fullPlayer by rememberSaveable { mutableStateOf(false) }
    var fullPlayerMounted by rememberSaveable { mutableStateOf(false) }
    var account by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var clearCacheConfirmation by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Track?>(null) }
    var storageManager by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { snackbar.showSnackbar(it); vm.clearMessage() }
    }
    LaunchedEffect(fullPlayer) {
        if (fullPlayer) fullPlayerMounted = true
        else if (fullPlayerMounted) {
            delay(320)
            fullPlayerMounted = false
        }
    }
    BackHandler(!settingsOpen && (state.activeTab == AppTab.UNCENSORED || state.activeTab == AppTab.OFFLINE || (state.activeTab == AppTab.MY && state.selectedPlaylist != null))) {
        if (state.activeTab == AppTab.MY && state.selectedPlaylist != null) vm.openPlaylist(null)
        else vm.selectTab(if (state.activeTab == AppTab.UNCENSORED) AppTab.WAVE else AppTab.MY)
    }
    BackHandler(settingsOpen) { settingsOpen = false }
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
    if (fullPlayerMounted && state.currentTrack != null) Dialog(
        onDismissRequest = { fullPlayer = false },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        AnimatedVisibility(visible = fullPlayer, enter = fadeIn(tween(280)) + slideInVertically(tween(320)) { it / 12 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(280)) { it / 10 }) {
            CompositionLocalProvider(LocalContentColor provides Ink) {
                FullPlayer(state, vm, artworkColor, onClose = { fullPlayer = false })
            }
        }
    }

    Scaffold(containerColor = BgDark, snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        Row(Modifier.fillMaxWidth().background(BgDark.copy(alpha = 0.96f)).statusBarsPadding()
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (state.activeTab == AppTab.OFFLINE) IconButton(onClick = { vm.selectTab(AppTab.MY) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад к медиатеке")
            }
            Text(if (settingsOpen) "Настройки" else state.activeTab.title, style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.weight(1f).testTag("screen-title").semantics { heading() })
            if (!settingsOpen && (state.activeTab == AppTab.UNCENSORED || state.activeTab == AppTab.WAVE)) IconButton(onClick = vm::refreshCatalog, enabled = !state.isRefreshingCatalog) {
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
            IconButton(onClick = { if (state.account == null) vm.openAuthDialog(true) else account = true }) {
                Icon(Icons.Default.Person, if (state.account == null) "Войти в Яндекс" else "Аккаунт", tint = Ink)
            }
        }
    }, bottomBar = {
        Column {
            state.currentTrack?.let { MiniPlayer(state, vm, artworkColor) { fullPlayer = true } }
            PrimaryNavigation(state.activeTab) { tab -> settingsOpen = false; vm.selectTab(tab) }
        }
    }) { padding ->
        // Scaffold reserves the measured mini-player + navigation height; lists add breathing room inside it.
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (settingsOpen) {
                SettingsScreen(state, vm, onClearCache = { clearCacheConfirmation = true }, onOpenAccount = {
                    if (state.account == null) vm.openAuthDialog(true) else account = true
                })
            } else pages.SaveableStateProvider(state.activeTab.name) {
                when (state.activeTab) {
                    AppTab.WAVE -> Home(state, vm, artworkColor)
                    AppTab.SEARCH -> Search(state, vm, catalog = false)
                    AppTab.UNCENSORED -> Search(state, vm, catalog = true)
                    AppTab.MY -> Collection(state, vm)
                    AppTab.OFFLINE -> OfflineScreen(state, vm) { pendingDelete = it }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(state: MainUiState, vm: PlayerViewModel, onClearCache: () -> Unit, onOpenAccount: () -> Unit) {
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
                SettingsSwitchRow("Автоскачивание", state.settings.autoDownload) {
                    vm.updateSettings(state.settings.copy(autoDownload = it))
                }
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
                SettingsSwitchRow("Автозапуск Bluetooth", state.settings.autoPlayBluetooth) {
                    vm.updateSettings(state.settings.copy(autoPlayBluetooth = it))
                }
                SettingsSwitchRow("Встряхивание для Волны", state.settings.shakeForWave) {
                    vm.updateSettings(state.settings.copy(shakeForWave = it))
                }
            }
        }
        item(key = "uncensored") {
            SettingsCard {
                Text("Без купюр", style = MaterialTheme.typography.titleMedium)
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
                Text("Версия 2.1.0", Modifier.fillMaxWidth().padding(top = 8.dp), color = Muted,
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
private fun SettingsSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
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
private fun Home(state: MainUiState, vm: PlayerViewModel, artworkColor: Color) {
    val tracks = if (state.account != null) state.waveTracks else state.catalogTracks
    val atmosphereHeight = with(LocalDensity.current) { 360.dp.toPx() }
    val loading = if (state.account != null) state.isLoadingWave else state.isRefreshingCatalog
    val moodColor = artworkColor
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(moodColor.copy(alpha = 0.19f), Color.Transparent), endY = atmosphereHeight))) {
        TrackList(tracks, state, vm, loading = loading, empty = when {
                state.account != null -> "Волна пока пуста. Попробуйте обновить её"
                else -> "Каталог обновляется. Попробуйте позже"
            }, header = {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Surface(shape = RoundedCornerShape(20.dp), color = Color.Transparent,
                        border = BorderStroke(1.dp, Hairline), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(Modifier.background(Brush.verticalGradient(listOf(
                            lerp(CardDark, moodColor, 0.22f), CardDark))).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (state.account == null) "Музыка без пауз" else "В вашем ритме",
                                        style = MaterialTheme.typography.titleLarge)
                                    Text(if (state.account == null) "Войдите, чтобы открыть персональную волну" else "Персональная подборка Яндекс Музыки",
                                        color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                                CoverArt((state.currentTrack ?: tracks.firstOrNull())?.coverUrl, Modifier.size(56.dp), radius = 12)
                            }
                            Spacer(Modifier.height(12.dp))
                            WaveVisualizer(color = moodColor, active = state.isPlaying)
                            if (state.account != null) {
                                Text(state.waveStation.title)
                                if (state.waveStation.id != "user:onyourwave") TextButton(onClick = { vm.startWave() }) { Text("Вернуться к Моей волне") }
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
                                    TextButton(onClick = { vm.selectTab(AppTab.UNCENSORED) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text("Каталог")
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
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (state.account == null) "Из каталога" else "Сейчас в волне", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (state.account != null) IconButton(onClick = { vm.loadWave() }) { Icon(Icons.Default.Refresh, "Обновить волну", tint = Muted) }
                    }
                }
            })
    }
}

@Composable
private fun Search(state: MainUiState, vm: PlayerViewModel, catalog: Boolean) {
    val clipboard = LocalClipboardManager.current
    var recent by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var selectedSource by rememberSaveable { mutableStateOf("") }
    var downloadedOnly by rememberSaveable { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableIntStateOf(0) }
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
    val bestMatch = state.searchResults.firstOrNull()
    val catalogMatches = state.searchResults.filter { it.isUncensored && it.id != bestMatch?.id }
    val trackMatches = state.searchResults.filter { !it.isUncensored && it.id != bestMatch?.id }
    val artists = state.searchResults.asSequence().flatMap { it.artists.split(',').asSequence() }
        .map(String::trim).filter(String::isNotBlank).distinctBy { it.lowercase() }.take(8).toList()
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
                item(key = "catalog-title") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Каталог «Без купюр»", style = MaterialTheme.typography.titleMedium)
                            Text("Доступно без входа в аккаунт", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { vm.selectTab(AppTab.UNCENSORED) }) { Text("Открыть") }
                    }
                }
                itemsIndexed(state.catalogTracks.take(16), key = { _, track -> track.id }) { index, track ->
                    TrackRow(track, state, vm, onPlay = { vm.playQueue(state.catalogTracks.take(16), index) })
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (state.isLoadingList && state.searchResults.isEmpty()) item("search-loading") { LoadingTracks() }
                if (bestMatch != null) {
                    item(key = "best-title") { SectionTitle("Лучшее совпадение") }
                    item(key = "best-${bestMatch.id}") { TrackRow(bestMatch, state, vm, onPlay = { vm.playQueue(listOf(bestMatch), 0) }, featured = true) }
                }
                if (trackMatches.isNotEmpty()) {
                    item(key = "tracks-title") { SectionTitle("Треки") }
                    itemsIndexed(trackMatches, key = { _, track -> "track:${track.id}" }) { index, track ->
                        TrackRow(track, state, vm, onPlay = { vm.playQueue(trackMatches, index) })
                    }
                }
                if (artists.isNotEmpty()) {
                    item(key = "artists-title") { SectionTitle("Исполнители") }
                    items(artists, key = { "artist:$it" }) { artist ->
                        Row(Modifier.fillMaxWidth().clickable { vm.search(artist) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Person, null, tint = Muted, modifier = Modifier.size(32.dp))
                            Text(artist, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Default.ChevronRight, null, tint = Muted)
                        }
                    }
                }
                if (catalogMatches.isNotEmpty()) {
                    item(key = "uncensored-title") { SectionTitle("Совпадения в каталоге «Без купюр»") }
                    itemsIndexed(catalogMatches, key = { _, track -> "unc:${track.id}" }) { index, track ->
                        TrackRow(track, state, vm, onPlay = { vm.playQueue(catalogMatches, index) })
                    }
                }
                if (state.searchResults.isEmpty() && !state.isLoadingList) item(key = "no-result") {
                    EmptyState("Ничего не найдено", "Проверьте название или вставьте ссылку на трек Яндекс Музыки")
                }
            }
        }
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
                }, label = { Text(label) })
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
                Text(state.selectedPlaylist.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = { vm.startPlaylistWave(state.selectedPlaylist) }) { Text("Моя волна по плейлисту") }
            TrackList(state.playlistTracks, state, vm, loading = state.isLoadingLibrary)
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
            TextButton(onClick = { vm.startPlaylistWave() }) { Text("Моя волна по плейлисту") }
            TrackList(state.likedTracks, state, vm, loading = state.isLoadingLibrary, empty = "Здесь появятся треки с отметкой «Мне нравится»")
        }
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
    val downloadedIds = remember(state.offlineTracks) { state.offlineTracks.map { it.id }.toHashSet() }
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
    featured: Boolean = false
) {
    val current = state.currentTrack?.id == track.id
    val downloaded = state.offlineTracks.any { it.id == track.id }
    val downloading = track.id in state.downloadingIds
    var menuExpanded by remember { mutableStateOf(false) }
    var showSource by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val rowShape = RoundedCornerShape(12.dp)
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp)
        .clip(rowShape).background(if (current) CardDark else Color.Transparent)
        .clickable(onClick = onPlay).padding(start = 8.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CoverArt(track.coverUrl, Modifier.size(if (featured) 60.dp else 48.dp), radius = if (featured) 12 else 8)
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
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(text = { Text("Моя волна по треку") }, onClick = { menuExpanded = false; vm.startTrackWave(track) })
                if (current && track.originalYandexTrackId != null) DropdownMenuItem(text = { Text("Не нравится") }, onClick = { menuExpanded = false; vm.dislikeWaveTrack() })
                DropdownMenuItem(text = { Text("Добавить в очередь") }, leadingIcon = { Icon(Icons.Default.QueueMusic, null) },
                    onClick = { menuExpanded = false; vm.enqueue(track) })
                DropdownMenuItem(text = { Text("Играть следующим") }, leadingIcon = { Icon(Icons.Default.SkipNext, null) },
                    onClick = { menuExpanded = false; vm.enqueue(track, playNext = true) })
                DropdownMenuItem(text = { Text(if (onDelete != null) "Удалить загрузку" else "Скачать офлайн") },
                    leadingIcon = { Icon(if (onDelete != null) Icons.Default.Delete else Icons.Default.CloudDownload, null) },
                    onClick = { menuExpanded = false; if (onDelete != null) onDelete(track) else vm.downloadTrack(track) })
                DropdownMenuItem(text = { Text("Информация о версии") }, leadingIcon = { Icon(Icons.Default.Info, null) },
                    onClick = { menuExpanded = false; showSource = true })
            }
        }
        if (downloading) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), strokeWidth = 2.dp)
        else if (onDelete != null) IconButton(onClick = { onDelete(track) }) { Icon(Icons.Default.Delete, "Удалить загрузку", tint = Muted) }
        else IconButton(onClick = { vm.downloadTrack(track) }, enabled = !downloaded) {
            Icon(if (downloaded) Icons.Default.OfflinePin else Icons.Default.CloudDownload,
                if (downloaded) "Сохранено офлайн" else "Скачать офлайн", tint = if (downloaded) Accent else Muted)
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        style = MaterialTheme.typography.titleMedium)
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
private fun WaveVisualizer(color: Color, active: Boolean) {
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
                drawPath(path, color.copy(alpha = 0.035f * (4 - halo)),
                    style = Stroke(width = (4 + halo * 5).dp.toPx(), cap = StrokeCap.Round))
            }
            drawPath(path, color.copy(alpha = 0.85f - line * 0.18f), style = Stroke(width = (2.5f - line * 0.5f).dp.toPx(), cap = StrokeCap.Round))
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
private fun MiniPlayer(state: MainUiState, vm: PlayerViewModel, artworkColor: Color, onOpen: () -> Unit) {
    val progress by vm.progress.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    var horizontalDrag by remember(track.id) { mutableFloatStateOf(0f) }
    var verticalDrag by remember(track.id) { mutableFloatStateOf(0f) }
    Surface(color = Color.Transparent, border = BorderStroke(1.dp, Hairline), shape = RoundedCornerShape(14.dp),
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth()
            .semantics { contentDescription = "Открыть плеер" }
            .pointerInput(track.id) {
                detectVerticalDragGestures(onVerticalDrag = { change, amount -> change.consume(); verticalDrag += amount },
                    onDragEnd = { if (verticalDrag < -48.dp.toPx()) onOpen(); verticalDrag = 0f },
                    onDragCancel = { verticalDrag = 0f })
            }.clickable(onClick = onOpen)) {
        Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Brush.horizontalGradient(listOf(lerp(CardDark, artworkColor, 0.13f), CardDark)))) {
            Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverArt(track.coverUrl, Modifier.size(44.dp))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)
                    .pointerInput(track.id) {
                        detectHorizontalDragGestures(onHorizontalDrag = { change, amount -> change.consume(); horizontalDrag += amount },
                            onDragEnd = {
                                if (horizontalDrag < -48.dp.toPx()) vm.playNext()
                                else if (horizontalDrag > 48.dp.toPx()) vm.playPrevious()
                                horizontalDrag = 0f
                            }, onDragCancel = { horizontalDrag = 0f })
                    }) {
                    AnimatedContent(targetState = track, transitionSpec = {
                        (fadeIn(tween(180)) + slideInHorizontally(tween(180)) { it / 5 }) togetherWith
                            (fadeOut(tween(120)) + slideOutHorizontally(tween(120)) { -it / 5 })
                    }, label = "mini-track") { id ->
                        MiniTrackText(id)
                    }
                }
                if (state.account != null) IconButton(onClick = { vm.toggleLike(track) }) {
                    Icon(if (track.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        if (track.isLiked) "Убрать из избранного" else "Мне нравится",
                        tint = if (track.isLiked) Accent else Muted, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = vm::togglePlayPause) {
                    if (state.isLoadingTrack) CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp)
                    else Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Пуск/Пауза")
                }
                IconButton(onClick = vm::playNext, enabled = state.currentIndex < state.currentQueue.lastIndex) {
                    Icon(Icons.Default.SkipNext, "Следующий")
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
        Text(track.title, maxLines = 1, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
        Text(track.artists, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun FullPlayer(state: MainUiState, vm: PlayerViewModel, artworkColor: Color, onClose: () -> Unit) {
    val progress by vm.progress.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    var scrubbing by remember(track.id) { mutableStateOf(false) }
    var position by remember(track.id) { mutableFloatStateOf(0f) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSource by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val coverScale by animateFloatAsState(if (state.isPlaying) 1f else 0.96f, animationSpec = tween(420, easing = FastOutSlowInEasing), label = "cover-scale")
    if (showSource) AlertDialog(onDismissRequest = { showSource = false },
        title = { Text("Источник версии") },
        text = { Text("${track.sourceTag.ifBlank { "Без купюр" }}${track.uncensoredUrls.firstOrNull()?.let { " · ${catalogSourceLabel(it).orEmpty()}" }.orEmpty()}") },
        confirmButton = { TextButton(onClick = {
            showSource = false
            val url = track.uncensoredUrls.firstOrNull()?.let(::catalogRepositoryUrl)
            if (url != null) runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }, enabled = track.uncensoredUrls.isNotEmpty()) { Text("Открыть источник") } },
        dismissButton = { TextButton(onClick = { showSource = false }) { Text("Закрыть") } })
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(
        listOf(lerp(BgDark, artworkColor, 0.38f), lerp(BgDark, artworkColor, 0.12f), BgDark)))
        .statusBarsPadding().navigationBarsPadding()) {
        val coverSize = (maxHeight * 0.42f).coerceIn(160.dp, 360.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            var headerDrag by remember(track.id) { mutableFloatStateOf(0f) }
            Row(Modifier.fillMaxWidth().pointerInput(track.id) {
                detectVerticalDragGestures(onVerticalDrag = { change, amount -> change.consume(); headerDrag += amount },
                    onDragEnd = { if (headerDrag > 56.dp.toPx()) onClose(); headerDrag = 0f },
                    onDragCancel = { headerDrag = 0f })
            }, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.KeyboardArrowDown, "Закрыть плеер", tint = Ink) }
                if (track.isUncensored) Surface(color = lerp(CardDark, artworkColor, 0.22f), shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.clickable { showSource = true }) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, null, tint = Ink, modifier = Modifier.size(16.dp))
                        Text("Без купюр", Modifier.padding(start = 6.dp), color = Ink, style = MaterialTheme.typography.labelMedium)
                    }
                } else Text("Сейчас играет", color = Ink, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showQueue = !showQueue }) { Icon(Icons.Default.QueueMusic, "Очередь воспроизведения", tint = if (showQueue) Ink else Muted) }
            }
            Spacer(Modifier.height(16.dp))
            CoverArt(track.coverUrl, Modifier.widthIn(max = coverSize).fillMaxWidth().aspectRatio(1f)
                .graphicsLayer { scaleX = coverScale; scaleY = coverScale }
                .shadow(24.dp, RoundedCornerShape(20.dp)), radius = 20)
            Spacer(Modifier.height(24.dp))
            Text(track.title, Modifier.fillMaxWidth(), color = Ink, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(track.artists, Modifier.fillMaxWidth().padding(top = 4.dp), color = Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            PlaybackScrubber(value = if (scrubbing) position else progress.positionMs.toFloat().coerceIn(0f, progress.durationMs.coerceAtLeast(1).toFloat()),
                onValueChange = { scrubbing = true; position = it },
                onValueChangeFinished = { if (scrubbing) vm.seekTo(position.toLong()); scrubbing = false },
                enabled = progress.durationMs > 0 && !state.isLoadingTrack, valueRange = 0f..progress.durationMs.coerceAtLeast(1).toFloat())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(if (scrubbing) position.toLong() else progress.positionMs), color = Muted,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
                if (progress.durationMs > 0) Text(formatTime(progress.durationMs), color = Muted,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::toggleShuffle) {
                    Icon(Icons.Default.Shuffle, "Перемешивание", tint = if (state.shuffleEnabled) Ink else Ink.copy(alpha = 0.55f))
                }
                val canPrevious = state.currentIndex > 0 || progress.positionMs > 0
                IconButton(onClick = vm::playPrevious, enabled = canPrevious, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipPrevious, "Предыдущий трек", Modifier.size(32.dp),
                        tint = Ink.copy(alpha = if (canPrevious) 1f else 0.35f))
                }
                FilledIconButton(onClick = vm::togglePlayPause, modifier = Modifier.size(64.dp),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Accent, contentColor = MaterialTheme.colorScheme.onPrimary)) {
                    if (state.isLoadingTrack) CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    else Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Пауза/Пуск", Modifier.size(36.dp))
                }
                val canNext = state.currentIndex < state.currentQueue.lastIndex
                IconButton(onClick = vm::playNext, enabled = canNext, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipNext, "Следующий трек", Modifier.size(32.dp),
                        tint = Ink.copy(alpha = if (canNext) 1f else 0.35f))
                }
                IconButton(onClick = vm::cycleRepeat) {
                    Icon(if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        when (state.repeatMode) { Player.REPEAT_MODE_ONE -> "Повтор трека"; Player.REPEAT_MODE_ALL -> "Повтор очереди"; else -> "Повтор выключен" },
                        tint = Ink.copy(alpha = if (state.repeatMode == Player.REPEAT_MODE_OFF) 0.55f else 1f))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.toggleLike(track) }, enabled = state.account != null) {
                    Icon(if (track.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Мне нравится", tint = if (track.isLiked) Accent else Muted)
                }
                IconButton(onClick = { vm.downloadTrack(track) }, enabled = !track.isDownloaded && track.id !in state.downloadingIds) {
                    if (track.id in state.downloadingIds) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(if (track.isDownloaded) Icons.Default.OfflinePin else Icons.Default.CloudDownload, "Скачать трек", tint = Muted)
                }
                IconButton(onClick = { showQueue = !showQueue }) { Icon(Icons.Default.QueueMusic, "Очередь · ${state.currentQueue.size}", tint = Muted) }
                IconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "https://music.yandex.ru/track/${track.id}") }
                    runCatching { context.startActivity(Intent.createChooser(send, "Поделиться треком")) }
                }) { Icon(Icons.Default.Share, "Поделиться треком", tint = Muted) }
                IconButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.yandex.ru/track/${track.id}"))) } }) {
                    Icon(Icons.Default.OpenInNew, "Открыть в Яндекс Музыке", tint = Muted)
                }
            }
            TextButton(onClick = { vm.startTrackWave(track) }) { Text("Моя волна по треку") }
            if (track.originalYandexTrackId != null) TextButton(onClick = vm::dislikeWaveTrack) { Text("Не нравится") }
            Text("${state.currentIndex + 1} из ${state.currentQueue.size}", color = Muted, style = MaterialTheme.typography.bodySmall)
            if (showQueue) {
                SectionTitle("Очередь воспроизведения")
                if (state.currentQueue.isEmpty()) EmptyState("Очередь пуста", "Выберите трек в каталоге")
                else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(state.currentQueue, key = { index, item -> "queue:${item.id}:$index" }) { index, item ->
                        val threshold = with(LocalDensity.current) { 48.dp.toPx() }
                        var dragDistance by remember(index) { mutableFloatStateOf(0f) }
                        Row(Modifier.fillMaxWidth().background(if (index == state.currentIndex) CardDark else Color.Transparent)
                            .clickable { vm.playQueue(state.currentQueue, index) }.padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DragHandle, "Удерживайте, чтобы переместить", tint = Muted,
                                modifier = Modifier.size(40.dp).pointerInput(index, state.currentQueue.size) {
                                    detectDragGesturesAfterLongPress(onDragStart = { dragDistance = 0f },
                                        onDrag = { change, amount ->
                                            dragDistance += amount.y
                                            change.consume()
                                        }, onDragEnd = {
                                            val shift = (dragDistance / threshold).toInt()
                                            val target = (index + shift).coerceIn(state.currentQueue.indices)
                                            vm.moveQueueItem(index, target)
                                            dragDistance = 0f
                                        }, onDragCancel = { dragDistance = 0f })
                                })
                            CoverArt(item.coverUrl, Modifier.size(40.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (index == state.currentIndex) Ink else Muted)
                                Text(item.artists, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { vm.removeQueueItem(index) }) { Icon(Icons.Default.Close, "Убрать из очереди", tint = Muted) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CoverArt(url: String?, modifier: Modifier, radius: Int = 8) {
    var loading by remember(url) { mutableStateOf(!url.isNullOrBlank()) }
    Box(modifier.clip(RoundedCornerShape(radius.dp)).background(RaisedDark), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.MusicNote, null, tint = Muted, modifier = Modifier.size(24.dp))
        if (loading) ShimmerBlock(Modifier.fillMaxSize())
        if (!url.isNullOrBlank()) AsyncImage(model = url, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            onLoading = { loading = true }, onSuccess = { loading = false }, onError = { loading = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaybackScrubber(value: Float, onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit, enabled: Boolean, valueRange: ClosedFloatingPointRange<Float>) {
    val foreground = Accent.copy(alpha = if (enabled) 1f else 0.35f)
    val trackColor = Hairline
    Slider(value = value, onValueChange = onValueChange, onValueChangeFinished = onValueChangeFinished,
        enabled = enabled, valueRange = valueRange,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = "Позиция воспроизведения" },
        thumb = { Box(Modifier.size(12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(foreground)) },
        track = { slider ->
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                val fraction = ((slider.value - valueRange.start) / (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val start = androidx.compose.ui.geometry.Offset(0f, center.y)
                drawLine(trackColor, start, androidx.compose.ui.geometry.Offset(size.width, center.y), size.height, StrokeCap.Round)
                drawLine(foreground, start, androidx.compose.ui.geometry.Offset(size.width * fraction, center.y), size.height, StrokeCap.Round)
            }
        })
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
private fun WaveSettingsControls(state: MainUiState, vm: PlayerViewModel) {
    val s = state.waveStation.settings
    val groups = listOf("Характер" to listOf("default", "favorite", "discover", "popular"), "Настроение" to listOf("all", "active", "fun", "calm", "sad"), "Язык" to listOf("any", "russian", "not-russian", "without-words"))
    val labels = listOf(listOf("Любой", "Любимое", "Открытия", "Популярное"), listOf("Любое", "Бодрое", "Весёлое", "Спокойное", "Грустное"), listOf("Любой", "Русский", "Иностранный", "Без слов"))
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        groups.forEachIndexed { index, (title, values) ->
            var expanded by remember { mutableStateOf(false) }
            Box {
                val selected = when (index) { 0 -> s.diversity; 1 -> s.moodEnergy; else -> s.language }
                TextButton(onClick = { expanded = true }) { Text("$title: ${labels[index][values.indexOf(selected)]}") }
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
        TextButton(onClick = { vm.updateWaveSettings(ru.bezkupyur.app.data.WaveSettings()) }) { Text("Сбросить") }
    }
}
