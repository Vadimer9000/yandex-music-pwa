package ru.bezkupyur.app.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
    val downloadingIds: Set<String> = emptySet(),
    val isLoadingList: Boolean = false
)

class PlayerViewModel @JvmOverloads constructor(
    application: Application,
    private val api: YandexMusicApi = YandexMusicApi(),
    private val autoStart: Boolean = true
) : AndroidViewModel(application) {
    private val authStore = AuthStore(application)
    private val catalog = UncensoredCatalog(application, api.client)
    private val offlineStore = OfflineStore(application, api.client)

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private val likedIds = HashSet<String>()
    private val controllerReady = CompletableDeferred<MediaController>()
    private var searchJob: Job? = null
    private var playbackJob: Job? = null
    private var playlistJob: Job? = null
    private var waveJob: Job? = null
    private var authJob: Job? = null
    private var catalogJob: Job? = null
    private val likingIds = HashSet<String>()

    init {
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) {
                catalog.loadFromDisk()
                catalog.allTracks() to offlineStore.getDownloadedTracks()
            }
            _state.update { it.copy(uncensoredCount = catalog.size, uncensoredList = cached.first, offlineTracks = cached.second) }
            if (autoStart) refreshCatalog()
        }
        if (autoStart) {
            connectMediaController()
            restoreAccount()
            startProgressTicker()
        }
    }

    private fun connectMediaController() {
        val ctx = getApplication<Application>()
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val future = MediaController.Builder(ctx, token).buildAsync()
        controllerFuture = future
        future.addListener({
            if (future.isCancelled) return@addListener
            runCatching {
                val ctrl = future.get()
                mediaController = ctrl
                controllerReady.complete(ctrl)
                ctrl.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _state.update { it.copy(isPlaying = isPlaying) }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        _state.update { it.copy(isLoadingTrack = false, isPlaying = false,
                            statusMessage = "Не удалось воспроизвести трек. Проверьте соединение или выберите другой") }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        _state.update { it.copy(isLoadingTrack = playbackState == Player.STATE_BUFFERING) }
                        if (playbackState == Player.STATE_ENDED) {
                            playNext()
                        }
                    }
                })
            }.onFailure {
                controllerReady.completeExceptionally(it)
                _state.update { state -> state.copy(statusMessage = "Не удалось подключить плеер") }
            }
        }, ContextCompat.getMainExecutor(ctx))
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (true) {
                val ctrl = mediaController
                if (ctrl != null && ctrl.currentMediaItem?.mediaId == _state.value.currentTrack?.id) {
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
        authJob = viewModelScope.launch {
            cancellableResult {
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
        if (authJob?.isActive == true) return
        authJob = viewModelScope.launch {
            _state.update { it.copy(showAuthDialog = false, isLoadingList = true) }
            cancellableResult {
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
        authJob?.cancel()
        waveJob?.cancel()
        playlistJob?.cancel()
        searchJob?.cancel()
        playbackJob?.cancel()
        mediaController?.pause()
        authStore.clear()
        likedIds.clear()
        _state.update {
            it.copy(
                account = null,
                searchResults = emptyList(),
                isLoadingList = false,
                isLoadingTrack = false,
                currentTrack = it.currentTrack?.copy(isLiked = false),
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
        if (catalogJob?.isActive == true) return
        catalogJob = viewModelScope.launch {
            _state.update { it.copy(isRefreshingCatalog = true) }
            val count = cancellableResult { catalog.refreshFromGitHub() }.getOrDefault(catalog.size)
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
        if (waveJob?.isActive == true) return
        waveJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingList = !append) }
            cancellableResult {
                val queueIds = if (append) _state.value.waveTracks.map { it.id } else emptyList()
                val tracks = api.getMyWave(token, queueIds).map { decorateTrack(it) }
                _state.update { state ->
                    val combined = if (append) (state.waveTracks + tracks).distinctBy { it.id } else tracks
                    val extendsQueue = append && state.currentQueue.isNotEmpty() &&
                        state.currentQueue.map { it.id } == state.waveTracks.map { it.id }
                    state.copy(waveTracks = combined, isLoadingList = false,
                        currentQueue = if (extendsQueue) (state.currentQueue + tracks).distinctBy { it.id } else state.currentQueue)
                }
            }.onFailure { e ->
                _state.update { it.copy(isLoadingList = false, statusMessage = "Волна: ${e.message}") }
            }
        }
    }

    private suspend fun loadMyLibrary(token: String, uid: String) {
        cancellableResult {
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
        playlistJob?.cancel()
        if (playlist == null) {
            _state.update { it.copy(selectedPlaylist = null, playlistTracks = emptyList(), isLoadingList = false) }
            return
        }
        val token = authStore.token ?: return
        playlistJob = viewModelScope.launch {
            _state.update { it.copy(selectedPlaylist = playlist, playlistTracks = emptyList(), isLoadingList = true) }
            cancellableResult {
                val tracks = api.getPlaylistTracks(token, playlist.uid, playlist.kind, likedIds)
                    .map { decorateTrack(it) }
                _state.update { it.copy(playlistTracks = tracks, isLoadingList = false) }
            }.onFailure { e ->
                _state.update { it.copy(isLoadingList = false, statusMessage = e.message) }
            }
        }
    }

    fun search(query: String) {
        searchJob?.cancel()
        _state.update { it.copy(searchQuery = query) }
        val q = query.trim()
        if (q.isEmpty()) {
            _state.update { it.copy(searchResults = emptyList(), isLoadingList = false) }
            return
        }
        searchJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingList = true) }
            delay(300)
            val token = authStore.token
            val directId = extractYandexTrackId(q)
            val localMatches = catalog.searchLocal(q, 50).map { decorateTrack(it) }
            val remoteMatches = if (token != null) {
                cancellableResult {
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
                cancellableResult { api.getTracksByIds(token, listOf(id), likedIds).firstOrNull() }.getOrNull()
            } else null
            val track = decorateTrack(trackFromApi ?: catalog.get(id) ?: Track(id = id, title = "Трек $id", artists = ""))
            playQueue(listOf(track), 0)
        }
    }

    fun playQueue(queue: List<Track>, index: Int) {
        if (index !in queue.indices) return
        val decorated = queue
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
        if (_state.value.isLoadingTrack) return
        if (ctrl.playerError != null) {
            playAtIndex(_state.value.currentIndex)
        } else if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceIn(0, _state.value.durationMs.coerceAtLeast(0)))
    }

    fun toggleLike(track: Track) {
        val token = authStore.token ?: return
        val uid = authStore.uid ?: return
        if (!likingIds.add(track.id)) return
        val newLiked = track.id !in likedIds
        viewModelScope.launch {
            cancellableResult {
                api.setLike(token, uid, track.id, newLiked)
                if (authStore.token != token) {
                    likingIds.remove(track.id)
                    return@launch
                }
                if (newLiked) likedIds.add(track.id) else likedIds.remove(track.id)
                _state.update { state ->
                    state.copy(
                        currentTrack = state.currentTrack?.let { if (it.id == track.id) it.copy(isLiked = newLiked) else it },
                        waveTracks = state.waveTracks.map { decorateTrack(it) },
                        likedTracks = if (newLiked) (listOf(decorateTrack(track)) + state.likedTracks).distinctBy { it.id }
                            else state.likedTracks.filterNot { it.id == track.id },
                        playlistTracks = state.playlistTracks.map { decorateTrack(it) },
                        searchResults = state.searchResults.map { decorateTrack(it) }
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(statusMessage = "Не удалось изменить отметку «Мне нравится»") }
            }
            likingIds.remove(track.id)
        }
    }

    fun downloadTrack(track: Track) {
        if (track.id in _state.value.downloadingIds || offlineStore.isDownloaded(track.id)) return
        _state.update { it.copy(downloadingIds = it.downloadingIds + track.id) }
        viewModelScope.launch {
            _state.update { it.copy(statusMessage = "Скачивание: ${track.title}...") }
            cancellableResult {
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
                _state.update { it.copy(statusMessage = "Не удалось сохранить трек. Проверьте сеть и свободное место") }
            }
            _state.update { it.copy(downloadingIds = it.downloadingIds - track.id) }
        }
    }

    fun deleteOffline(trackId: String) {
        viewModelScope.launch {
            cancellableResult { withContext(Dispatchers.IO) { offlineStore.deleteTrack(trackId) } }
                .onSuccess { _state.update { state -> state.copy(
                    offlineTracks = offlineStore.getDownloadedTracks(),
                    currentTrack = state.currentTrack?.let { if (it.id == trackId) it.copy(isDownloaded = false) else it }
                ) } }
                .onFailure { _state.update { state -> state.copy(statusMessage = "Не удалось удалить загрузку") } }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    private fun playAtIndex(index: Int) {
        val track = _state.value.currentQueue.getOrNull(index)?.let(::decorateTrack) ?: return
        playbackJob?.cancel()
        mediaController?.pause()
        playbackJob = viewModelScope.launch {
            _state.update { it.copy(currentTrack = track, isLoadingTrack = true, positionMs = 0, durationMs = track.durationMs) }
            cancellableResult {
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
                val ctrl = withTimeoutOrNull(10_000) { controllerReady.await() }
                    ?: error("Плеер не ответил. Попробуйте запустить трек снова")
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
        return cancellableResult { api.resolveYandexAudioUrl(token, track.id) }.getOrNull()
    }

    private fun decorateTrack(track: Track): Track {
        val unc = catalog.enrich(track)
        return unc.copy(
            isLiked = track.id in likedIds,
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

    private inline fun <T> cancellableResult(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override fun onCleared() {
        controllerReady.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
