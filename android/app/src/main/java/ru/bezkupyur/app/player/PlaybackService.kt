package ru.bezkupyur.app.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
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

/** Owns the playback timeline and audio resolution. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val audioUris = AudioUriCache()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var tracks: Map<String, Track> = emptyMap()
    private lateinit var auth: AuthStore
    private lateinit var settingsStore: SettingsStore
    private lateinit var api: YandexMusicApi
    private lateinit var catalog: UncensoredCatalog
    private lateinit var offline: OfflineStore
    private lateinit var durations: DurationCache

    override fun onCreate() {
        super.onCreate()
        auth = AuthStore(this)
        settingsStore = SettingsStore(this)
        api = YandexMusicApi()
        api.offlineMode = settingsStore.settings.offlineMode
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
                        val settings = settingsStore.settings
                        api.offlineMode = settings.offlineMode
                        if (offline.isDownloaded(id)) Uri.fromFile(offline.trackFile(id))
                        else if (settings.offlineMode) throw IOException("Трек не сохранён для офлайн-прослушивания")
                        else audioUris.get(id, uid, "${settings.autoReplaceUncensored}:${settings.audioQuality}") ?: run {
                            val track = tracks[id] ?: catalog.get(id) ?: throw IOException("Трек не найден")
                            val uncensored = catalog.enrich(track)
                            val localUrl = if (settings.autoReplaceUncensored && uncensored.isUncensored) {
                                catalog.findWorkingAudioUrl(uncensored.uncensoredUrls)
                            } else null
                            val originalId = track.originalYandexTrackId ?: id
                            val url = localUrl
                                ?: auth.token?.let { api.resolveYandexAudioUrl(it, originalId, settings.audioQuality) }
                                ?: throw IOException("Трек недоступен. Войдите в Яндекс ID или выберите другую запись")
                            Uri.parse(url).also {
                                if (auth.uid == uid) audioUris.put(
                                    id, uid, it, "${settings.autoReplaceUncensored}:${settings.audioQuality}"
                                )
                            }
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
        player.addListener(PlayNextOrder(player))
        player.addListener(object : Player.Listener {
            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                val items = (0 until player.mediaItemCount).map(player::getMediaItemAt)
                tracks = items.associate { it.mediaId to it.toTrack() }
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
