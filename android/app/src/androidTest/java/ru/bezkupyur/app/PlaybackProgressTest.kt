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
            assertFalse("Playing must raise the waves above the flat track", flat.contentEquals(first))
            compose.mainClock.advanceTimeBy(600)
            assertFalse("Playing waves must move", first.contentEquals(pixels()))
            compose.runOnIdle { playback = restingState }
            compose.mainClock.advanceTimeBy(64)
            assertFalse("Waves must settle gradually", flat.contentEquals(pixels()))
            compose.mainClock.advanceTimeBy(500)
            assertArrayEquals("Pause and buffering must flatten the waves", flat, pixels())
            compose.mainClock.advanceTimeBy(600)
            assertArrayEquals("Resting timeline must stay still", flat, pixels())
        }
    }

    @Test fun trackHasGapsAndHollowThumbAtNarrowWidthInBothDirections() {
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
                assertEquals("Ring centre must show the background", Color.Black,
                    thumb[thumb.width / 2, thumb.height / 2])
                val track = compose.onNodeWithTag("playback-progress-track", useUnmergedTree = true)
                    .captureToImage().toPixelMap()
                val visualFraction = if (layout == LayoutDirection.Ltr) fraction else 1f - fraction
                val x = (track.width * visualFraction).toInt().coerceIn(0, track.width - 1)
                assertEquals("Track must leave a gap at the thumb", Color.Black, track[x, track.height / 2])
                if (fraction > 0f && fraction < 1f) {
                    val left = track[track.width / 8, track.height / 2].red
                    val right = track[track.width * 7 / 8, track.height / 2].red
                    assertTrue("Played segment must be brighter than remaining segment",
                        if (layout == LayoutDirection.Ltr) left > right else right > left)
                }
            }
        }
    }

    @Test fun pressExpandsRingAndReleaseRestoresItWithoutResizingThumb() {
        var enabled by mutableStateOf(true)
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color.White)) {
                Box(Modifier.width(320.dp).background(Color.Black)) {
                    PlaybackProgress(0.5f, if (enabled) 100_000L else 0L, PlaybackState.Playing, {})
                }
            }
        }
        val slider = compose.onNodeWithContentDescription("Позиция воспроизведения")
        val thumb = compose.onNodeWithTag("playback-progress-thumb", useUnmergedTree = true)
        fun ringTop(): Int {
            val pixels = thumb.captureToImage().toPixelMap()
            return (0 until pixels.height).first { y ->
                pixels[pixels.width / 2, y].red > 0.1f
            }
        }
        val bounds = thumb.fetchSemanticsNode().boundsInRoot
        val restingTop = ringTop()
        slider.performTouchInput { down(center) }
        assertTrue("Pressed ring must grow", ringTop() < restingTop)
        assertEquals(bounds, thumb.fetchSemanticsNode().boundsInRoot)
        slider.performTouchInput { up() }
        assertEquals(restingTop, ringTop())
        compose.runOnIdle { enabled = false }
        slider.assertIsNotEnabled()
        val disabledTop = ringTop()
        slider.performTouchInput { down(center) }
        assertEquals("Disabled ring must stay at rest", disabledTop, ringTop())
        slider.performTouchInput { up() }
    }
}
