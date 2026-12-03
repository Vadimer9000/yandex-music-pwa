package ru.bezkupyur.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import ru.bezkupyur.app.data.PlaylistItem
import ru.bezkupyur.app.data.Track

private val AccentAmber = Color(0xFFFFC107)
private val BgDark = Color(0xFF121212)
private val CardDark = Color(0xFF1E1E1E)
private val UncensoredBadgeColor = Color(0xFFB84222)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(
    state: MainUiState,
    vm: PlayerViewModel
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showFullPlayer by remember { mutableStateOf(false) }
    var showAccount by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Track?>(null) }

    if (showAccount) {
        AlertDialog(
            onDismissRequest = { showAccount = false },
            title = { Text(state.account?.displayName ?: "Яндекс ID") },
            text = { Text("Вы вошли в Яндекс Музыку. Выйти из аккаунта?") },
            confirmButton = { TextButton(onClick = { showAccount = false; vm.logout() }) { Text("Выйти") } },
            dismissButton = { TextButton(onClick = { showAccount = false }) { Text("Остаться") } }
        )
    }
    pendingDelete?.let { track ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить загрузку?") },
            text = { Text(track.title) },
            confirmButton = { TextButton(onClick = { pendingDelete = null; vm.deleteOffline(track.id) }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Отмена") } }
        )
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearMessage()
    }

    if (state.showAuthDialog) {
        YandexAuthDialog(
            onToken = vm::onTokenReceived,
            onDismiss = { vm.openAuthDialog(false) }
        )
    }

    if (showFullPlayer && state.currentTrack != null) {
        ModalBottomSheet(
            onDismissRequest = { showFullPlayer = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = BgDark
        ) {
            FullPlayerSheet(
                track = state.currentTrack,
                isPlaying = state.isPlaying,
                isLoading = state.isLoadingTrack,
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                hasAccount = state.account != null,
                onTogglePlay = vm::togglePlayPause,
                onNext = vm::playNext,
                onPrev = vm::playPrevious,
                onSeek = vm::seekTo,
                onLike = { vm.toggleLike(state.currentTrack) },
                onDownload = { vm.downloadTrack(state.currentTrack) }
            )
        }
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BgDark,
                    titleContentColor = Color.White
                ),
                title = {
                    Column {
                        Text("Без купюр", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (state.uncensoredCount > 0) {
                                "База замен: ${state.uncensoredCount} треков"
                            } else {
                                "Обновление базы..."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }
                },
                actions = {
                    if (state.isRefreshingCatalog) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(20.dp)
                                .padding(end = 4.dp),
                            strokeWidth = 2.dp,
                            color = AccentAmber
                        )
                    } else {
                        IconButton(onClick = vm::refreshCatalog) {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить базу", tint = Color.LightGray)
                        }
                    }

                    if (state.account != null) {
                        TextButton(onClick = { showAccount = true }) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                state.account.displayName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = Color.White
                            )
                        }
                    } else {
                        TextButton(onClick = { vm.openAuthDialog(true) }) {
                            Text("Войти в Яндекс", color = AccentAmber, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            )
        },
        bottomBar = {
            Column {
                if (state.currentTrack != null) {
                    MiniPlayerBar(
                        track = state.currentTrack,
                        isPlaying = state.isPlaying,
                        isLoading = state.isLoadingTrack,
                        onOpen = { showFullPlayer = true },
                        onTogglePlay = vm::togglePlayPause,
                        onNext = vm::playNext
                    )
                }
                NavigationBar(containerColor = Color(0xFF181818)) {
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.WAVE,
                        onClick = { vm.selectTab(AppTab.WAVE) },
                        icon = { Icon(Icons.Default.Waves, contentDescription = null) },
                        label = { Text("Волна") }
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.MY,
                        onClick = { vm.selectTab(AppTab.MY) },
                        icon = { Icon(Icons.Default.LibraryMusic, contentDescription = null) },
                        label = { Text("Моё") }
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.SEARCH,
                        onClick = { vm.selectTab(AppTab.SEARCH) },
                        icon = { Icon(Icons.Default.Search, contentDescription = null) },
                        label = { Text("Поиск") }
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.UNCENSORED,
                        onClick = { vm.selectTab(AppTab.UNCENSORED) },
                        icon = { Icon(Icons.Default.Shield, contentDescription = null) },
                        label = { Text("Без купюр") }
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.OFFLINE,
                        onClick = { vm.selectTab(AppTab.OFFLINE) },
                        icon = { Icon(Icons.Default.OfflinePin, contentDescription = null) },
                        label = { Text("Офлайн") }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (state.activeTab) {
                AppTab.WAVE -> WaveTab(state, vm)
                AppTab.MY -> MyLibraryTab(state, vm)
                AppTab.SEARCH -> SearchTab(state, vm)
                AppTab.UNCENSORED -> UncensoredTab(state, vm)
                AppTab.OFFLINE -> OfflineTab(state, vm) { pendingDelete = it }
            }
        }
    }
}

@Composable
private fun WaveTab(state: MainUiState, vm: PlayerViewModel) {
    if (state.account == null) {
        NeedLoginPlaceholder(
            title = "Моя волна и аккаунт Яндекс",
            subtitle = "Войдите в Яндекс ID, чтобы слушать Мою волну, ваши плейлисты и лайки — с автоматической заменой цензурированных треков.",
            onLogin = { vm.openAuthDialog(true) }
        )
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Моя волна", style = MaterialTheme.typography.titleMedium, color = Color.White)
            Row {
                OutlinedButton(onClick = { vm.loadWave(append = false) }) {
                    Text("Обновить")
                }
                if (state.waveTracks.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { vm.playQueue(state.waveTracks, 0) },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentAmber, contentColor = Color.Black)
                    ) {
                        Text("Слушать")
                    }
                }
            }
        }
        if (state.isLoadingList) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AccentAmber)
        }
        TrackList(
            tracks = state.waveTracks,
            currentTrackId = state.currentTrack?.id,
            onPlay = { idx -> vm.playQueue(state.waveTracks, idx) },
            onDownload = vm::downloadTrack
        )
    }
}

