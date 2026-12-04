package ru.bezkupyur.app.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.*
import ru.bezkupyur.app.MainActivity
import ru.bezkupyur.app.data.*
import java.io.IOException

/** The service owns the entire timeline and radio continuation, independent of the Activity. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val audioUris = AudioUriCache()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var tracks: Map<String, Track> = emptyMap()
    private var waveJob: Job? = null
    private var queueRevision = 0L
    private var queueIds: List<String> = emptyList()
    private lateinit var auth: AuthStore
    private lateinit var api: YandexMusicApi
    private lateinit var catalog: UncensoredCatalog
    private lateinit var offline: OfflineStore
    private lateinit var durations: DurationCache

    override fun onCreate() {
        super.onCreate()
        auth = AuthStore(this)
        api = YandexMusicApi()
        catalog = UncensoredCatalog(this, api.client)
        offline = OfflineStore(this, api.client)
        durations = DurationCache(this)
        scope.launch(Dispatchers.IO) { catalog.loadFromDisk() }
        val dataSource = ResolvingDataSource.Factory(DefaultDataSource.Factory(this)) { spec ->
            if (spec.uri.scheme != "bezkupyur") spec else {
                val id = spec.uri.lastPathSegment ?: throw IOException("Отсутствует ID трека")
                // ResolvingDataSource runs on ExoPlayer's loader, never the main thread.
                val uri = runBlocking(scope.coroutineContext + Dispatchers.IO) {
                    withTimeout(30_000) {
                        val uid = auth.uid
                        if (offline.isDownloaded(id)) Uri.fromFile(offline.trackFile(id)) else audioUris.get(id, uid) ?: run {
                            val track = tracks[id] ?: catalog.get(id) ?: throw IOException("Трек не найден")
                            val uncensored = catalog.enrich(track)
                            val url = catalog.findWorkingAudioUrl(uncensored.uncensoredUrls)
                                ?: auth.token?.let { api.resolveYandexAudioUrl(it, id) }
                                ?: throw IOException("Трек недоступен. Войдите в Яндекс ID или выберите другую запись")
                            Uri.parse(url).also { if (auth.uid == uid) audioUris.put(id, uid, it) }
                        }
                    }
                }
                spec.withUri(uri)
            }
        }
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource,
                DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)))
            .setAudioAttributes(AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.addListener(object : Player.Listener {
            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                val items = (0 until player.mediaItemCount).map(player::getMediaItemAt)
                val ids = items.map { it.mediaId }
                if (ids != queueIds) {
                    queueIds = ids
                    queueRevision++
                    waveJob?.cancel()
                    waveJob = null
                }
                tracks = items.associate { it.mediaId to it.toTrack() }
                continueWave(player)
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                continueWave(player)
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                player.currentMediaItem?.mediaId?.let(audioUris::remove)
            }
            override fun onEvents(player: Player, events: Player.Events) {
                player.currentMediaItem?.mediaId?.let { durations.put(it, player.duration) }
            }
        })
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Media3 supplies transport actions, a seekable timeline and asynchronous artwork loading.
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build())
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .build()
    }

    private fun continueWave(player: Player) {
        if (player.currentMediaItem?.mediaMetadata?.extras?.getBoolean(WAVE_QUEUE) != true ||
            player.mediaItemCount - player.currentMediaItemIndex > 3 || waveJob?.isActive == true) return
        val token = auth.token ?: return
        val revision = queueRevision
        val ids = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        waveJob = scope.launch {
            // Bounded retry handles a brief outage without an endless busy loop.
            repeat(3) { attempt ->
                try {
                    val next = api.getMyWave(token, ids).filterNot { it.id in ids }.distinctBy { it.id }
                    if (revision != queueRevision || auth.token != token) return@launch
                    if (next.isNotEmpty()) {
                        val ended = player.playbackState == Player.STATE_ENDED
                        player.addMediaItems(next.map { catalog.enrich(it).toMediaItem(wave = true) })
                        if (ended && player.hasNextMediaItem()) {
                            player.seekToNextMediaItem()
                            player.prepare()
                        }
                        return@launch
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Preserve the queue and playing item during a network outage. */ }
                delay(1500L * (attempt + 1))
                if (revision != queueRevision || auth.token != token) return@launch
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE) stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        mediaSession?.run { player.release(); release() }
        mediaSession = null
        super.onDestroy()
    }
}
