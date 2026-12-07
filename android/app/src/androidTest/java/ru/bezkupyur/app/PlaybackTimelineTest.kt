package ru.bezkupyur.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.bezkupyur.app.ui.MusicTheme
import ru.bezkupyur.app.ui.PlaybackScrubber
import kotlin.math.abs

class PlaybackTimelineTest {
    @get:Rule val compose = createComposeRule()

    @Test fun wavesAnimateOnlyWhilePlayingAndFreezeOnPause() {
        var playing by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MusicTheme {
                Box(Modifier.width(320.dp).background(Color.Black)) {
                    PlaybackScrubber(60f, {}, {}, true, 0f..100f, isPlaying = playing)
                }
            }
        }
        val paused = pixels()
        compose.mainClock.advanceTimeBy(600)
        assertArrayEquals(paused, pixels())
        compose.runOnIdle { playing = true }
        compose.mainClock.advanceTimeBy(100)
        val first = pixels()
        compose.mainClock.advanceTimeBy(600)
        assertFalse("Playing waves must move", first.contentEquals(pixels()))
        compose.runOnIdle { playing = false }
        compose.mainClock.advanceTimeByFrame()
        val stopped = pixels()
        compose.mainClock.advanceTimeBy(600)
        assertArrayEquals("Pause must preserve the wave shape", stopped, pixels())
        compose.runOnIdle { playing = true }
        compose.mainClock.advanceTimeBy(700)
        assertFalse("Resume must restart motion", stopped.contentEquals(pixels()))
    }

    @Test fun seekingClipsWavesAcrossPlayedPartInBothDirectionsAtNarrowWidth() {
        var position by mutableFloatStateOf(25f)
        var enabled by mutableStateOf(true)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                MusicTheme {
                    Box(Modifier.width(320.dp).background(Color.Black)) {
                        PlaybackScrubber(position, { position = it }, {}, enabled, 0f..100f)
                    }
                }
            }
        }
        val scrubber = compose.onNodeWithContentDescription("Позиция воспроизведения")
        for (layout in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            compose.runOnIdle { direction = layout }
            for (target in listOf(75f, 20f, 100f, 0f)) {
                scrubber.performSemanticsAction(SemanticsActions.SetProgress) { it(target) }
                assertWaveExtent(target / 100f, layout)
            }
        }
        compose.runOnIdle { position = 60f; enabled = false }
        scrubber.assertIsNotEnabled()
        assertWaveExtent(0f, direction)
    }

    private fun timeline(): ImageBitmap =
        compose.onNodeWithTag("playback-timeline", useUnmergedTree = true).captureToImage()

    private fun pixels(): IntArray = timeline().let { image ->
        IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    private fun assertWaveExtent(fraction: Float, direction: LayoutDirection) {
        val image = timeline()
        val pixels = image.toPixelMap()
        // Only inspect above the line and thumb. Background is black; waves are coloured.
        val columns = (0 until image.width).filter { x ->
            (0 until image.height / 4).any { y ->
                val color = pixels[x, y]
                abs(color.red - color.blue) > 0.05f || abs(color.green - color.blue) > 0.05f
            }
        }
        if (fraction == 0f) {
            assertTrue("No waves at zero progress or when disabled", columns.isEmpty())
        } else {
            assertTrue("Waves must be visible", columns.isNotEmpty())
            val playedColumns = columns.map { x ->
                if (direction == LayoutDirection.Ltr) x else image.width - 1 - x
            }
            assertTrue("Waves must stop at the seek position",
                playedColumns.all { it <= image.width * fraction + 1 })
            assertTrue("Waves must cover the played part, starting at the track origin",
                playedColumns.min() < image.width * 0.1f)
            assertTrue("Waves must extend along the played part",
                playedColumns.max() > image.width * fraction * 0.6f)
        }
    }
}
