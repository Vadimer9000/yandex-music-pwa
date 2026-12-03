package ru.bezkupyur.app

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.bezkupyur.app.player.PlaybackService
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class MediaSessionSmokeTest {
    @get:Rule val compose = createComposeRule()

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
                controller.setMediaItem(MediaItem.Builder().setMediaId("smoke-track").setUri(Uri.fromFile(audio)).build())
                controller.prepare()
                controller.play()
            }
            compose.waitUntil(15_000) { (ready.get() && playing.get()) || error.get() != null }
            assertNull("Media3 failed to decode the MP3", error.get())
            compose.runOnIdle {
                assertEquals("smoke-track", controller.currentMediaItem?.mediaId)
                assertTrue(controller.duration > 0)
                controller.pause()
                controller.seekTo(1000)
                assertFalse(controller.playWhenReady)
            }
        } finally {
            compose.runOnIdle { controller.release() }
            app.stopService(Intent(app, PlaybackService::class.java))
            audio.delete()
        }
    }
}
