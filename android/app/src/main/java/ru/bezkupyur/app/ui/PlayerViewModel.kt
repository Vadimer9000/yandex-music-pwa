package ru.bezkupyur.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import ru.bezkupyur.app.data.WaveStation
import ru.bezkupyur.app.data.WaveSettings
import ru.bezkupyur.app.data.WaveRotor
import ru.bezkupyur.app.data.AccountInfo
import ru.bezkupyur.app.data.ArtistRef
import ru.bezkupyur.app.data.AuthStore
import ru.bezkupyur.app.data.LastPlaybackStore
import ru.bezkupyur.app.data.OfflineStore
import ru.bezkupyur.app.data.PlaylistItem
import ru.bezkupyur.app.data.SearchArtist
import ru.bezkupyur.app.data.ListeningStore
import ru.bezkupyur.app.data.mergeSearchTracks
import ru.bezkupyur.app.data.rankArtistTracks
import ru.bezkupyur.app.data.canAutomaticallyDownload
import ru.bezkupyur.app.data.AlbumRef
import ru.bezkupyur.app.data.YandexMusicLink
import ru.bezkupyur.app.data.YandexTrackLink
import ru.bezkupyur.app.data.AlbumVolume
import ru.bezkupyur.app.data.SearchAlbum
import ru.bezkupyur.app.data.SearchPage
import ru.bezkupyur.app.data.SearchSection
import ru.bezkupyur.app.data.withReferencesFrom
import ru.bezkupyur.app.data.canOpenArtist
import ru.bezkupyur.app.data.navigationArtists
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.TrackLikes
import ru.bezkupyur.app.data.UncensoredCatalog
import ru.bezkupyur.app.data.YandexMusicApi
import ru.bezkupyur.app.player.PlaybackService
import ru.bezkupyur.app.player.toMediaItem
import ru.bezkupyur.app.player.toTrack
import ru.bezkupyur.app.player.withPlayNextRequest
import ru.bezkupyur.app.player.PLAYBACK_SOURCE
import ru.bezkupyur.app.player.WAVE_QUEUE
import ru.bezkupyur.app.data.DurationCache
import ru.bezkupyur.app.data.LyricsCache
import ru.bezkupyur.app.data.AuthenticationExpiredException
import ru.bezkupyur.app.data.AppSettings
import ru.bezkupyur.app.data.SettingsStore

enum class AppTab { WAVE, MY, SEARCH, UNCENSORED, OFFLINE }

data class PlaybackProgress(val positionMs: Long = 0, val durationMs: Long = 0)

data class MainUiState(
    val activeTab: AppTab = AppTab.WAVE,
    val account: AccountInfo? = null,
    val showAuthDialog: Boolean = false,
    val isRefreshingCatalog: Boolean = false,
    val uncensoredCount: Int = 0,
    val uncensoredSourceCount: Int = 0,
    val waveStation: WaveStation = WaveStation(),
    val waveTracks: List<Track> = emptyList(),
    val likedTracks: List<Track> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    val selectedPlaylist: PlaylistItem? = null,
    val playlistTracks: List<Track> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<Track> = emptyList(),
    val searchLocalMatches: List<Track> = emptyList(),
    val searchArtists: List<SearchArtist> = emptyList(),
    val selectedArtist: SearchArtist? = null,
    val selectedAlbum: SearchAlbum? = null,
    val albumTracks: List<Track> = emptyList(),
    val albumVolumes: List<AlbumVolume> = emptyList(),
    val albumLikeLoading: Boolean = false,
    val albumLoading: Boolean = false,
    val albumError: String? = null,
    val linkedTrackId: String? = null,
    val linkNavigationId: Long = 0L,
    val linkLoading: Boolean = false,
    val artistTracks: List<Track> = emptyList(),
    val artistAllTracks: List<Track> = emptyList(),
    val artistTracksPage: Int = -1,
    val artistTracksHasMore: Boolean = false,
    val artistTracksLoading: Boolean = false,
    val artistTracksError: String? = null,
    val artistAlbums: List<SearchAlbum> = emptyList(),
    val artistSimilar: List<SearchArtist> = emptyList(),
    val artistListenCounts: Map<String, Long> = emptyMap(),
    val artistLoading: Boolean = false,
    val artistError: String? = null,
    val artistAlbumsLoading: Boolean = false,
    val artistAlbumsError: String? = null,
    val artistAlbumsPage: Int = -1,
    val artistAlbumsHasMore: Boolean = false,
    val artistSourceRanked: Boolean = false,
    val searchAlbums: List<SearchAlbum> = emptyList(),
    val searchLoadingSections: Set<SearchSection> = emptySet(),
    val searchErrors: Map<SearchSection, String> = emptyMap(),
    val searchPages: Map<SearchSection, Int> = emptyMap(),
    val searchTotals: Map<SearchSection, Int?> = emptyMap(),
    val searchHasMore: Set<SearchSection> = emptySet(),
    val uncensoredList: List<Track> = emptyList(),
    val catalogTracks: List<Track> = emptyList(),
    val catalogQuery: String = "",
    val offlineTracks: List<Track> = emptyList(),
    val offlineBytes: Long = 0L,
    val historyTracks: List<Track> = emptyList(),
    val currentQueue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isWaveQueue: Boolean = false,
    val playbackSource: String = "Без купюр",
    val hasNextTrack: Boolean = false,
    val hasPreviousTrack: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val lyricsTrackId: String? = null,
    val lyricsText: String? = null,
    val lyricsFormat: String? = null,
    val lyricsLoading: Boolean = false,
    val lyricsError: String? = null,
    val lyricsUnavailable: String? = null,
    val isLoadingTrack: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val statusMessage: String? = null,
    val downloadingIds: Set<String> = emptySet(),
    val settings: AppSettings = AppSettings(),
    val pendingWaveSettings: WaveSettings? = null,
    val isLoadingWave: Boolean = false,
    val waveError: String? = null,
    val isLoadingLibrary: Boolean = false,
    val isLoadingList: Boolean = false
)

