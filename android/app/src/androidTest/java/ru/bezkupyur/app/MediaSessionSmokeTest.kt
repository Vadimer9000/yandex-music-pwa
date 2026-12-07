package ru.bezkupyur.app

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.media3.common.HeartRating
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.ThumbRating
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.bezkupyur.app.data.AppSettings
import ru.bezkupyur.app.data.AuthStore
import ru.bezkupyur.app.data.SettingsStore
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.player.PlaybackService
import ru.bezkupyur.app.player.toMediaItem

@RunWith(AndroidJUnit4::class)
class MediaSessionSmokeTest {
    @get:Rule val compose = createComposeRule()

    @OptIn(UnstableApi::class)
    @Test fun serviceUpdatesLikeActionAndRatingOnTrackAndAccountChanges() {
        compose.setContent { Text("Проверка системного лайка") }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val auth = AuthStore(app)
        val settings = SettingsStore(app)
        val previousSettings = settings.settings
        // Confirmed cached likes remain visible offline; mutations must be disabled.
        compose.runOnIdle {
            app.getSharedPreferences("bezkupyur_track_likes", 0).edit()
                .putStringSet("ids:like-smoke", setOf("123")).commit()
            auth.token = "test-token"
            auth.uid = "like-smoke"
            settings.settings = AppSettings(offlineMode = true)
        }
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        lateinit var future: com.google.common.util.concurrent.ListenableFuture<MediaController>
        compose.runOnIdle { future = MediaController.Builder(app, token).buildAsync() }
        val controller = future.get(15, TimeUnit.SECONDS)
        fun awaitLike(liked: Boolean) {
            compose.waitUntil(5_000) {
                val matches = AtomicBoolean(false)
                instrumentation.runOnMainSync {
                    val button = controller.customLayout.singleOrNull()
                    matches.set(button != null && button.displayName.toString() == (if (liked) "Убрать лайк" else "Нравится") &&
                        !button.isEnabled && (controller.mediaMetadata.userRating as? ThumbRating)?.isThumbsUp == liked)
                }
                matches.get()
            }
        }
        fun result(command: () -> ListenableFuture<SessionResult>): Int {
            lateinit var response: ListenableFuture<SessionResult>
            compose.runOnIdle { response = command() }
            // Never block the controller/service application looper on a session response.
            return response.get(5, TimeUnit.SECONDS).resultCode
        }
        try {
            compose.runOnIdle {
                controller.setMediaItems(listOf(
                    Track("local", "Liked", "Artist", originalYandexTrackId = "123").toMediaItem(),
                    Track("456", "Other", "Artist").toMediaItem()))
            }
            awaitLike(true)
            assertEquals(SessionResult.RESULT_ERROR_INVALID_STATE, result {
                controller.sendCustomCommand(SessionCommand(PlaybackService.UNLIKE, Bundle.EMPTY), Bundle.EMPTY)
            })
            assertEquals(SessionResult.RESULT_ERROR_INVALID_STATE, result {
                controller.setRating(ThumbRating(false))
            })
            assertEquals(SessionResult.RESULT_ERROR_BAD_VALUE, result {
                controller.setRating(ThumbRating())
            })
            assertEquals(SessionResult.RESULT_ERROR_BAD_VALUE, result {
                controller.setRating(HeartRating(true))
            })
            assertEquals(SessionResult.RESULT_ERROR_INVALID_STATE, result {
                controller.setRating("456", ThumbRating(true))
            })
            awaitLike(true)
            compose.runOnIdle {
                assertEquals("local", controller.currentMediaItem?.mediaId)
                assertEquals(2, controller.mediaItemCount)
            }
            compose.runOnIdle { controller.seekToNextMediaItem() }
            awaitLike(false)
            assertEquals(SessionResult.RESULT_ERROR_INVALID_STATE, result {
                controller.sendCustomCommand(SessionCommand(PlaybackService.LIKE, Bundle.EMPTY), Bundle.EMPTY)
            })
            awaitLike(false)
            compose.runOnIdle { controller.seekToPreviousMediaItem() }
            awaitLike(true)
            compose.runOnIdle { auth.clear() }
            awaitLike(false)
            assertEquals(SessionResult.RESULT_ERROR_INVALID_STATE, result {
                controller.sendCustomCommand(SessionCommand(PlaybackService.LIKE, Bundle.EMPTY), Bundle.EMPTY)
            })
            compose.runOnIdle { controller.clearMediaItems() }
            compose.waitUntil(5_000) {
                val empty = AtomicBoolean(false)
                instrumentation.runOnMainSync {
                    empty.set(controller.customLayout.isEmpty() && controller.currentMediaItem == null)
                }
                empty.get()
            }
            assertEquals(SessionResult.RESULT_ERROR_INVALID_STATE, result {
                controller.sendCustomCommand(SessionCommand(PlaybackService.LIKE, Bundle.EMPTY), Bundle.EMPTY)
            })
        } finally {
            compose.runOnIdle {
                controller.release()
                auth.clear()
                settings.settings = previousSettings
                app.getSharedPreferences("bezkupyur_track_likes", 0).edit().remove("ids:like-smoke").commit()
                app.stopService(Intent(app, PlaybackService::class.java))
            }
        }
    }

