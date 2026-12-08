package ru.bezkupyur.app.player

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Rating
import androidx.media3.common.ThumbRating
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import ru.bezkupyur.app.MainActivity
import ru.bezkupyur.app.data.AuthStore
import ru.bezkupyur.app.data.AuthenticationExpiredException
import ru.bezkupyur.app.data.DurationCache
import ru.bezkupyur.app.data.OfflineStore
import ru.bezkupyur.app.data.SettingsStore
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.TrackLikes
import ru.bezkupyur.app.data.UncensoredCatalog
import ru.bezkupyur.app.data.YandexMusicApi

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
    private lateinit var likes: TrackLikes
    private var updatingLikes = false
    private var likesRefreshJob: Job? = null
    private val preferencesListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        updateLikeAction()
        if (key == null || key in setOf("uid", "oauth_token", "offline_mode")) refreshLikes()
    }

    private fun refreshLikes() {
        likesRefreshJob?.cancel()
        likesRefreshJob = scope.launch {
            // Coalesce keys written together by saveAccount and allow auth listeners to finish.
            yield()
            if (settingsStore.settings.offlineMode) return@launch
            api.offlineMode = false
            try {
                likes.refresh(api)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) { /* Keep the last confirmed state. */ }
        }
    }

    private fun updateLikeAction() {
        val session = mediaSession ?: return
        if (updatingLikes) return
        updatingLikes = true
        try {
            val player = session.player
            for (index in 0 until player.mediaItemCount) {
                val item = player.getMediaItemAt(index)
                val rating = ThumbRating(likes.isLiked(item.toTrack()))
                if (item.mediaMetadata.userRating != rating) player.replaceMediaItem(index,
                    item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setUserRating(rating).build()).build())
            }
            val track = player.currentMediaItem?.toTrack()
            session.setCustomLayout(if (track == null) emptyList() else listOf(
                CommandButton.Builder(if (likes.isLiked(track)) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
                    .setSessionCommand(SessionCommand(if (likes.isLiked(track)) UNLIKE else LIKE, Bundle.EMPTY))
                    .setDisplayName(if (likes.isLiked(track)) "Убрать лайк" else "Нравится")
                    .setEnabled(likes.canChange(track))
                    .build()
            ))
        } finally { updatingLikes = false }
    }

    private fun changeLike(track: Track?, desired: Boolean): ListenableFuture<SessionResult> {
        if (track == null || !likes.canChange(track))
            return Futures.immediateFuture(SessionResult(SessionError.ERROR_INVALID_STATE))
        if (likes.isLiked(track) == desired)
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        val result = SettableFuture.create<SessionResult>()
        scope.launch {
            try {
                api.offlineMode = settingsStore.settings.offlineMode
                val changed = likes.toggle(track, api)
                result.set(SessionResult(if (changed == null) SessionError.ERROR_INVALID_STATE else SessionResult.RESULT_SUCCESS))
            } catch (error: CancellationException) {
                result.cancel(false)
                throw error
            } catch (error: Exception) {
                result.set(SessionResult(if (error is AuthenticationExpiredException)
                    SessionError.ERROR_SESSION_AUTHENTICATION_EXPIRED else SessionError.ERROR_IO))
            }
        }
        return result
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val defaults = super.onConnect(session, controller)
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(defaults.availableSessionCommands.buildUpon()
                    .add(SessionCommand(LIKE, Bundle.EMPTY)).add(SessionCommand(UNLIKE, Bundle.EMPTY)).build())
                .setAvailablePlayerCommands(defaults.availablePlayerCommands)
                .build()
        }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> =
            when (customCommand.customAction) {
                LIKE, UNLIKE -> changeLike(session.player.currentMediaItem?.toTrack(), customCommand.customAction == LIKE)
                else -> super.onCustomCommand(session, controller, customCommand, args)
            }

        override fun onSetRating(session: MediaSession, controller: MediaSession.ControllerInfo,
            rating: Rating): ListenableFuture<SessionResult> =
            onSetRating(session, controller, session.player.currentMediaItem?.mediaId.orEmpty(), rating)

        override fun onSetRating(session: MediaSession, controller: MediaSession.ControllerInfo,
            mediaId: String, rating: Rating): ListenableFuture<SessionResult> {
            if (rating !is ThumbRating || !rating.isRated)
                return Futures.immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
            val item = session.player.currentMediaItem?.takeIf { it.mediaId == mediaId }
            return changeLike(item?.toTrack(), rating.isThumbsUp)
        }
    }

    companion object {
        internal const val LIKE = "ru.bezkupyur.app.LIKE"
        internal const val UNLIKE = "ru.bezkupyur.app.UNLIKE"
    }

    override fun onCreate() {
        super.onCreate()
        auth = AuthStore(this)
        settingsStore = SettingsStore(this)
        api = YandexMusicApi()
        api.offlineMode = settingsStore.settings.offlineMode
        catalog = UncensoredCatalog(this, api.client)
        offline = OfflineStore(this, api.client)
        durations = DurationCache(this)
        likes = TrackLikes.get(this)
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
                            if (catalog.size == 0 || catalog.get(id) == null) catalog.loadFromDisk()
                            val track = tracks[id] ?: catalog.get(id) ?: throw IOException("Трек не найден")
                            val uncensored = catalog.enrich(track)
                            val candidateUrls = (uncensored.uncensoredUrls + track.uncensoredUrls).distinct()
                            val shouldPreferUncensored = settings.autoReplaceUncensored &&
                                (uncensored.isUncensored || candidateUrls.isNotEmpty())
                            val localUrl = if (shouldPreferUncensored) {
                                catalog.findWorkingAudioUrl(candidateUrls)
                            } else null
                            val originalId = track.originalYandexTrackId ?: id
                            val url = localUrl
                                ?: auth.token?.let { api.resolveYandexAudioUrl(it, originalId, settings.audioQuality) }
                                ?: throw IOException("Трек недоступен. Войдите в Яндекс ID или выберите другую запись")
                            Uri.parse(url).also {
                                if (auth.uid == uid && (!shouldPreferUncensored || localUrl != null)) audioUris.put(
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
                updateLikeAction()
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                updateLikeAction()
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
            .setCallback(sessionCallback)
            .setSessionActivity(pendingIntent)
            .build()
        getSharedPreferences("bezkupyur_auth", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(preferencesListener)
        getSharedPreferences("bezkupyur_settings", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(preferencesListener)
        scope.launch { likes.state.collect { updateLikeAction() } }
        refreshLikes()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE) stopSelf()
    }

    override fun onDestroy() {
        getSharedPreferences("bezkupyur_auth", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(preferencesListener)
        getSharedPreferences("bezkupyur_settings", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(preferencesListener)
        scope.cancel()
        mediaSession?.run { player.release(); release() }
        mediaSession = null
        super.onDestroy()
    }
}