class PlayerViewModel @JvmOverloads constructor(
    application: Application,
    private val api: YandexMusicApi = YandexMusicApi(),
    private val autoStart: Boolean = true
) : AndroidViewModel(application) {
    private val durations = DurationCache(application)
    private val listeningStore = ListeningStore(application)
    private var listenSeconds = 0.0
    private var listenRecorded = false
    private var artistJob: Job? = null
    private var artistTracksJob: Job? = null
    private var artistSimilarJob: Job? = null
    private var artistLikeJob: Job? = null
    private var albumJob: Job? = null
    private var albumLikeJob: Job? = null
    private var artistAlbumsJob: Job? = null
    private var catalogSearchJob: Job? = null
    private var metadataJob: Job? = null
    private var lyricsJob: Job? = null
    private var referenceJob: Job? = null
    private var referenceTrackId: String? = null
    private val recoveredReferences = mutableMapOf<String, Track>()
    private val authStore = AuthStore(application)
    private val settingsStore = SettingsStore(application)
    private val lastPlaybackStore = LastPlaybackStore(application)
    private val catalog = UncensoredCatalog(application, api.client)
    private val offlineStore = OfflineStore(application, api.client)
    private val lyricsCache = LyricsCache(application)

    private val _state = MutableStateFlow(MainUiState(settings = settingsStore.settings))
    val state: StateFlow<MainUiState> = _state.asStateFlow()
    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: Player? = null
    private var playerListener: Player.Listener? = null
    private val trackLikes = TrackLikes.get(application)
    private val likedIds: Set<String> get() = trackLikes.state.value.ids
    private val likedArtistIds = HashSet<String>()
    private val controllerReady = CompletableDeferred<Player>()
    private var searchJob: Job? = null
    private val searchMoreJobs = mutableMapOf<SearchSection, Job>()
    private var playbackJob: Job? = null
    private var playlistJob: Job? = null
    private var waveJob: Job? = null
    private var waveRequestId = 0L
    private val waveSettingsMutex = Mutex()
    private var authJob: Job? = null
    private var catalogJob: Job? = null
    private val downloadJobs = mutableSetOf<Job>()
    private val downloadSemaphore = Semaphore(3)
    private val autoDownloadMutex = Mutex()
    private var downloadedIds: Set<String> = emptySet()
    private var offlineByCanonicalId: Map<String, Track> = emptyMap()
    private var sharedJob: Job? = null
    private var pendingMusicLink: YandexMusicLink? = null
    private var wavePlaying: Track? = null
    private var wavePlayingStation: WaveStation? = null
    private var playedSeconds = 0.0
    private var lastTick = android.os.SystemClock.elapsedRealtime()
    private fun feedback(type: String, track: Track? = null, seconds: Double = 0.0, station: WaveStation = _state.value.waveStation) {
        if (_state.value.settings.offlineMode) return
        val token = authStore.token ?: return
        viewModelScope.launch {
            cancellableResult { api.sendWaveFeedback(token, station.id, track?.rotorBatchId ?: station.batchId,
                WaveRotor.feedback(type, track?.originalYandexTrackId, seconds)) }
                .onFailure { if (it is AuthenticationExpiredException) reportError(it, "Сессия истекла") }
        }
    }
    private fun finishWaveTrack(finished: Boolean) {
        wavePlaying?.let { feedback(if (finished) "trackFinished" else "skip", it, playedSeconds, wavePlayingStation ?: _state.value.waveStation) }
        wavePlaying = null
        playedSeconds = 0.0
    }


    private var autoPlayBluetoothDone = false

    private fun isBluetoothHeadphones(device: AudioDeviceInfo): Boolean =
        isBluetoothHeadphoneDeviceType(device.type)

    private fun isBluetoothAudioConnected(): Boolean {
        val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any(::isBluetoothHeadphones)
    }

    private fun maybeAutoPlayBluetooth() {
        if (!autoStart || autoPlayBluetoothDone) return
        val current = _state.value
        if (!current.settings.autoPlayBluetooth || current.isPlaying || current.isLoadingTrack) return
        if (!isBluetoothAudioConnected()) return
        val ctrl = mediaController ?: return
        if (ctrl.currentMediaItem != null) {
            autoPlayBluetoothDone = true
            if (ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
            ctrl.play()
            return
        }
        val saved = lastPlaybackStore.load() ?: return
        val playable = if (current.settings.offlineMode) {
            val selected = saved.currentTrack ?: return
            if (!offlineStore.isDownloaded(selected.id)) return
            val filtered = saved.queue.filter { offlineStore.isDownloaded(it.id) }
            val index = saved.queue.take(saved.currentIndex).count { offlineStore.isDownloaded(it.id) }
            if (filtered.isEmpty() || index !in filtered.indices) return
            saved.copy(queue = filtered, currentIndex = index)
        } else saved
        autoPlayBluetoothDone = true
        ctrl.setMediaItems(
            playable.queue.map { decorateTrack(it).toMediaItem(playable.isWaveQueue, playable.source) },
            playable.currentIndex,
            playable.positionMs
        )
        ctrl.prepare()
        ctrl.play()
        syncControllerQueue(ctrl)
    }

    private fun indexOfflineTracks(tracks: List<Track>) {
        downloadedIds = tracks.map { it.id }.toSet()
        offlineByCanonicalId = tracks.associateBy(::canonicalTrackId)
    }

    init {
        api.offlineMode = settingsStore.settings.offlineMode
        observeTrackLikes()
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) {
                catalog.loadFromDisk()
                Triple(catalog.allTracks(), offlineStore.getDownloadedTracks(), offlineStore.totalBytes())
            }
            indexOfflineTracks(cached.second)
            val loaded = cached.first.map(::decorateTrack)
            _state.update { it.copy(uncensoredCount = catalog.size, catalogTracks = loaded,
                uncensoredSourceCount = catalog.activeSourceCount, offlineBytes = cached.third,
                uncensoredList = if (it.catalogQuery.isBlank()) loaded else it.uncensoredList,
                offlineTracks = cached.second.map(::decorateTrack)) }
            if (_state.value.catalogQuery.isNotBlank()) filterCatalog(_state.value.catalogQuery)
            if (autoStart && !_state.value.settings.offlineMode) refreshCatalog()
        }
        if (autoStart) {
            connectMediaController()
            if (!_state.value.settings.offlineMode) restoreAccount()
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
                attachPlayer(ctrl)
            }.onFailure {
                controllerReady.completeExceptionally(it)
                _state.update { state -> state.copy(statusMessage = "Не удалось подключить плеер") }
            }
        }, ContextCompat.getMainExecutor(ctx))
    }

    // The service owns the player; the ViewModel only observes and edits its timeline.
    internal fun attachPlayer(ctrl: Player) {
        playerListener?.let { mediaController?.removeListener(it) }
        mediaController = ctrl
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                listenSeconds = 0.0
                listenRecorded = false
                lastTick = android.os.SystemClock.elapsedRealtime()
                finishWaveTrack(reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
                syncControllerQueue(ctrl)
                if (mediaItem?.mediaMetadata?.extras?.getBoolean(WAVE_QUEUE) == true) {
                    wavePlaying = mediaItem.toTrack()
                    wavePlayingStation = _state.value.waveStation
                    lastTick = android.os.SystemClock.elapsedRealtime()
                    feedback("trackStarted", wavePlaying)
                    if (ctrl.mediaItemCount - ctrl.currentMediaItemIndex <= 3) loadWave(append = true)
                }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                syncControllerQueue(player)
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                syncControllerQueue(ctrl)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.update { it.copy(isLoadingTrack = false, isPlaying = false,
                    statusMessage = "Не удалось воспроизвести трек. Проверьте соединение или выберите другой") }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update { it.copy(isLoadingTrack = playbackState == Player.STATE_BUFFERING) }
                if (playbackState == Player.STATE_ENDED) finishWaveTrack(true)
            }
        }
        playerListener = listener
        ctrl.addListener(listener)
        syncControllerQueue(ctrl)
        controllerReady.complete(ctrl)
        maybeAutoPlayBluetooth()
    }

    private fun syncControllerQueue(ctrl: Player) {
        val queue = (0 until ctrl.mediaItemCount).map { decorateTrack(ctrl.getMediaItemAt(it).toTrack()) }
        val current = queue.getOrNull(ctrl.currentMediaItemIndex)
        val old = _state.value
        val history = if (current != null && current.id != old.currentTrack?.id)
            (listOf(current) + old.historyTracks.filterNot { it.id == current.id }).take(50)
        else old.historyTracks
        val isWave = ctrl.currentMediaItem?.mediaMetadata?.extras?.getBoolean(WAVE_QUEUE) == true
        val restoredSource = ctrl.currentMediaItem?.mediaMetadata?.extras?.getString(PLAYBACK_SOURCE)
            ?.takeIf(String::isNotBlank)
        _progress.value = PlaybackProgress(ctrl.currentPosition.coerceAtLeast(0),
            ctrl.duration.takeIf { it > 0 } ?: current?.durationMs ?: 0)
        _state.update { it.copy(currentQueue = queue, currentIndex = if (queue.isEmpty()) -1 else ctrl.currentMediaItemIndex,
            isWaveQueue = isWave,
            playbackSource = restoredSource ?: it.playbackSource,
            currentTrack = current, positionMs = ctrl.currentPosition.coerceAtLeast(0),
            durationMs = ctrl.duration.takeIf { d -> d > 0 } ?: current?.durationMs ?: 0,
            isPlaying = ctrl.isPlaying, isLoadingTrack = ctrl.playbackState == Player.STATE_BUFFERING,
            hasNextTrack = ctrl.hasNextMediaItem(), hasPreviousTrack = ctrl.hasPreviousMediaItem(),
            shuffleEnabled = ctrl.shuffleModeEnabled, repeatMode = ctrl.repeatMode, historyTracks = history,
            waveTracks = if (isWave) queue else it.waveTracks) }
        restoreCurrentReferences(current)
    }

    private fun restoreCurrentReferences(track: Track?) {
        val id = track?.let(::canonicalTrackId)
        if (id != referenceTrackId) {
            referenceJob?.cancel()
            referenceTrackId = null
        }
        if (track == null || (track.navigationArtists().isNotEmpty() && track.albumRefs.isNotEmpty()) ||
            _state.value.settings.offlineMode) return
        val token = authStore.token ?: return
        if (referenceTrackId == id) return
        referenceTrackId = id
        referenceJob = viewModelScope.launch {
            // A failed lookup leaves playback available and navigation disabled.
            cancellableResult {
                val remote = api.getTracksByIds(token, listOf(canonicalTrackId(track)))
                    .firstOrNull { canonicalTrackId(it) == canonicalTrackId(track) }
                    ?: return@cancellableResult
                if (authStore.token != token) return@cancellableResult
                val restored = track.withReferencesFrom(remote)
                recoveredReferences[canonicalTrackId(track)] = restored
                if (catalog.get(remote.id) != null) cancellableResult { catalog.updateMetadata(listOf(remote)) }
                cancellableResult { withContext(Dispatchers.IO) { offlineStore.updateReferences(restored) } }
                val ctrl = mediaController
                if (ctrl != null) {
                    for (index in 0 until ctrl.mediaItemCount) {
                        val item = ctrl.getMediaItemAt(index)
                        val queued = item.toTrack()
                        val updated = queued.withReferencesFrom(restored)
                        if (updated != queued) ctrl.replaceMediaItem(index,
                            item.buildUpon().setMediaMetadata(
                                updated.toMediaItem(
                                    item.mediaMetadata.extras?.getBoolean(WAVE_QUEUE) == true,
                                    item.mediaMetadata.extras?.getString(PLAYBACK_SOURCE)
                                ).mediaMetadata).build())
                    }
                    syncControllerQueue(ctrl)
                }
                _state.update { state -> state.copy(
                    currentTrack = state.currentTrack?.let(::decorateTrack),
                    currentQueue = state.currentQueue.map(::decorateTrack),
                    offlineTracks = state.offlineTracks.map(::decorateTrack),
                    historyTracks = state.historyTracks.map(::decorateTrack)) }
            }
        }
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            while (true) {
                val ctrl = mediaController
                val now = android.os.SystemClock.elapsedRealtime()
                if (ctrl?.isPlaying == true && !listenRecorded) {
                    listenSeconds += ((now - lastTick) / 1000.0).coerceIn(0.0, 1.0)
                    if (listenSeconds >= 30.0) {
                        _state.value.currentTrack?.let { listeningStore.record(canonicalTrackId(it)) }
                        listenRecorded = true
                        _state.update { state -> state.copy(artistListenCounts = listeningStore.counts()) }
                    }
                }
                if (ctrl?.isPlaying == true && wavePlaying != null) playedSeconds += (now - lastTick) / 1000.0
                lastTick = now
                if (ctrl != null && ctrl.currentMediaItem?.mediaId == _state.value.currentTrack?.id) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.takeIf { it > 0L } ?: (_state.value.currentTrack?.durationMs ?: 0L)
                    val track = _state.value.currentTrack
                    if (track != null && dur > 0 && track.durationMs != dur) {
                        durations.put(track.id, dur)
                        fun List<Track>.measured() = map { if (it.id == track.id) it.copy(durationMs = dur) else it }
                        _state.update { it.copy(currentTrack = track.copy(durationMs = dur),
                            catalogTracks = it.catalogTracks.measured(), uncensoredList = it.uncensoredList.measured(), waveTracks = it.waveTracks.measured(),
                            likedTracks = it.likedTracks.measured(), searchResults = it.searchResults.measured(),
                            playlistTracks = it.playlistTracks.measured(), offlineTracks = it.offlineTracks.measured()) }
                    }
                    _progress.value = PlaybackProgress(pos, dur)
                }
                delay(500)
            }
        }
    }

    private fun restoreAccount() {
        if (_state.value.settings.offlineMode) return
        val token = authStore.token ?: return
        authJob = viewModelScope.launch {
            cancellableResult {
                val info = api.getAccountStatus(token)
                authStore.saveAccount(token, info)
                _state.update { it.copy(account = info) }
                hydrateCatalogMetadata()
                restoreCurrentReferences(_state.value.currentTrack)
                loadWave()
                loadMyLibrary(token, info.uid)
            }.onFailure { error ->
                _state.update { it.copy(statusMessage = if (error is AuthenticationExpiredException)
                    error.message else "Не удалось загрузить аккаунт. Проверьте соединение и повторите вход") }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        closeArtist()
        _state.update { it.copy(activeTab = tab) }

    }

    fun updateSettings(settings: AppSettings) {
        val wasOffline = _state.value.settings.offlineMode
        val wasAutoPlayBluetooth = _state.value.settings.autoPlayBluetooth
        settingsStore.settings = settings
        api.offlineMode = settings.offlineMode
        _state.update {
            it.copy(settings = settings, activeTab = if (it.settings.showUncensoredTab &&
                !settings.showUncensoredTab && it.activeTab == AppTab.UNCENSORED) AppTab.WAVE else it.activeTab)
        }
        if (!wasAutoPlayBluetooth && settings.autoPlayBluetooth) {
            autoPlayBluetoothDone = false
            maybeAutoPlayBluetooth()
        }
        if (!wasOffline && settings.offlineMode) {
            closeArtist()
            authJob?.cancel()
            metadataJob?.cancel()
            referenceJob?.cancel()
            referenceTrackId = null
            waveJob?.cancel()
            playlistJob?.cancel()
            searchJob?.cancel()
            searchMoreJobs.values.forEach { it.cancel() }
            searchMoreJobs.clear()
            sharedJob?.cancel()
            catalogJob?.cancel()
            playbackJob?.cancel()
            downloadJobs.toList().forEach { it.cancel() }
            downloadJobs.clear()
            // Cancellation can wait for a blocking network call on Dispatchers.IO to finish.
            // Offline mode must clear the wave spinner immediately, before that job's finally runs.
            _state.update { it.copy(downloadingIds = emptySet(), searchLoadingSections = emptySet(),
                isLoadingList = false, isLoadingWave = false, pendingWaveSettings = null, linkLoading = false) }
            val current = _state.value
            val resumeId = current.currentTrack?.id
            val resumePositionMs = _progress.value.positionMs
            mediaController?.stop()
            resumeId?.let { if (it in downloadedIds) playQueue(current.currentQueue, current.currentIndex, resumePositionMs) }
        }
        if (wasOffline && !settings.offlineMode) {
            restoreCurrentReferences(_state.value.currentTrack)
            viewModelScope.launch {
                catalogJob?.join()
                refreshCatalog()
                if (_state.value.account == null) restoreAccount()
            }
        }
    }

    fun clearOfflineCache() {
        viewModelScope.launch {
            val activeDownloads = downloadJobs.toList()
            activeDownloads.forEach { it.cancel() }
            activeDownloads.joinAll()
            mediaController?.pause()
            val result = cancellableResult {
                withContext(Dispatchers.IO) {
                    offlineStore.clearOfflineCache()
                    lyricsCache.clear()
                }
            }
            val offline = withContext(Dispatchers.IO) { offlineStore.getDownloadedTracks() }
            val offlineBytes = withContext(Dispatchers.IO) { offlineStore.totalBytes() }
            indexOfflineTracks(offline)
            _state.update { state -> state.copy(
                offlineTracks = offline,
                offlineBytes = offlineBytes,
                currentTrack = state.currentTrack?.let(::decorateTrack),
                statusMessage = if (result.isSuccess) "Офлайн-память очищена" else "Не удалось очистить офлайн-память"
            ) }
        }
    }

    fun openAuthDialog(show: Boolean) {
        if (show && _state.value.settings.offlineMode) {
            _state.update { it.copy(statusMessage = "Выключите офлайн-режим для входа") }
            return
        }
        _state.update { it.copy(showAuthDialog = show) }
    }

    fun onTokenReceived(token: String) {
        if (_state.value.settings.offlineMode) {
            _state.update { it.copy(statusMessage = "Выключите офлайн-режим для входа") }
            return
        }
        val clean = token.trim()
        if (clean.isEmpty()) return
        if (authJob?.isActive == true) return
        authJob = viewModelScope.launch {
            _state.update { it.copy(showAuthDialog = false, isLoadingLibrary = true) }
            cancellableResult {
                val info = api.getAccountStatus(clean)
                authStore.saveAccount(clean, info)
                _state.update {
                    it.copy(
                        account = info,
                        statusMessage = "Вход выполнен: ${info.displayName}"
                    )
                }
                pendingMusicLink?.let(::openMusicLink)
                hydrateCatalogMetadata()
                restoreCurrentReferences(_state.value.currentTrack)
                loadWave()
                loadMyLibrary(clean, info.uid)
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        isLoadingLibrary = false,
                        statusMessage = "Ошибка входа: ${e.message}"
                    )
                }
            }
        }
    }

    fun logout() {
        closeArtist()
        authJob?.cancel()
        metadataJob?.cancel()
        referenceJob?.cancel()
        referenceTrackId = null
        lyricsJob?.cancel()
        catalogSearchJob?.cancel()
        waveJob?.cancel()
        playlistJob?.cancel()
        searchJob?.cancel()
        searchMoreJobs.values.forEach { it.cancel() }
        searchMoreJobs.clear()
        playbackJob?.cancel()
        sharedJob?.cancel()
        pendingMusicLink = null
        autoPlayBluetoothDone = false
        recoveredReferences.clear()
        lastPlaybackStore.clear()
        clearWebAuthCookies()
        mediaController?.let {
            it.stop()
            it.clearMediaItems()
        }
        _progress.value = PlaybackProgress()
        finishWaveTrack(false)
        authStore.clear()
        likedArtistIds.clear()
        _state.update {
            it.copy(
                account = null,
                linkLoading = false,
                pendingWaveSettings = null,
                searchResults = emptyList(), searchLocalMatches = emptyList(),
                searchArtists = emptyList(),
                searchAlbums = emptyList(),
                searchLoadingSections = emptySet(),
                searchErrors = emptyMap(),
                searchPages = emptyMap(),
                searchTotals = emptyMap(),
                searchHasMore = emptySet(),
                isLoadingList = false,
                isLoadingWave = false,
                waveError = null,
                isLoadingLibrary = false,
                isLoadingTrack = false,
                isPlaying = false,
                currentTrack = null,
                currentQueue = emptyList(),
                currentIndex = -1,
                historyTracks = emptyList(),
                isWaveQueue = false,
                playbackSource = "Без купюр",
                hasNextTrack = false,
                hasPreviousTrack = false,
                positionMs = 0L,
                durationMs = 0L,
                lyricsTrackId = null,
                lyricsText = null,
                lyricsFormat = null,
                lyricsLoading = false,
                lyricsError = null,
                lyricsUnavailable = null,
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
        if (_state.value.settings.offlineMode) {
            _state.update { it.copy(statusMessage = "Выключите офлайн-режим, чтобы обновить каталог") }
            return
        }
        if (catalogJob?.isActive == true) return
        catalogJob = viewModelScope.launch {
            _state.update { it.copy(isRefreshingCatalog = true) }
            val count = cancellableResult { catalog.refreshFromGitHub() }
                .onFailure { reportError(it, "Не удалось обновить каталог. Сохранённая база доступна") }
                .getOrDefault(catalog.size)
            val query = _state.value.catalogQuery
            val catalogTracks = withContext(Dispatchers.Default) { localSearch(query) }
            val allTracks = catalog.allTracks().map(::decorateTrack)
            _state.update { state ->
                state.copy(
                    isRefreshingCatalog = false,
                    uncensoredCount = count,
                        uncensoredSourceCount = catalog.activeSourceCount,
                    catalogTracks = allTracks,
                    uncensoredList = if (state.catalogQuery == query) catalogTracks.map(::decorateTrack) else state.uncensoredList,
                    waveTracks = state.waveTracks.map { decorateTrack(it) },
                    likedTracks = state.likedTracks.map { decorateTrack(it) },
                    playlistTracks = state.playlistTracks.map { decorateTrack(it) },
                    searchResults = state.searchResults.map { decorateTrack(it) }
                )
            }
            hydrateCatalogMetadata()
        }
    }

    private fun hydrateCatalogMetadata() {
        if (_state.value.settings.offlineMode) return
        val token = authStore.token ?: return
        if (metadataJob?.isActive == true) return
        val missing = catalog.allTracks().filter { it.durationMs <= 0 || it.coverUrl == null || it.title.startsWith("Трек ") ||
            it.artistRefs.isEmpty() || it.albumRefs.isEmpty() }
        if (missing.isEmpty()) return
        metadataJob = viewModelScope.launch {
            for (batch in missing.chunked(100)) {
                val ids = batch.map { it.id }
                val tracks = try {
                    api.getTracksByIds(token, ids)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: AuthenticationExpiredException) {
                    reportError(e, e.message ?: "Сессия истекла")
                    return@launch
                } catch (_: Exception) {
                    ids.chunked(25).flatMap { subIds ->
                        try {
                            api.getTracksByIds(token, subIds)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: AuthenticationExpiredException) {
                            reportError(e, e.message ?: "Сессия истекла")
                            return@launch
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                }
                if (tracks.isEmpty()) continue
                catalog.updateMetadata(tracks)
                val query = _state.value.catalogQuery
                val filtered = withContext(Dispatchers.Default) { localSearch(query) }
                val all = catalog.allTracks().map(::decorateTrack)
                _state.update { it.copy(catalogTracks = all,
                    uncensoredList = if (it.catalogQuery == query) filtered.map(::decorateTrack) else it.uncensoredList) }
                val ctrl = mediaController
                val item = ctrl?.currentMediaItem
                if (ctrl != null && item != null && tracks.any { it.id == item.mediaId }) {
                    catalog.get(item.mediaId)?.let { updated ->
                        // Updating metadata with the same URI preserves the loaded source and position.
                        val wave = item.mediaMetadata.extras?.getBoolean(WAVE_QUEUE) == true
                        val source = item.mediaMetadata.extras?.getString(PLAYBACK_SOURCE)
                        ctrl.replaceMediaItem(ctrl.currentMediaItemIndex,
                            decorateTrack(item.toTrack().copy(title = updated.title, artists = updated.artists)
                                .withReferencesFrom(updated)).toMediaItem(wave, source))
                    }
                }
            }
        }
    }

    fun startTrackWave(track: Track) = startWave(
        WaveStation(WaveRotor.trackStation(track.originalYandexTrackId ?: track.id), "Волна по треку: ${track.title}")
    )
    fun startArtistWave(artist: ArtistRef) = startWave(
        WaveStation(WaveRotor.artistStation(artist.id), "Волна по исполнителю: ${artist.name}")
    )
    fun startPlaylistWave(playlist: PlaylistItem? = null) {
        val uid = playlist?.uid ?: authStore.uid ?: return
        startWave(WaveStation("playlist:${uid}_${playlist?.kind ?: "3"}", "Волна по плейлисту: ${playlist?.title ?: "Мне нравится"}"))
    }
    fun startWave(station: WaveStation = WaveStation()) {
        waveJob?.cancel()
        finishWaveTrack(false)
        _state.update { it.copy(waveStation = station, waveTracks = emptyList(), activeTab = AppTab.WAVE) }
        loadWave(start = true)
    }
    fun shakeForWave(): Boolean {
        val state = _state.value
        if (!state.settings.shakeForWave || state.settings.offlineMode ||
            authStore.token == null || waveJob?.isActive == true) return false
        val personal = WaveStation()
        startWave(if (state.waveStation.id == personal.id) state.waveStation else personal)
        return true
    }
    fun updateWaveSettings(settings: WaveSettings) {
        val state = _state.value
        if (state.settings.offlineMode || authStore.token == null) return
        if (settings == state.pendingWaveSettings ||
            (state.pendingWaveSettings == null && settings == state.waveStation.settings && state.waveError == null)) return
        waveJob?.cancel()
        loadWave(settings = settings)
    }
    fun refreshWave() {
        if (_state.value.settings.offlineMode) {
            _state.update { it.copy(waveError = "Выключите офлайн-режим, чтобы обновить волну") }
            return
        }
        loadWave()
    }

    fun loadWave(append: Boolean = false, start: Boolean = false, settings: WaveSettings? = null) {
        if (_state.value.settings.offlineMode) return
        val token = authStore.token ?: return
        if (waveJob?.isActive == true) return
        val station = _state.value.waveStation
        val requestId = ++waveRequestId
        _state.update { it.copy(isLoadingWave = true, pendingWaveSettings = settings, waveError = null) }
        waveJob = viewModelScope.launch {
            try {
                cancellableResult {
                    if (settings != null) {
                        waveSettingsMutex.withLock {
                            currentCoroutineContext().ensureActive()
                            // Finish each POST before sending a newer choice: cancelling an HTTP
                            // request cannot undo a setting already being written by the server.
                            withContext(NonCancellable) {
                                api.setWaveSettings(token, station.id, settings)
                                // Remember acknowledged writes even when a newer choice is pending.
                                // If that next POST fails, the UI must show what the server accepted.
                                if (authStore.token == token && _state.value.waveStation.id == station.id) {
                                    _state.update { it.copy(waveStation = it.waveStation.copy(settings = settings)) }
                                }
                            }
                            currentCoroutineContext().ensureActive()
                        }
                    }
                    val old = _state.value.waveTracks
                    val anchor = if (start) null else if (append) old.lastOrNull() else
                        _state.value.currentTrack.takeIf { _state.value.isWaveQueue } ?: old.lastOrNull()
                    val batch = api.getWave(token, station.id, anchor?.let { it.originalYandexTrackId ?: it.id })
                    currentCoroutineContext().ensureActive()
                    val tracks = batch.tracks.map(::decorateTrack)
                    syncCatalogMetadata(tracks)
                    check(tracks.isNotEmpty()) { "Волна вернула пустую подборку. Попробуйте ещё раз" }
                    val ctrl = mediaController
                    val isWave = ctrl?.currentMediaItem?.mediaMetadata?.extras?.getBoolean(WAVE_QUEUE) == true
                    // Read the live timeline after the request: playback may have advanced meanwhile.
                    val queue = if (isWave) (0 until ctrl!!.mediaItemCount).map {
                        decorateTrack(ctrl.getMediaItemAt(it).toTrack())
                    } else emptyList()
                    val prefix = when {
                        start -> emptyList()
                        isWave && append -> queue
                        isWave -> queue.take(ctrl!!.currentMediaItemIndex + 1)
                        append -> _state.value.waveTracks
                        else -> emptyList()
                    }
                    val merged = WaveRotor.append(prefix, tracks)
                    val incoming = merged.drop(prefix.size)
                    check(incoming.isNotEmpty()) { "В волне пока нет новых треков. Попробуйте ещё раз" }
                    if (isWave && !start) {
                        // One timeline edit keeps the current media item, position and playback intent.
                        val currentSource = ctrl!!.currentMediaItem?.mediaMetadata?.extras?.getString(PLAYBACK_SOURCE)
                            ?: "Моя волна"
                        ctrl.replaceMediaItems(prefix.size, ctrl.mediaItemCount, incoming.map { it.toMediaItem(true, currentSource) })
                        syncControllerQueue(ctrl)
                        if (append && ctrl.playbackState == Player.STATE_ENDED && ctrl.hasNextMediaItem()) {
                            ctrl.seekToNextMediaItem()
                            ctrl.prepare()
                            ctrl.play()
                        }
                    }
                    _state.update { it.copy(waveStation = station.copy(batchId = batch.batchId,
                        settings = settings ?: it.waveStation.settings), waveTracks = merged) }
                    if (start) playQueue(_state.value.waveTracks, 0)
                }.onFailure { error ->
                    currentCoroutineContext().ensureActive()
                    _state.update { it.copy(waveError = error.message ?: "Не удалось загрузить волну") }
                    if (error is AuthenticationExpiredException) reportError(error, "Сессия истекла")
                }
            } finally {
                // An older cancelled request must not hide a newer request's progress.
                if (requestId == waveRequestId) _state.update { it.copy(isLoadingWave = false, pendingWaveSettings = null) }
            }
        }
    }

    private suspend fun loadMyLibrary(token: String, uid: String) {
        _state.update { it.copy(isLoadingLibrary = true) }
        cancellableResult {
            val ids = trackLikes.refresh(api)
            if (authStore.token != token || authStore.uid != uid) return@cancellableResult
            val artistIds = try {
                api.getLikedArtistIds(token, uid)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
            likedArtistIds.clear()
            likedArtistIds.addAll(artistIds)
            val liked = ids.chunked(100).flatMap { batch ->
                try {
                    api.getTracksByIds(token, batch, likedIds)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: AuthenticationExpiredException) {
                    throw e
                } catch (_: Exception) {
                    batch.chunked(25).flatMap { sub ->
                        try {
                            api.getTracksByIds(token, sub, likedIds)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: AuthenticationExpiredException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                }
            }.map { decorateTrack(it) }
            syncCatalogMetadata(liked)
            val playlists = api.getPlaylists(token, uid)
            if (authStore.token != token || authStore.uid != uid) return@cancellableResult
            _state.update {
                it.copy(
                    likedTracks = (liked.filter { canonicalTrackId(it) in likedIds } +
                        trackLikes.state.value.changedTracks.values.filter { canonicalTrackId(it) in likedIds }).distinctBy(::canonicalTrackId).map(::decorateTrack),
                    playlists = playlists,
                    waveTracks = it.waveTracks.map(::decorateTrack),
                    currentTrack = it.currentTrack?.let(::decorateTrack),
                    isLoadingLibrary = false
                )
            }
            autoDownloadLikedTracks(liked)
        }.onFailure { error ->
            _state.update { it.copy(isLoadingLibrary = false) }
            reportError(error, "Не удалось загрузить коллекцию")
        }
    }

    fun openPlaylist(playlist: PlaylistItem?) {
        playlistJob?.cancel()
        if (playlist == null) {
            _state.update { it.copy(selectedPlaylist = null, playlistTracks = emptyList(), isLoadingLibrary = false) }
            return
        }
        if (_state.value.settings.offlineMode) return
        val token = authStore.token ?: return
        playlistJob = viewModelScope.launch {
            _state.update { it.copy(selectedPlaylist = playlist, playlistTracks = emptyList(), isLoadingLibrary = true) }
            cancellableResult {
                val tracks = api.getPlaylistTracks(token, playlist.uid, playlist.kind, likedIds)
                    .map { decorateTrack(it) }
                syncCatalogMetadata(tracks)
                _state.update { it.copy(playlistTracks = tracks, isLoadingLibrary = false) }
            }.onFailure { e ->
                _state.update { it.copy(isLoadingLibrary = false, statusMessage = e.message) }
            }
        }
    }

    fun closeAlbum() {
        albumJob?.cancel()
        albumLikeJob?.cancel()
        _state.update { it.copy(selectedAlbum = null, albumTracks = emptyList(), albumVolumes = emptyList(),
            albumLikeLoading = false, albumLoading = false, albumError = null, linkedTrackId = null) }
    }

    fun openAlbum(album: SearchAlbum, linkedTrackId: String? = null) {
        closeAlbum()
        _state.update { it.copy(selectedAlbum = album, albumLoading = true) }
        val token = authStore.token
        if (token == null || _state.value.settings.offlineMode) {
            _state.update { it.copy(albumLoading = false, albumError = if (token == null)
                "Войдите в аккаунт, чтобы открыть альбом" else "Альбом недоступен в офлайн-режиме") }
            return
        }
        albumJob = viewModelScope.launch {
            cancellableResult {
                // A collection error must not prevent listening to the album itself.
                val liked = cancellableResult {
                    authStore.uid?.let { album.ref.id in api.getLikedAlbumIds(token, it) }
                }.getOrElse { error ->
                    if (error is AuthenticationExpiredException) throw error
                    null
                } ?: album.isLiked
                api.getAlbumOverview(token, album.ref, if (liked) setOf(album.ref.id) else emptySet())
            }.onSuccess { overview ->
                _state.update { it.copy(selectedAlbum = overview.album, albumTracks = overview.tracks.map(::decorateTrack),
                    albumVolumes = overview.volumes, albumLoading = false, linkedTrackId = linkedTrackId) }
            }.onFailure { error ->
                _state.update { it.copy(albumLoading = false, albumError = "Не удалось загрузить альбом") }
                if (error is AuthenticationExpiredException) reportError(error, "Сессия истекла")
            }
        }
    }

    fun toggleAlbumLike() {
        val album = _state.value.selectedAlbum ?: return
        val token = authStore.token ?: run {
            _state.update { it.copy(statusMessage = "Войдите в аккаунт, чтобы отметить альбом") }
            return
        }
        val uid = authStore.uid ?: return
        if (_state.value.settings.offlineMode || _state.value.albumLoading || albumLikeJob?.isActive == true) return
        val liked = !album.isLiked
        _state.update { it.copy(selectedAlbum = album.copy(isLiked = liked), albumLikeLoading = true) }
        albumLikeJob = viewModelScope.launch {
            cancellableResult { api.setAlbumLike(token, uid, album.ref.id, liked) }.onSuccess {
                _state.update { state -> state.copy(
                    searchAlbums = state.searchAlbums.map { if (it.ref == album.ref) it.copy(isLiked = liked) else it },
                    artistAlbums = state.artistAlbums.map { if (it.ref == album.ref) it.copy(isLiked = liked) else it }) }
            }.onFailure { error ->
                _state.update { state ->
                    if (state.selectedAlbum?.ref != album.ref) state else state.copy(
                        selectedAlbum = state.selectedAlbum?.copy(isLiked = album.isLiked),
                        statusMessage = "Не удалось изменить отметку альбома")
                }
                if (error is AuthenticationExpiredException) reportError(error, "Сессия истекла")
            }
            _state.update { it.copy(albumLikeLoading = false) }
        }
    }

    fun closeArtist() {
        closeAlbum()
        artistJob?.cancel()
        artistTracksJob?.cancel()
        artistSimilarJob?.cancel()
        artistLikeJob?.cancel()
        artistAlbumsJob?.cancel()
        _state.update { it.copy(selectedArtist = null, artistTracks = emptyList(), artistAllTracks = emptyList(),
            artistAlbums = emptyList(), artistSimilar = emptyList(), artistLoading = false,
            artistTracksLoading = false, artistAlbumsLoading = false, artistError = null,
            artistTracksError = null, artistAlbumsError = null) }
    }

    fun openArtist(artist: SearchArtist) {
        if (!artist.ref.canOpenArtist()) {
            _state.update { it.copy(statusMessage = "Нет идентификатора исполнителя для перехода") }
            return
        }
        closeAlbum()
        artistJob?.cancel()
        artistTracksJob?.cancel()
        artistSimilarJob?.cancel()
        artistLikeJob?.cancel()
        artistAlbumsJob?.cancel()
        _state.update { it.copy(selectedArtist = artist, artistTracks = emptyList(), artistAllTracks = emptyList(),
            artistTracksPage = -1, artistTracksHasMore = false, artistTracksLoading = false,
            artistTracksError = null, artistAlbums = emptyList(), artistSimilar = artist.similarArtists.map { SearchArtist(it) },
            artistListenCounts = listeningStore.counts(), artistLoading = true, artistError = null,
            artistAlbumsError = null, artistAlbumsLoading = false,
            artistAlbumsPage = -1, artistAlbumsHasMore = false, artistSourceRanked = false) }
        val token = authStore.token
        if (token == null || _state.value.settings.offlineMode) {
            _state.update { it.copy(artistLoading = false, artistError = if (token == null)
                "Войдите в аккаунт, чтобы открыть артиста" else "Страница артиста недоступна в офлайн-режиме") }
            return
        }
        artistJob = viewModelScope.launch {
            cancellableResult { api.getArtistOverview(token, artist.ref, likedArtistIds) }.onSuccess { overview ->
                val tracks = rankArtistTracks(overview.popularTracks, overview.sourceRanked, listeningStore.counts())
                    .map(::decorateTrack)
                _state.update { it.copy(selectedArtist = overview.artist.copy(
                    coverUrl = overview.artist.coverUrl ?: artist.coverUrl,
                    similarArtists = overview.artist.similarArtists.ifEmpty { artist.similarArtists }),
                    artistTracks = tracks, artistSimilar = overview.artist.similarArtists
                        .ifEmpty { artist.similarArtists }.map { SearchArtist(it) },
                    artistLoading = false, artistSourceRanked = overview.sourceRanked) }
            }.onFailure { error ->
                _state.update { it.copy(artistLoading = false, artistError = "Не удалось загрузить популярные треки") }
                if (error is AuthenticationExpiredException) reportError(error, "Сессия истекла")
            }
        }
        loadArtistTracks()
        loadArtistAlbums()
        loadSimilarArtists(artist.ref)
    }

    fun loadArtistTracks() {
        val current = _state.value
        val artist = current.selectedArtist ?: return
        val token = authStore.token ?: return
        if (current.artistTracksLoading || (!current.artistTracksHasMore && current.artistTracksPage >= 0) ||
            current.settings.offlineMode) return
        val page = current.artistTracksPage + 1
        _state.update { it.copy(artistTracksLoading = true, artistTracksError = null) }
        artistTracksJob = viewModelScope.launch {
            cancellableResult { api.getArtistTracks(token, artist.ref, page, likedSet = likedIds) }.onSuccess { result ->
                _state.update { state ->
                    if (state.selectedArtist?.ref != artist.ref) state else state.copy(
                        artistAllTracks = (state.artistAllTracks + result.items.map(::decorateTrack))
                            .distinctBy { it.originalYandexTrackId ?: it.id },
                        artistTracksPage = page, artistTracksHasMore = result.hasNextPage,
                        artistTracksLoading = false
                    )
                }
            }.onFailure { error ->
                _state.update { state ->
                    if (state.selectedArtist?.ref != artist.ref) state else state.copy(
                        artistTracksLoading = false, artistTracksError = "Не удалось загрузить список треков")
                }
                if (error is AuthenticationExpiredException) reportError(error, "Сессия истекла")
            }
        }
    }

    private fun loadSimilarArtists(ref: ArtistRef) {
        val token = authStore.token ?: return
        artistSimilarJob = viewModelScope.launch {
            cancellableResult { api.getSimilarArtists(token, ref, likedArtistIds) }.onSuccess { artists ->
                if (artists.isNotEmpty()) _state.update { state ->
                    if (state.selectedArtist?.ref == ref) state.copy(artistSimilar = artists) else state
                }
            }
        }
    }

    fun toggleArtistLike() {
        val artist = _state.value.selectedArtist ?: return
        val token = authStore.token ?: run {
            _state.update { it.copy(statusMessage = "Войдите в аккаунт, чтобы отметить исполнителя") }
            return
        }
        val uid = authStore.uid ?: return
        if (artistLikeJob?.isActive == true) return
        val liked = !artist.isLiked
        _state.update { it.copy(selectedArtist = artist.copy(isLiked = liked)) }
        artistLikeJob = viewModelScope.launch {
            cancellableResult { api.setArtistLike(token, uid, artist.ref.id, liked) }.onSuccess {
                if (liked) likedArtistIds.add(artist.ref.id) else likedArtistIds.remove(artist.ref.id)
            }.onFailure {
                _state.update { state ->
                    if (state.selectedArtist?.ref != artist.ref) state else state.copy(
                        selectedArtist = state.selectedArtist?.copy(isLiked = artist.isLiked),
                        statusMessage = "Не удалось изменить отметку исполнителя")
                }
            }
        }
    }

    fun loadArtistAlbums() {
        val state = _state.value
        val artist = state.selectedArtist ?: return
        val token = authStore.token ?: return
        if (state.artistAlbumsLoading || (!state.artistAlbumsHasMore && state.artistAlbumsPage >= 0) ||
            state.settings.offlineMode) return
        val page = state.artistAlbumsPage + 1
        _state.update { it.copy(artistAlbumsLoading = true, artistAlbumsError = null) }
        artistAlbumsJob = viewModelScope.launch {
            cancellableResult { api.getArtistAlbums(token, artist.ref, page) }.onSuccess { result ->
                _state.update { it.copy(artistAlbums = (it.artistAlbums + result.items).distinctBy { album -> album.ref.id },
                    artistAlbumsLoading = false, artistAlbumsPage = page, artistAlbumsHasMore = result.hasNextPage) }
            }.onFailure { error ->
                _state.update { it.copy(artistAlbumsLoading = false, artistAlbumsError = "Не удалось загрузить альбомы") }
                if (error is AuthenticationExpiredException) reportError(error, "Сессия истекла")
            }
        }
    }

    fun search(query: String) {
        searchJob?.cancel()
        searchMoreJobs.values.forEach { it.cancel() }
        searchMoreJobs.clear()
        val q = query.trim()
        if (q.isEmpty()) {
            _state.update { it.copy(searchQuery = query, searchResults = emptyList(), searchLocalMatches = emptyList(), searchArtists = emptyList(),
                searchAlbums = emptyList(), searchLoadingSections = emptySet(), searchErrors = emptyMap(),
                searchPages = emptyMap(), searchTotals = emptyMap(), searchHasMore = emptySet(), isLoadingList = false) }
            return
        }
        val directId = extractYandexTrackId(q)
        val token = authStore.token.takeUnless { _state.value.settings.offlineMode }
        val loadingSections = if (token == null) emptySet() else if (directId != null) setOf(SearchSection.TRACKS)
            else SearchSection.values().toSet()
        _state.update { it.copy(searchQuery = query, searchResults = emptyList(), searchLocalMatches = emptyList(), searchArtists = emptyList(),
            searchAlbums = emptyList(), searchLoadingSections = loadingSections, searchErrors = emptyMap(),
            searchPages = emptyMap(), searchTotals = emptyMap(), searchHasMore = emptySet(),
            isLoadingList = true) }
        searchJob = viewModelScope.launch {
            delay(300)
            val localMatches = withContext(Dispatchers.Default) { localSearch(q) }.map { decorateTrack(it) }
            _state.update { state ->
                if (state.searchQuery.trim() == q) state.copy(searchResults = localMatches, searchLocalMatches = localMatches,
                    isLoadingList = token != null && state.searchLoadingSections.isNotEmpty()) else state
            }
            if (token == null) return@launch
            if (directId != null) {
                cancellableResult { api.getTracksByIds(token, listOf(directId), likedIds) }
                    .onSuccess { tracks ->
                        completeTrackSearch(q, localMatches,
                            SearchPage(tracks.map(::decorateTrack), 0, total = tracks.size))
                    }
                    .onFailure { error -> failSearch(q, SearchSection.TRACKS, error) }
                return@launch
            }

            coroutineScope {
                SearchSection.values().forEach { section ->
                    launch {
                        when (section) {
                            SearchSection.TRACKS -> cancellableResult {
                                api.searchTracksPage(token, q, 0, likedIds)
                            }.onSuccess { page ->
                                completeTrackSearch(q, localMatches, page.copy(items = page.items.map(::decorateTrack)))
                            }.onFailure { failSearch(q, section, it) }
                            SearchSection.ARTISTS -> cancellableResult { api.searchArtistsPage(token, q, 0) }
                                .onSuccess { completeArtistSearch(q, it) }.onFailure { failSearch(q, section, it) }
                            SearchSection.ALBUMS -> cancellableResult { api.searchAlbumsPage(token, q, 0) }
                                .onSuccess { completeAlbumSearch(q, it) }.onFailure { failSearch(q, section, it) }
                        }
                    }
                }
            }
        }
    }

    fun loadMoreSearch(section: SearchSection) {
        val current = _state.value
        if (section !in current.searchHasMore || section in current.searchLoadingSections || searchMoreJobs[section]?.isActive == true) return
        val query = current.searchQuery.trim()
        val token = authStore.token?.takeUnless { current.settings.offlineMode } ?: return
        if (query.isBlank() || extractYandexTrackId(query) != null) return
        val page = (current.searchPages[section] ?: 0) + 1
        searchMoreJobs[section] = viewModelScope.launch {
            _state.update { it.copy(searchLoadingSections = it.searchLoadingSections + section, isLoadingList = true) }
            when (section) {
                SearchSection.TRACKS -> cancellableResult { api.searchTracksPage(token, query, page, likedIds) }
                    .onSuccess { result -> completeTrackSearch(query, emptyList(), result.copy(items = result.items.map(::decorateTrack)), append = true) }
                    .onFailure { failSearch(query, section, it) }
                SearchSection.ARTISTS -> cancellableResult { api.searchArtistsPage(token, query, page) }
                    .onSuccess { completeArtistSearch(query, it, append = true) }
                    .onFailure { failSearch(query, section, it) }
                SearchSection.ALBUMS -> cancellableResult { api.searchAlbumsPage(token, query, page) }
                    .onSuccess { completeAlbumSearch(query, it, append = true) }
                    .onFailure { failSearch(query, section, it) }
            }
        }
    }

    private fun completeTrackSearch(query: String, local: List<Track>, page: SearchPage<Track>, append: Boolean = false) {
        _state.update { state ->
            if (state.searchQuery.trim() != query) return@update state
            val localMatches = if (append) state.searchLocalMatches else local
            val tracks = mergeSearchTracks(
                if (append) state.searchResults else emptyList(), page.items, localMatches, page.hasNextPage)
            val remaining = state.searchLoadingSections - SearchSection.TRACKS
            state.copy(searchResults = tracks, searchLocalMatches = localMatches,
                searchLoadingSections = remaining, isLoadingList = remaining.isNotEmpty(),
                searchErrors = state.searchErrors - SearchSection.TRACKS,
                searchPages = state.searchPages + (SearchSection.TRACKS to page.page),
                searchTotals = state.searchTotals + (SearchSection.TRACKS to page.total),
                searchHasMore = if (page.hasNextPage) state.searchHasMore + SearchSection.TRACKS
                    else state.searchHasMore - SearchSection.TRACKS)
        }
        syncCatalogMetadata(page.items)
    }

    private fun completeArtistSearch(query: String, page: SearchPage<SearchArtist>, append: Boolean = false) {
        _state.update { state ->
            if (state.searchQuery.trim() != query) return@update state
            val artists = if (append) state.searchArtists + page.items else page.items
            val remaining = state.searchLoadingSections - SearchSection.ARTISTS
            state.copy(searchArtists = artists.distinctBy { "${it.ref.source}:${it.ref.id}" },
                searchLoadingSections = remaining, isLoadingList = remaining.isNotEmpty(),
                searchErrors = state.searchErrors - SearchSection.ARTISTS,
                searchPages = state.searchPages + (SearchSection.ARTISTS to page.page),
                searchTotals = state.searchTotals + (SearchSection.ARTISTS to page.total),
                searchHasMore = if (page.hasNextPage) state.searchHasMore + SearchSection.ARTISTS
                    else state.searchHasMore - SearchSection.ARTISTS)
        }
    }

    private fun completeAlbumSearch(query: String, page: SearchPage<SearchAlbum>, append: Boolean = false) {
        _state.update { state ->
            if (state.searchQuery.trim() != query) return@update state
            val albums = if (append) state.searchAlbums + page.items else page.items
            val remaining = state.searchLoadingSections - SearchSection.ALBUMS
            state.copy(searchAlbums = albums.distinctBy { "${it.ref.source}:${it.ref.id}" },
                searchLoadingSections = remaining, isLoadingList = remaining.isNotEmpty(),
                searchErrors = state.searchErrors - SearchSection.ALBUMS,
                searchPages = state.searchPages + (SearchSection.ALBUMS to page.page),
                searchTotals = state.searchTotals + (SearchSection.ALBUMS to page.total),
                searchHasMore = if (page.hasNextPage) state.searchHasMore + SearchSection.ALBUMS
                    else state.searchHasMore - SearchSection.ALBUMS)
        }
    }

    private fun failSearch(query: String, section: SearchSection, error: Throwable) {
        if (error is AuthenticationExpiredException) reportError(error, "Поиск в Яндекс Музыке недоступен")
        _state.update { state ->
            if (state.searchQuery.trim() != query) return@update state
            val remaining = state.searchLoadingSections - section
            state.copy(searchLoadingSections = remaining, isLoadingList = remaining.isNotEmpty(),
                searchErrors = state.searchErrors + (section to (error.message ?: "Не удалось загрузить результаты")))
        }
    }

    fun openSharedText(text: String) {
        val link = YandexMusicLink.parse(text)
            ?: text.trim().takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }?.let { YandexMusicLink.Track(it) }
        if (link != null) openMusicLink(link) else {
            selectTab(AppTab.SEARCH)
            search(text)
        }
    }

    fun openTrackLink(text: String) {
        val link = YandexMusicLink.parse(text)
        if (link == null) {
            _state.update { it.copy(statusMessage = "Ссылка на трек Яндекс Музыки не распознана") }
            return
        }
        openMusicLink(link)
    }

    private fun openMusicLink(link: YandexMusicLink) {
        when (link) {
            is YandexMusicLink.Track -> openTrackLink(YandexTrackLink(link.trackId, link.albumId))
            is YandexMusicLink.Album -> {
                sharedJob?.cancel()
                pendingMusicLink = null
                _state.update { it.copy(linkLoading = false) }
                if (_state.value.settings.offlineMode) {
                    _state.update { it.copy(statusMessage = "Выключите офлайн-режим, чтобы открыть этот альбом") }
                    return
                }
                if (authStore.token == null) {
                    pendingMusicLink = link
                    _state.update { it.copy(showAuthDialog = true,
                        statusMessage = "Войдите в аккаунт, чтобы открыть альбом") }
                    return
                }
                closeArtist()
                openAlbum(SearchAlbum(AlbumRef(id = link.albumId, title = "Альбом")))
            }
            is YandexMusicLink.Artist -> {
                sharedJob?.cancel()
                pendingMusicLink = null
                _state.update { it.copy(linkLoading = false) }
                if (_state.value.settings.offlineMode) {
                    _state.update { it.copy(statusMessage = "Выключите офлайн-режим, чтобы открыть исполнителя") }
                    return
                }
                if (authStore.token == null) {
                    pendingMusicLink = link
                    _state.update { it.copy(showAuthDialog = true,
                        statusMessage = "Войдите в аккаунт, чтобы открыть исполнителя") }
                    return
                }
                closeAlbum()
                openArtist(SearchArtist(ArtistRef(id = link.artistId, name = "Исполнитель")))
            }
        }
    }

    private fun openTrackLink(link: YandexTrackLink) {
        sharedJob?.cancel()
        pendingMusicLink = null
        _state.update { it.copy(linkLoading = false) }
        if (_state.value.settings.offlineMode) {
            val local = _state.value.offlineTracks.firstOrNull { canonicalTrackId(it) == link.trackId }
            if (local != null) {
                closeArtist()
                playQueue(listOf(local), 0)
                _state.update { it.copy(linkNavigationId = it.linkNavigationId + 1) }
            } else _state.update { it.copy(statusMessage = "Выключите офлайн-режим, чтобы открыть этот трек") }
            return
        }
        val token = authStore.token ?: run {
            pendingMusicLink = YandexMusicLink.Track(link.trackId, link.albumId)
            _state.update { it.copy(showAuthDialog = true,
                statusMessage = "Войдите в аккаунт, чтобы открыть трек") }
            return
        }
        _state.update { it.copy(linkLoading = true) }
        sharedJob = viewModelScope.launch {
            cancellableResult {
                val remote = api.getTracksByIds(token, listOf(link.trackId), likedIds)
                    .firstOrNull { canonicalTrackId(it) == link.trackId }
                    ?: error("Трек по ссылке не найден или недоступен")
                val track = decorateTrack(remote)
                val album = link.albumId?.let { id ->
                    track.albumRefs.firstOrNull { it.id == id } ?: AlbumRef(id = id, title = "Альбом")
                } ?: track.albumRefs.firstOrNull()
                closeArtist()
                playQueue(listOf(track), 0, source = album?.title ?: "По ссылке Яндекс Музыки", resetShuffle = true)
                _state.update { it.copy(linkNavigationId = it.linkNavigationId + 1) }
                if (album != null) openAlbum(SearchAlbum(album), link.trackId)
            }.onFailure { error ->
                if (error is AuthenticationExpiredException) {
                    pendingMusicLink = YandexMusicLink.Track(link.trackId, link.albumId)
                }
                reportError(error, error.message ?: "Не удалось открыть трек. Попробуйте ещё раз")
            }
            _state.update { it.copy(linkLoading = false) }
        }
    }

    fun clearLinkedTrack(navigationId: Long) {
        _state.update { if (it.linkNavigationId == navigationId) it.copy(linkedTrackId = null) else it }
    }

    fun filterCatalog(query: String) {
        catalogSearchJob?.cancel()
        _state.update { it.copy(catalogQuery = query) }
        catalogSearchJob = viewModelScope.launch {
            delay(250)
            val tracks = withContext(Dispatchers.Default) { localSearch(query) }
            _state.update { it.copy(uncensoredList = tracks.map(::decorateTrack)) }
        }
    }

    fun playArtistTracks(index: Int = 0) {
        val state = _state.value
        val artist = state.selectedArtist ?: return
        playQueue(state.artistTracks, index, source = artist.ref.name, resetShuffle = true)
    }

    fun playAlbumTracks(index: Int = 0) {
        val state = _state.value
        val album = state.selectedAlbum ?: return
        playQueue(state.albumTracks, index, source = album.ref.title, resetShuffle = true)
    }

    fun playQueue(
        queue: List<Track>, index: Int, startPositionMs: Long = 0L,
        source: String? = null, resetShuffle: Boolean = false
    ) {
        if (index !in queue.indices) return
        val selectedSource = queue[index]
        val offlineMode = _state.value.settings.offlineMode
        // Keep every occurrence and its position, including repeats across album discs.
        val playableQueue = (if (offlineMode) queue.filter { offlineStore.isDownloaded(it.id) } else queue)
            .map(::decorateTrack)
        val playableIndex = if (offlineMode) {
            if (offlineStore.isDownloaded(selectedSource.id)) queue.take(index).count { offlineStore.isDownloaded(it.id) } else -1
        } else index
        if (playableIndex < 0) {
            _state.update { it.copy(statusMessage = "В офлайн-режиме доступны только сохранённые треки") }
            return
        }
        playbackJob?.cancel()
        val selected = playableQueue[playableIndex]
        val continuingQueue = queue === _state.value.currentQueue
        val wave = queue === _state.value.waveTracks || (continuingQueue && _state.value.isWaveQueue)
        if (wave) feedback("radioStarted")
        val resolvedSource = when {
            source != null -> source
            wave -> "Моя волна"
            continuingQueue -> _state.value.playbackSource
            queue === _state.value.albumTracks -> _state.value.selectedAlbum?.ref?.title ?: "Альбом"
            queue === _state.value.artistTracks -> _state.value.selectedArtist?.ref?.name ?: "Артист"
            queue === _state.value.playlistTracks -> _state.value.selectedPlaylist?.title ?: "Плейлист"
            queue === _state.value.likedTracks -> "Мне нравится"
            selected.isUncensored -> "Без купюр"
            else -> "Медиатека"
        }
        val startPosition = startPositionMs.coerceAtLeast(0L)
        _progress.value = PlaybackProgress(startPosition, selected.durationMs)
        _state.update { it.copy(currentQueue = playableQueue, currentIndex = playableIndex, currentTrack = selected,
            isWaveQueue = wave,
            playbackSource = resolvedSource,
            isLoadingTrack = true, positionMs = startPosition, durationMs = selected.durationMs) }
        lastPlaybackStore.save(playableQueue, playableIndex, startPosition, resolvedSource, wave)
        playbackJob = viewModelScope.launch {
            cancellableResult {
                check(selected.isDownloaded || (!offlineMode && (selected.uncensoredUrls.isNotEmpty() || authStore.token != null))) {
                    "Трек недоступен. Войдите в Яндекс ID или выберите трек из базы «Без купюр»"
                }
                val ctrl = withTimeoutOrNull(10_000) { controllerReady.await() }
                    ?: error("Плеер не ответил. Попробуйте снова")
                if (resetShuffle) ctrl.shuffleModeEnabled = false
                ctrl.setMediaItems(playableQueue.map { it.toMediaItem(wave, resolvedSource) }, playableIndex, startPosition)
                ctrl.prepare()
                ctrl.play()
                syncControllerQueue(ctrl)
            }.onFailure { error -> _state.update { it.copy(isLoadingTrack = false, statusMessage = error.message) } }
        }
    }

    fun dislikeWaveTrack() {
        wavePlaying?.let { feedback("dislike", it, playedSeconds) }
        wavePlaying = null
        playedSeconds = 0.0
        playNext()
    }

    fun selectQueueItem(index: Int) {
        val ctrl = mediaController ?: return
        if (index !in 0 until ctrl.mediaItemCount) return
        ctrl.seekToDefaultPosition(index)
        if (ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
        ctrl.play()
        syncControllerQueue(ctrl)
    }

    fun playNext() {
        mediaController?.let { if (it.hasNextMediaItem()) { it.seekToNextMediaItem(); syncControllerQueue(it) } }
    }
    fun playPrevious() { mediaController?.let { it.seekToPrevious(); syncControllerQueue(it) } }
    // Swipes always select the previous track; the button retains restart semantics.
    fun swipePreviousTrack() {
        mediaController?.let { if (it.hasPreviousMediaItem()) { it.seekToPreviousMediaItem(); syncControllerQueue(it) } }
    }

    fun toggleShuffle() {
        mediaController?.let { controller ->
            controller.shuffleModeEnabled = !controller.shuffleModeEnabled
            syncControllerQueue(controller)
        }
    }

    fun cycleRepeat() {
        mediaController?.let { controller ->
            controller.repeatMode = when (controller.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            syncControllerQueue(controller)
        }
    }

    /** Loads lyrics for the selected track, reusing the local cache when available. */
    fun loadLyrics(track: Track) {
        val trackId = (track.originalYandexTrackId ?: track.id).takeIf { it.isNotBlank() && it.all(Char::isDigit) }
        val token = authStore.token?.takeUnless { _state.value.settings.offlineMode }
        if (trackId == null) {
            lyricsJob?.cancel()
            _state.update { it.copy(lyricsTrackId = null, lyricsText = null, lyricsFormat = null,
                lyricsLoading = false, lyricsError = null, lyricsUnavailable = "Для этой записи текст недоступен") }
            return
        }
        val current = _state.value
        if (current.lyricsTrackId == trackId && (current.lyricsLoading || current.lyricsText != null)) return
        val cached = lyricsCache.get(trackId)
        if (cached != null) {
            lyricsJob?.cancel()
            _state.update { it.copy(lyricsTrackId = trackId, lyricsText = cached.text, lyricsFormat = cached.format,
                lyricsLoading = false, lyricsError = null, lyricsUnavailable = null) }
            return
        }
        if (token == null) {
            lyricsJob?.cancel()
            _state.update { it.copy(lyricsTrackId = trackId, lyricsText = null, lyricsFormat = null,
                lyricsLoading = false, lyricsError = null, lyricsUnavailable = if (_state.value.settings.offlineMode)
                    "Текст недоступен в офлайн-режиме" else "Войдите в аккаунт, чтобы открыть текст") }
            return
        }
        lyricsJob?.cancel()
        _state.update { it.copy(lyricsTrackId = trackId, lyricsText = null, lyricsFormat = null,
            lyricsLoading = true, lyricsError = null, lyricsUnavailable = null) }
        lyricsJob = viewModelScope.launch {
            cancellableResult { api.getTrackLyrics(token, trackId, format = "LRC") }
                .onSuccess { lyrics ->
                    if (lyrics != null && lyrics.text.isNotBlank()) {
                        runCatching { withContext(Dispatchers.IO) { lyricsCache.put(lyrics) } }
                    }
                    _state.update { state ->
                        if (state.lyricsTrackId != trackId) state
                        else if (lyrics == null || lyrics.text.isBlank()) state.copy(
                            lyricsLoading = false, lyricsUnavailable = "Текст для этой записи не найден")
                        else state.copy(lyricsText = lyrics.text, lyricsFormat = lyrics.format,
                            lyricsLoading = false, lyricsError = null)
                    }
                }
                .onFailure { error ->
                    if (error is AuthenticationExpiredException) reportError(error, "Сессия истекла")
                    _state.update { state ->
                        if (state.lyricsTrackId != trackId) state else state.copy(
                            lyricsLoading = false, lyricsError = if (error is AuthenticationExpiredException)
                                "Войдите в аккаунт заново, чтобы загрузить текст"
                            else "Не удалось загрузить текст. Проверьте подключение и попробуйте снова.")
                    }
                }
        }
    }

    private suspend fun cacheLyricsForOffline(track: Track) {
        val trackId = (track.originalYandexTrackId ?: track.id).takeIf { it.isNotBlank() && it.all(Char::isDigit) }
            ?: return
        val token = authStore.token?.takeUnless { _state.value.settings.offlineMode } ?: return
        val alreadyCached = withContext(Dispatchers.IO) { lyricsCache.get(trackId) != null }
        if (alreadyCached) return
        cancellableResult { api.getTrackLyrics(token, trackId, format = "LRC") }
            .onSuccess { lyrics ->
                if (lyrics != null && lyrics.text.isNotBlank()) {
                    runCatching { withContext(Dispatchers.IO) { lyricsCache.put(lyrics) } }
                }
            }
    }

    fun enqueue(track: Track, playNext: Boolean = false) {
        if (_state.value.settings.offlineMode && !offlineStore.isDownloaded(track.id)) {
            _state.update { it.copy(statusMessage = "В офлайн-режиме доступны только сохранённые треки") }
            return
        }
        val controller = mediaController
        if (controller == null) {
            _state.update { it.copy(statusMessage = "Плеер ещё не подключён. Попробуйте снова") }
            return
        }
        if (controller.mediaItemCount == 0) {
            playQueue(listOf(track), 0)
            return
        }
        val item = decorateTrack(track).toMediaItem().let {
            if (playNext) it.withPlayNextRequest() else it
        }
        if (playNext) controller.addMediaItem((controller.currentMediaItemIndex + 1).coerceAtMost(controller.mediaItemCount), item)
        else controller.addMediaItem(item)
        syncControllerQueue(controller)
        _state.update { it.copy(statusMessage = if (playNext) "Добавлено в очередь следующим: ${track.title}" else "Добавлено в очередь: ${track.title}") }
    }

    fun moveQueueItem(from: Int, to: Int) {
        val controller = mediaController ?: return
        if (from in 0 until controller.mediaItemCount && to in 0 until controller.mediaItemCount && from != to)
            controller.moveMediaItem(from, to)
        syncControllerQueue(controller)
    }

    fun removeQueueItem(index: Int) {
        val controller = mediaController ?: return
        if (index in 0 until controller.mediaItemCount) controller.removeMediaItem(index)
        syncControllerQueue(controller)
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.playerError != null || ctrl.playbackState == Player.STATE_IDLE) {
            playQueue(_state.value.currentQueue, _state.value.currentIndex, _progress.value.positionMs)
        } else if (ctrl.playWhenReady) ctrl.pause() else {
            if (ctrl.playbackState == Player.STATE_ENDED) ctrl.seekToDefaultPosition()
            ctrl.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceIn(0, _progress.value.durationMs.coerceAtLeast(0))
        mediaController?.seekTo(target)
        _progress.update { it.copy(positionMs = target) }
    }

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            cancellableResult { trackLikes.toggle(track, api) }.onFailure {
                _state.update { it.copy(statusMessage = "Не удалось изменить отметку «Мне нравится»") }
            }
        }
    }

    private fun observeTrackLikes() {
        viewModelScope.launch {
            var previousChanges = trackLikes.state.value.changedTracks
            trackLikes.state.collect { likes ->
                val additions = likes.changedTracks.values.filter { canonicalTrackId(it) in likes.ids }
                    .map { it.copy(isLiked = true) }
                _state.update { state ->
                    val liked = state.likedTracks.filter { canonicalTrackId(it) in likes.ids }
                    state.copy(
                        currentTrack = state.currentTrack?.let(::decorateTrack),
                        waveTracks = state.waveTracks.map(::decorateTrack),
                        likedTracks = (additions.filterNot { added -> liked.any { canonicalTrackId(it) == canonicalTrackId(added) } } + liked)
                            .distinctBy(::canonicalTrackId).map(::decorateTrack),
                        playlistTracks = state.playlistTracks.map(::decorateTrack),
                        searchResults = state.searchResults.map(::decorateTrack),
                        artistTracks = state.artistTracks.map(::decorateTrack),
                        albumTracks = state.albumTracks.map(::decorateTrack),
                        catalogTracks = state.catalogTracks.map(::decorateTrack),
                        uncensoredList = state.uncensoredList.map(::decorateTrack),
                        offlineTracks = state.offlineTracks.map(::decorateTrack),
                        historyTracks = state.historyTracks.map(::decorateTrack),
                        currentQueue = state.currentQueue.map(::decorateTrack)
                    )
                }
                val newlyLiked = additions.filter { previousChanges[canonicalTrackId(it)] != it }
                newlyLiked.filter { it.originalYandexTrackId != null }.forEach { feedback("like", it) }
                if (newlyLiked.isNotEmpty()) autoDownloadLikedTracks(newlyLiked)
                previousChanges = likes.changedTracks
            }
        }
    }

    private fun canAutoDownload(track: Track): Boolean {
        val state = _state.value
        return canAutomaticallyDownload(track, state.settings, likedIds, state.offlineBytes)
    }

    private fun autoDownloadLikedTracks(tracks: List<Track>) {
        if (!_state.value.settings.autoDownload || _state.value.settings.offlineMode) return
        viewModelScope.launch {
            // Serialize batches so each track sees the cache size after the previous download.
            autoDownloadMutex.withLock {
                tracks.forEach { startDownload(it, automatic = true)?.join() }
            }
        }
    }

    fun downloadTrack(track: Track) {
        startDownload(track, automatic = false)
    }

    fun downloadTracks(tracks: List<Track>) {
        if (_state.value.settings.offlineMode) return
        val targets = tracks.filter { it.id !in downloadedIds && it.id !in _state.value.downloadingIds }
            .distinctBy { it.id }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(statusMessage = "В очереди на загрузку: ${targets.size}") }
            targets.forEach { track ->
                launch { startDownload(track, automatic = false, showStartMessage = false)?.join() }
            }
        }
    }

    private fun startDownload(track: Track, automatic: Boolean, showStartMessage: Boolean = true): Job? {
        if (_state.value.settings.offlineMode) return null
        if (automatic && !canAutoDownload(track)) return null
        if (track.id in _state.value.downloadingIds || track.id in downloadedIds) return null
        _state.update { it.copy(downloadingIds = it.downloadingIds + track.id) }
        val job = viewModelScope.launch {
            if (showStartMessage) _state.update { it.copy(statusMessage = "Скачивание: ${track.title}...") }
            try {
                downloadSemaphore.withPermit {
                    cancellableResult {
                        val url = if (offlineStore.isDownloaded(track.id)) null else resolvePlayableUrl(track)
                            ?: throw IllegalStateException("Нет доступного источника аудио")
                        if (automatic && !canAutoDownload(track)) return@cancellableResult
                        offlineStore.downloadTrack(durations.enrich(track), url)
                        cacheLyricsForOffline(track)
                        val offline = withContext(Dispatchers.IO) { offlineStore.getDownloadedTracks().map(durations::enrich) }
                        val offlineBytes = withContext(Dispatchers.IO) { offlineStore.totalBytes() }
                        indexOfflineTracks(offline)
                        _state.update { state ->
                            state.copy(
                                offlineTracks = offline,
                                offlineBytes = offlineBytes,
                                catalogTracks = state.catalogTracks.map(::decorateTrack),
                                uncensoredList = state.uncensoredList.map(::decorateTrack),
                                waveTracks = state.waveTracks.map(::decorateTrack),
                                likedTracks = state.likedTracks.map(::decorateTrack),
                                playlistTracks = state.playlistTracks.map(::decorateTrack),
                                searchResults = state.searchResults.map(::decorateTrack),
                                currentTrack = state.currentTrack?.let(::decorateTrack),
                                statusMessage = if (showStartMessage) "Сохранено офлайн: ${track.title}" else state.statusMessage
                            )
                        }
                    }.onFailure { _ ->
                        _state.update { it.copy(statusMessage = "Не удалось сохранить трек. Проверьте сеть и свободное место") }
                    }
                }
            } finally {
                _state.update { it.copy(downloadingIds = it.downloadingIds - track.id) }
            }
        }
        downloadJobs += job
        job.invokeOnCompletion { downloadJobs -= job }
        return job
    }

    fun deleteOffline(trackId: String) {
        viewModelScope.launch {
            val result = cancellableResult { withContext(Dispatchers.IO) { offlineStore.deleteTrack(trackId) } }
            // A filesystem error can follow a successful deletion; always show the actual state.
            val offline = withContext(Dispatchers.IO) { offlineStore.getDownloadedTracks().map(durations::enrich) }
            val offlineBytes = withContext(Dispatchers.IO) { offlineStore.totalBytes() }
            indexOfflineTracks(offline)
            _state.update { state -> state.copy(
                offlineTracks = offline,
                offlineBytes = offlineBytes,
                currentTrack = state.currentTrack?.let(::decorateTrack),
                statusMessage = if (result.isFailure) "Не удалось полностью удалить загрузку. Проверьте хранилище" else state.statusMessage
            ) }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    private suspend fun resolvePlayableUrl(track: Track): String? {
        val settings = _state.value.settings
        if (settings.offlineMode) return null
        val enriched = decorateTrack(track)
        if (settings.autoReplaceUncensored && enriched.isUncensored && enriched.uncensoredUrls.isNotEmpty()) {
            val working = catalog.findWorkingAudioUrl(enriched.uncensoredUrls)
            if (working != null) return working
        }
        val token = authStore.token ?: return null
        return cancellableResult {
            api.resolveYandexAudioUrl(token, track.originalYandexTrackId ?: track.id, settings.audioQuality)
        }.getOrNull()
    }

    suspend fun resolveTrackArtists(track: Track): List<ArtistRef> {
        val known = decorateTrack(track).navigationArtists()
        if (known.isNotEmpty() || _state.value.settings.offlineMode) return known
        val token = authStore.token ?: return emptyList()
        val id = canonicalTrackId(track)
        if (id.isBlank() || !id.all { it in '0'..'9' }) return emptyList()
        // Share the current track's in-flight recovery, without touching playback.
        if (referenceTrackId == id) referenceJob?.join()
        val recovered = decorateTrack(track).navigationArtists()
        if (recovered.isNotEmpty()) return recovered
        return cancellableResult {
            val remote = api.getTracksByIds(token, listOf(id))
                .firstOrNull { canonicalTrackId(it) == id } ?: return@cancellableResult emptyList()
            if (authStore.token != token || _state.value.settings.offlineMode) return@cancellableResult emptyList()
            val restored = track.withReferencesFrom(remote)
            recoveredReferences[id] = restored
            cancellableResult { catalog.updateMetadata(listOf(remote)) }
            cancellableResult { withContext(Dispatchers.IO) { offlineStore.updateReferences(restored) } }
            restored.navigationArtists()
        }.getOrDefault(emptyList())
    }

    private fun decorateTrack(track: Track): Track {
        val canonicalId = canonicalTrackId(track)
        val known = recoveredReferences[canonicalId] ?: offlineByCanonicalId[canonicalId]
        val referenced = if (known != null) track.withReferencesFrom(known) else track
        val decorated = durations.enrich(catalog.enrich(referenced))
        val unc = if (track.originalYandexTrackId != null) WaveRotor.preserveOriginal(referenced, decorated) else decorated
        return unc.copy(
            isLiked = canonicalId in likedIds || track.id in likedIds,
            isDownloaded = track.id in downloadedIds
        )
    }

    private fun syncCatalogMetadata(tracks: List<Track>) {
        val candidates = tracks.filter {
            it.title.isNotBlank() && !it.title.startsWith("Трек ") && catalog.get(canonicalTrackId(it)) != null
        }.map { it.copy(id = canonicalTrackId(it)) }
        if (candidates.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            if (catalog.mergeKnownMetadata(candidates)) {
                val query = _state.value.catalogQuery
                val filtered = withContext(Dispatchers.Default) { localSearch(query) }
                val all = catalog.allTracks().map(::decorateTrack)
                _state.update {
                    it.copy(
                        catalogTracks = all,
                        uncensoredList = if (it.catalogQuery == query) filtered.map(::decorateTrack) else it.uncensoredList
                    )
                }
            }
        }
    }

    private fun canonicalTrackId(track: Track): String = track.originalYandexTrackId ?: track.id

    private fun reportError(error: Throwable, fallback: String) {
        _state.update { it.copy(statusMessage = if (error is AuthenticationExpiredException) error.message else fallback,
            showAuthDialog = it.showAuthDialog || error is AuthenticationExpiredException) }
    }

    private fun localSearch(query: String) = catalog.searchLocal(extractYandexTrackId(query) ?: query)

    private fun extractYandexTrackId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.all { it.isDigit() } && trimmed.isNotEmpty()) return trimmed
        return YandexTrackLink.parse(trimmed)?.trackId
    }

    private inline fun <T> cancellableResult(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override fun onCleared() {
        lyricsJob?.cancel()
        playerListener?.let { mediaController?.removeListener(it) }
        controllerReady.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}

internal fun isBluetoothHeadphoneDeviceType(type: Int, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
        (sdkInt >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET)
