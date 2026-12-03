package ru.bezkupyur.app.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.bezkupyur.app.data.AccountInfo
import ru.bezkupyur.app.data.AuthStore
import ru.bezkupyur.app.data.OfflineStore
import ru.bezkupyur.app.data.PlaylistItem
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.UncensoredCatalog
import ru.bezkupyur.app.data.YandexMusicApi
import ru.bezkupyur.app.player.PlaybackService

enum class AppTab { WAVE, MY, SEARCH, UNCENSORED, OFFLINE }

data class MainUiState(
    val activeTab: AppTab = AppTab.WAVE,
    val account: AccountInfo? = null,
    val showAuthDialog: Boolean = false,
    val isRefreshingCatalog: Boolean = false,
    val uncensoredCount: Int = 0,
    val waveTracks: List<Track> = emptyList(),
    val likedTracks: List<Track> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    val selectedPlaylist: PlaylistItem? = null,
    val playlistTracks: List<Track> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<Track> = emptyList(),
    val uncensoredList: List<Track> = emptyList(),
    val offlineTracks: List<Track> = emptyList(),
    val currentQueue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isLoadingTrack: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val statusMessage: String? = null,
    val isLoadingList: Boolean = false
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val api = YandexMusicApi()
    private val authStore = AuthStore(application)
    private val catalog = UncensoredCatalog(application, api.client)
    private val offlineStore = OfflineStore(application, api.client)

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private val likedIds = HashSet<String>()

    init {
        val cachedCount = catalog.loadFromDisk()
        _state.update {
            it.copy(
                uncensoredCount = cachedCount,
                uncensoredList = catalog.allTracks(),
                offlineTracks = offlineStore.getDownloadedTracks()
            )
        }
        connectMediaController()
        refreshCatalog()
        restoreAccount()
        startProgressTicker()
    }

    private fun connectMediaController() {
        val ctx = getApplication<Application>()
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val future = MediaController.Builder(ctx, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val ctrl = future.get()
                mediaController = ctrl
                ctrl.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _state.update { it.copy(isPlaying = isPlaying) }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) {
                            playNext()
                        }
                    }
                })
            }
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (true) {
                val ctrl = mediaController
                if (ctrl != null) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L } ?: (_state.value.currentTrack?.durationMs ?: 0L)
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            isPlaying = ctrl.isPlaying
                        )
                    }
                }
                delay(500)
            }
        }
    }

    private fun restoreAccount() {
        val token = authStore.token ?: return
        viewModelScope.launch {
            runCatching {
                val info = api.getAccountStatus(token)
                authStore.saveAccount(token, info)
                _state.update { it.copy(account = info) }
                loadMyLibrary(token, info.uid)
                loadWave()
            }.onFailure {
                _state.update { it.copy(statusMessage = "Сессия Яндекс устарела — войдите заново") }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _state.update { it.copy(activeTab = tab) }
        if (tab == AppTab.OFFLINE) {
            _state.update { it.copy(offlineTracks = offlineStore.getDownloadedTracks()) }
        }
    }

    fun openAuthDialog(show: Boolean) {
        _state.update { it.copy(showAuthDialog = show) }
    }

    fun onTokenReceived(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(showAuthDialog = false, isLoadingList = true) }
            runCatching {
                val info = api.getAccountStatus(clean)
                authStore.saveAccount(clean, info)
                _state.update {
                    it.copy(
                        account = info,
                        statusMessage = "Вход выполнен: ${info.displayName}"
                    )
                }
                loadMyLibrary(clean, info.uid)
                loadWave()
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        isLoadingList = false,
                        statusMessage = "Ошибка входа: ${e.message}"
                    )
                }
            }
        }
    }

    fun logout() {
        authStore.clear()
        likedIds.clear()
        _state.update {
            it.copy(
                account = null,
                waveTracks = emptyList(),
                likedTracks = emptyList(),
                playlists = emptyList(),
                selectedPlaylist = null,
                playlistTracks = emptyList(),
                statusMessage = "Вы вышли из аккаунта Яндекс"
            )
        }
    }

    fun refreshCatalog() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshingCatalog = true) }
            val count = runCatching { catalog.refreshFromGitHub() }.getOrDefault(catalog.size)
            _state.update { state ->
                state.copy(
                    isRefreshingCatalog = false,
                    uncensoredCount = count,
                    uncensoredList = catalog.allTracks().map { decorateTrack(it) },
                    waveTracks = state.waveTracks.map { decorateTrack(it) },
                    likedTracks = state.likedTracks.map { decorateTrack(it) },
                    playlistTracks = state.playlistTracks.map { decorateTrack(it) },
                    searchResults = state.searchResults.map { decorateTrack(it) }
                )
            }
        }
    }

    fun loadWave(append: Boolean = false) {
        val token = authStore.token ?: return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingList = !append) }
            runCatching {
                val queueIds = if (append) _state.value.waveTracks.map { it.id } else emptyList()
                val tracks = api.getMyWave(token, queueIds).map { decorateTrack(it) }
                _state.update { state ->
                    val combined = if (append) (state.waveTracks + tracks).distinctBy { it.id } else tracks
                    state.copy(waveTracks = combined, isLoadingList = false)
                }
            }.onFailure { e ->
                _state.update { it.copy(isLoadingList = false, statusMessage = "Волна: ${e.message}") }
            }
        }
    }

    private suspend fun loadMyLibrary(token: String, uid: String) {
        runCatching {
            val ids = api.getLikedTrackIds(token, uid)
            likedIds.clear()
            likedIds.addAll(ids)
            val liked = api.getTracksByIds(token, ids.take(150), likedIds).map { decorateTrack(it) }
            val playlists = api.getPlaylists(token, uid)
            _state.update {
                it.copy(
                    likedTracks = liked,
                    playlists = playlists,
                    isLoadingList = false
                )
            }
        }.onFailure {
            _state.update { it.copy(isLoadingList = false) }
        }
    }

    fun openPlaylist(playlist: PlaylistItem?) {
        if (playlist == null) {
            _state.update { it.copy(selectedPlaylist = null, playlistTracks = emptyList()) }
            return
        }
        val token = authStore.token ?: return
        viewModelScope.launch {
            _state.update { it.copy(selectedPlaylist = playlist, isLoadingList = true) }
            runCatching {
                val tracks = api.getPlaylistTracks(token, playlist.uid, playlist.kind, likedIds)
                    .map { decorateTrack(it) }
                _state.update { it.copy(playlistTracks = tracks, isLoadingList = false) }
            }.onFailure { e ->
                _state.update { it.copy(isLoadingList = false, statusMessage = e.message) }
            }
        }
    }

    fun search(query: String) {
        _state.update { it.copy(searchQuery = query) }
        val q = query.trim()
        if (q.isEmpty()) {
            _state.update { it.copy(searchResults = emptyList()) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoadingList = true) }
            val token = authStore.token
            val directId = extractYandexTrackId(q)
            val localMatches = catalog.searchLocal(q, 50).map { decorateTrack(it) }
            val remoteMatches = if (token != null) {
                runCatching {
                    if (directId != null) {
                        api.getTracksByIds(token, listOf(directId), likedIds)
                    } else {
                        api.searchTracks(token, q, likedIds)
                    }
                }.getOrDefault(emptyList()).map { decorateTrack(it) }
            } else {
                emptyList()
            }
            val combined = (remoteMatches + localMatches).distinctBy { it.id }
            _state.update { it.copy(searchResults = combined, isLoadingList = false) }
        }
    }

    fun openSharedText(text: String) {
        val id = extractYandexTrackId(text) ?: run {
            selectTab(AppTab.SEARCH)
            search(text)
            return
        }
        viewModelScope.launch {
            val token = authStore.token
            val trackFromApi = if (token != null) {
                runCatching { api.getTracksByIds(token, listOf(id), likedIds).firstOrNull() }.getOrNull()
            } else null
            val track = decorateTrack(trackFromApi ?: catalog.get(id) ?: Track(id = id, title = "Трек $id", artists = ""))
            playQueue(listOf(track), 0)
        }
    }

    fun playQueue(queue: List<Track>, index: Int) {
        if (index !in queue.indices) return
        val decorated = queue.map { decorateTrack(it) }
        _state.update { it.copy(currentQueue = decorated, currentIndex = index) }
        playAtIndex(index)
    }

    fun playNext() {
        val state = _state.value
        val next = state.currentIndex + 1
        if (next in state.currentQueue.indices) {
            _state.update { it.copy(currentIndex = next) }
            playAtIndex(next)
            if (state.activeTab == AppTab.WAVE && next >= state.currentQueue.size - 3) {
                loadWave(append = true)
            }
        }
    }

    fun playPrevious() {
        val state = _state.value
        val ctrl = mediaController
        if (ctrl != null && ctrl.currentPosition > 4000L) {
            ctrl.seekTo(0L)
            return
        }
        val prev = state.currentIndex - 1
        if (prev in state.currentQueue.indices) {
            _state.update { it.copy(currentIndex = prev) }
            playAtIndex(prev)
        }
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs)
    }

    fun toggleLike(track: Track) {
        val token = authStore.token ?: return
        val uid = authStore.uid ?: return
        val newLiked = track.id !in likedIds
        viewModelScope.launch {
            runCatching {
                api.setLike(token, uid, track.id, newLiked)
                if (newLiked) likedIds.add(track.id) else likedIds.remove(track.id)
                _state.update { state ->
                    state.copy(
                        currentTrack = state.currentTrack?.let { if (it.id == track.id) it.copy(isLiked = newLiked) else it },
                        waveTracks = state.waveTracks.map { decorateTrack(it) },
                        likedTracks = state.likedTracks.map { decorateTrack(it) },
                        playlistTracks = state.playlistTracks.map { decorateTrack(it) },
                        searchResults = state.searchResults.map { decorateTrack(it) }
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(statusMessage = "Лайк: ${e.message}") }
            }
        }
    }

    fun downloadTrack(track: Track) {
        viewModelScope.launch {
            _state.update { it.copy(statusMessage = "Скачивание: ${track.title}...") }
            runCatching {
                val url = resolvePlayableUrl(track)
                    ?: throw IllegalStateException("Нет доступного источника аудио")
                offlineStore.downloadTrack(track, url)
                _state.update { state ->
                    state.copy(
                        offlineTracks = offlineStore.getDownloadedTracks(),
                        currentTrack = state.currentTrack?.let { if (it.id == track.id) it.copy(isDownloaded = true) else it },
                        statusMessage = "Сохранено офлайн: ${track.title}"
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(statusMessage = "Ошибка загрузки: ${e.message}") }
            }
        }
    }

    fun deleteOffline(trackId: String) {
        offlineStore.deleteTrack(trackId)
        _state.update { it.copy(offlineTracks = offlineStore.getDownloadedTracks()) }
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    private fun playAtIndex(index: Int) {
        val track = _state.value.currentQueue.getOrNull(index) ?: return
        viewModelScope.launch {
            _state.update { it.copy(currentTrack = track, isLoadingTrack = true) }
            runCatching {
                val uri = resolvePlayableUri(track)
                    ?: throw IllegalStateException("Трек недоступен (войдите в Яндекс ID или выберите трек из базы «Без купюр»)")
                val metadata = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artists)
                    .setAlbumTitle(if (track.isUncensored) "Без купюр" else "Яндекс Музыка")
                    .apply {
                        track.coverUrl?.let { setArtworkUri(Uri.parse(it)) }
                    }
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(uri)
                    .setMediaMetadata(metadata)
                    .build()
                val ctrl = mediaController ?: throw IllegalStateException("Плеер ещё инициализируется")
                ctrl.setMediaItem(mediaItem)
                ctrl.prepare()
                ctrl.play()
                _state.update { it.copy(isLoadingTrack = false) }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        isLoadingTrack = false,
                        statusMessage = e.message ?: "Ошибка воспроизведения"
                    )
                }
            }
        }
    }

    private suspend fun resolvePlayableUri(track: Track): Uri? {
        if (offlineStore.isDownloaded(track.id)) {
            return Uri.fromFile(offlineStore.trackFile(track.id))
        }
        val url = resolvePlayableUrl(track) ?: return null
        return Uri.parse(url)
    }

    private suspend fun resolvePlayableUrl(track: Track): String? {
        val enriched = decorateTrack(track)
        if (enriched.isUncensored && enriched.uncensoredUrls.isNotEmpty()) {
            val working = catalog.findWorkingAudioUrl(enriched.uncensoredUrls)
            if (working != null) return working
        }
        val token = authStore.token ?: return null
        return runCatching { api.resolveYandexAudioUrl(token, track.id) }.getOrNull()
    }

    private fun decorateTrack(track: Track): Track {
        val unc = catalog.enrich(track)
        return unc.copy(
            isLiked = track.id in likedIds || unc.isLiked,
            isDownloaded = offlineStore.isDownloaded(track.id)
        )
    }

    private fun extractYandexTrackId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.all { it.isDigit() } && trimmed.isNotEmpty()) return trimmed
        val match = Regex("""https?://music\.yandex\.(?:ru|com|kz|by|uz)/(?:album/\d+/)?track/(\d+)""")
            .find(trimmed)
        return match?.groupValues?.getOrNull(1)
    }

    override fun onCleared() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