@Composable
private fun MyLibraryTab(state: MainUiState, vm: PlayerViewModel) {
    if (state.account == null) {
        NeedLoginPlaceholder(
            title = "Ваша коллекция",
            subtitle = "Войдите в Яндекс ID для доступа к «Мне нравится» и плейлистам.",
            onLogin = { vm.openAuthDialog(true) }
        )
        return
    }

    val selected = state.selectedPlaylist
    if (selected != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.openPlaylist(null) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White)
                }
                Text(
                    selected.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
            }
            if (state.isLoadingList) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AccentAmber)
            TrackList(
                tracks = state.playlistTracks,
                currentTrackId = state.currentTrack?.id,
                onPlay = { idx -> vm.playQueue(state.playlistTracks, idx) },
                onDownload = vm::downloadTrack
            )
        }
        return
    }

    var showPlaylists by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssistChip(
                onClick = { showPlaylists = false },
                label = { Text("Мне нравится (${state.likedTracks.size})") }
            )
            AssistChip(
                onClick = { showPlaylists = true },
                label = { Text("Плейлисты (${state.playlists.size})") }
            )
        }
        if (state.isLoadingList) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AccentAmber)
        if (showPlaylists) {
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(state.playlists) { _, pl ->
                    PlaylistRow(pl) { vm.openPlaylist(pl) }
                }
            }
        } else {
            TrackList(
                tracks = state.likedTracks,
                currentTrackId = state.currentTrack?.id,
                onPlay = { idx -> vm.playQueue(state.likedTracks, idx) },
                onDownload = vm::downloadTrack
            )
        }
    }
}

@Composable
private fun SearchTab(state: MainUiState, vm: PlayerViewModel) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = vm::search,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            placeholder = { Text("Трек, исполнитель или ссылка music.yandex.ru") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true
        )
        if (state.isLoadingList) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AccentAmber)
        TrackList(
            tracks = state.searchResults,
            currentTrackId = state.currentTrack?.id,
            onPlay = { idx -> vm.playQueue(state.searchResults, idx) },
            onDownload = vm::downloadTrack
        )
    }
}

@Composable
private fun UncensoredTab(state: MainUiState, vm: PlayerViewModel) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "Каталог «Без купюр» (${state.uncensoredCount} треков из 8 баз)",
            style = MaterialTheme.typography.titleSmall,
            color = Color.LightGray,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        TrackList(
            tracks = state.uncensoredList,
            currentTrackId = state.currentTrack?.id,
            onPlay = { idx -> vm.playQueue(state.uncensoredList, idx) },
            onDownload = vm::downloadTrack
        )
    }
}

@Composable
private fun OfflineTab(state: MainUiState, vm: PlayerViewModel, onDelete: (Track) -> Unit) {
    if (state.offlineTracks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Нет сохранённых треков", color = Color.Gray)
        }
        return
    }
    TrackList(
        tracks = state.offlineTracks,
        currentTrackId = state.currentTrack?.id,
        onPlay = { idx -> vm.playQueue(state.offlineTracks, idx) },
        onDelete = onDelete
    )
}

