package ru.bezkupyur.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.bezkupyur.app.ui.PlaybackProgress
import ru.bezkupyur.app.ui.PlaybackState

class PlaybackProgressTest {
    @get:Rule val compose = createComposeRule()

    @Test fun wavesMoveWhilePlayingAndSettleOnPauseAndBuffering() {
        var playback by mutableStateOf(PlaybackState.Paused)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color.White)) {
                Box(Modifier.width(320.dp).background(Color.Black)) {
                    PlaybackProgress(0.8f, 100_000L, playback, {})
                }
            }
        }
        val track = compose.onNodeWithTag("playback-progress-track", useUnmergedTree = true)
        fun pixels(): IntArray = track.captureToImage().let { image ->
            IntArray(image.width * image.height).also { image.readPixels(it) }
        }
        val flat = pixels()
        compose.mainClock.advanceTimeBy(600)
        assertArrayEquals("Paused timeline must stay still", flat, pixels())
        for (restingState in listOf(PlaybackState.Paused, PlaybackState.Buffering)) {
            compose.runOnIdle { playback = PlaybackState.Playing }
            compose.mainClock.advanceTimeBy(500)
            val first = pixels()
            assertFalse("Playing must raise the micro-wave from the flat track", flat.contentEquals(first))
            compose.mainClock.advanceTimeBy(600)
            assertFalse("Playing micro-wave must move", first.contentEquals(pixels()))
            compose.runOnIdle { playback = restingState }
            compose.mainClock.advanceTimeBy(64)
            assertFalse("Micro-wave must settle gradually", flat.contentEquals(pixels()))
            compose.mainClock.advanceTimeBy(500)
            assertArrayEquals("Pause and buffering must flatten the micro-wave", flat, pixels())
            compose.mainClock.advanceTimeBy(600)
            assertArrayEquals("Resting timeline must stay still", flat, pixels())
        }
    }

    @Test fun trackHasSolidDotThumbAndPlayedContrastInBothDirections() {
        var progress by mutableFloatStateOf(0.25f)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                MaterialTheme(colorScheme = lightColorScheme(primary = Color.White, onSurface = Color.White)) {
                    Box(Modifier.width(320.dp).background(Color.Black)) {
                        PlaybackProgress(progress, 100_000L, PlaybackState.Paused, {})
                    }
                }
            }
        }
        for (layout in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            for (fraction in listOf(0f, 0.25f, 0.75f, 1f)) {
                compose.runOnIdle { direction = layout; progress = fraction }
                val thumb = compose.onNodeWithTag("playback-progress-thumb", useUnmergedTree = true)
                    .captureToImage().toPixelMap()
                assertTrue("Solid dot thumb centre must be filled",
                    thumb[thumb.width / 2, thumb.height / 2].red > 0.9f)
                val track = compose.onNodeWithTag("playback-progress-track", useUnmergedTree = true)
                    .captureToImage().toPixelMap()
                if (fraction > 0f && fraction < 1f) {
                    val left = track[track.width / 8, track.height / 2].red
                    val right = track[track.width * 7 / 8, track.height / 2].red
                    assertTrue("Played segment must be brighter than remaining segment",
                        if (layout == LayoutDirection.Ltr) left > right else right > left)
                }
            }
        }
    }

    @Test fun pressExpandsDotAndReleaseRestoresItWithoutResizingThumb() {
        var enabled by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color.White)) {
                Box(Modifier.width(320.dp).background(Color.Black)) {
                    PlaybackProgress(0.5f, if (enabled) 100_000L else 0L, PlaybackState.Playing, {})
                }
            }
        }
        val slider = compose.onNodeWithContentDescription("Позиция воспроизведения")
        val thumb = compose.onNodeWithTag("playback-progress-thumb", useUnmergedTree = true)
        fun dotTop(): Int {
            val pixels = thumb.captureToImage().toPixelMap()
            return (0 until pixels.height).first { y ->
                pixels[pixels.width / 2, y].red > 0.1f
            }
        }
        val bounds = thumb.fetchSemanticsNode().boundsInRoot
        val restingTop = dotTop()
        slider.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(300)
        assertTrue("Pressed solid dot must grow", dotTop() < restingTop)
        assertEquals(bounds, thumb.fetchSemanticsNode().boundsInRoot)
        slider.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(300)
        assertEquals(restingTop, dotTop())
        compose.runOnIdle { enabled = false }
        compose.mainClock.advanceTimeBy(100)
        slider.assertIsNotEnabled()
        val disabledTop = dotTop()
        slider.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(300)
        assertEquals("Disabled dot must stay at rest", disabledTop, dotTop())
        slider.performTouchInput { up() }
    }
}