    @Test fun serviceDecodesLocalMp3AndHandlesPlayPauseSeek() {
        compose.setContent { Text("Проверка воспроизведения") }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val audio = File.createTempFile("playback-test-", ".mp3", app.cacheDir)
        instrumentation.context.assets.open("silence.mp3").use { input ->
            audio.outputStream().use { input.copyTo(it) }
        }
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        lateinit var future: com.google.common.util.concurrent.ListenableFuture<MediaController>
        compose.runOnIdle { future = MediaController.Builder(app, token).buildAsync() }
        val controller = future.get(15, TimeUnit.SECONDS)
        try {
            val ready = AtomicBoolean(false)
            val playing = AtomicBoolean(false)
            val error = AtomicReference<PlaybackException?>(null)
            compose.runOnIdle {
                controller.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) { ready.set(playbackState == Player.STATE_READY) }
                    override fun onIsPlayingChanged(isPlaying: Boolean) { playing.set(isPlaying) }
                    override fun onPlayerError(exception: PlaybackException) { error.set(exception) }
                })
                controller.setMediaItems((0..2).map { index ->
                    MediaItem.Builder().setMediaId("smoke-$index").setUri(Uri.fromFile(audio))
                        .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder()
                            .setTitle("Track $index").setArtist("Artist").build()).build()
                }, 1, 0L)
                controller.prepare()
                controller.play()
            }
            compose.waitUntil(15_000) { (ready.get() && playing.get()) || error.get() != null }
            assertNull("Media3 failed to decode the MP3", error.get())
            compose.runOnIdle {
                assertEquals("smoke-1", controller.currentMediaItem?.mediaId)
                assertEquals(3, controller.mediaItemCount)
                listOf(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM).forEach { assertTrue(controller.isCommandAvailable(it)) }
                controller.seekToNextMediaItem()
            }
            compose.waitUntil(5000) {
                val current = AtomicBoolean(false)
                instrumentation.runOnMainSync { current.set(controller.currentMediaItem?.mediaId == "smoke-2") }
                current.get()
            }
            compose.runOnIdle {
                controller.seekToPreviousMediaItem()
            }
            compose.waitUntil(5000) {
                val current = AtomicBoolean(false)
                instrumentation.runOnMainSync { current.set(controller.currentMediaItem?.mediaId == "smoke-1" && controller.duration > 0) }
                current.get()
            }
            compose.runOnIdle {
                assertEquals("Track 1", controller.mediaMetadata.title.toString())
                assertTrue(controller.duration > 0)
                controller.pause()
                controller.seekTo(1000)
                assertFalse(controller.playWhenReady)
                controller.seekTo((controller.duration - 150).coerceAtLeast(0))
                controller.play()
            }
            compose.waitUntil(7000) {
                val advanced = AtomicBoolean(false)
                instrumentation.runOnMainSync { advanced.set(controller.currentMediaItem?.mediaId == "smoke-2" && controller.isPlaying) }
                advanced.get()
            }
        } finally {
            compose.runOnIdle { controller.release() }
            app.stopService(Intent(app, PlaybackService::class.java))
            audio.delete()
        }
    }
}