@Composable
private fun NeedLoginPlaceholder(title: String, subtitle: String, onLogin: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = Color.Gray)
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onLogin,
            colors = ButtonDefaults.buttonColors(containerColor = AccentAmber, contentColor = Color.Black)
        ) {
            Text("Войти через Яндекс ID")
        }
    }
}

@Composable
private fun PlaylistRow(pl: PlaylistItem, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = CardDark)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverArt(pl.coverUrl, sizeDp = 52)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(pl.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Треков: ${pl.trackCount}", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TrackList(
    tracks: List<Track>,
    currentTrackId: String?,
    onPlay: (Int) -> Unit,
    onDownload: ((Track) -> Unit)? = null,
    onDelete: ((Track) -> Unit)? = null
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }) { index, track ->
            val isCurrent = track.id == currentTrackId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCurrent) Color(0xFF2B2618) else CardDark)
                    .clickable { onPlay(index) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoverArt(track.coverUrl, sizeDp = 46)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            track.title,
                            color = if (isCurrent) AccentAmber else Color.White,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (track.isUncensored) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(UncensoredBadgeColor)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text("Без купюр", color = Color.White, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (track.artists.isNotBlank()) {
                        Text(
                            track.artists,
                            color = Color.Gray,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (onDelete != null) {
                    IconButton(onClick = { onDelete(track) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Color.Gray)
                    }
                } else if (onDownload != null) {
                    IconButton(onClick = { onDownload(track) }) {
                        Icon(
                            if (track.isDownloaded) Icons.Default.OfflinePin else Icons.Default.CloudDownload,
                            contentDescription = "Скачать",
                            tint = if (track.isDownloaded) AccentAmber else Color.Gray
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerBar(
    track: Track,
    isPlaying: Boolean,
    isLoading: Boolean,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        color = Color(0xFF232323),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Открыть плеер" }
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoverArt(track.coverUrl, sizeDp = 42)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    buildString {
                        if (track.artists.isNotBlank()) append(track.artists)
                        if (track.isUncensored) {
                            if (isNotEmpty()) append(" • ")
                            append("Без купюр")
                        }
                    },
                    color = if (track.isUncensored) AccentAmber else Color.Gray,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = AccentAmber)
            } else {
                IconButton(onClick = onTogglePlay) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Пуск/Пауза",
                        tint = Color.White
                    )
                }
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Default.SkipNext, contentDescription = "Следующий", tint = Color.White)
            }
        }
    }
}

@Composable
private fun FullPlayerSheet(
    track: Track,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMs: Long,
    durationMs: Long,
    hasAccount: Boolean,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onLike: () -> Unit,
    onDownload: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CoverArt(track.coverUrl, sizeDp = 240)
        Spacer(Modifier.height(20.dp))
        Text(track.title, style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(track.artists.ifBlank { "Яндекс Музыка" }, color = Color.Gray, style = MaterialTheme.typography.bodyMedium)
        if (track.isUncensored) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(UncensoredBadgeColor)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text("Версия без купюр", color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(Modifier.height(16.dp))
        val maxDur = durationMs.coerceAtLeast(1L).toFloat()
        Slider(
            value = positionMs.coerceIn(0L, durationMs.coerceAtLeast(0L)).toFloat(),
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..maxDur
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(positionMs), color = Color.Gray, style = MaterialTheme.typography.labelSmall)
            Text(formatTime(durationMs), color = Color.Gray, style = MaterialTheme.typography.labelSmall)
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasAccount) {
                IconButton(onClick = onLike) {
                    Icon(
                        if (track.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Лайк",
                        tint = if (track.isLiked) Color(0xFFE53935) else Color.White
                    )
                }
            }
            IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Назад", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(AccentAmber)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Color.Black, strokeWidth = 2.5.dp)
                } else {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Пауза/Пуск",
                        tint = Color.Black,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.SkipNext, contentDescription = "Вперёд", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            IconButton(onClick = onDownload) {
                Icon(
                    if (track.isDownloaded) Icons.Default.OfflinePin else Icons.Default.CloudDownload,
                    contentDescription = "Скачать",
                    tint = if (track.isDownloaded) AccentAmber else Color.White
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CoverArt(url: String?, sizeDp: Int) {
    if (url != null) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF2A2A2A))
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF2A2A2A)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.Gray)
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
