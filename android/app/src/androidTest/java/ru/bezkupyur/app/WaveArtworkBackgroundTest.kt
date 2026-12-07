package ru.bezkupyur.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import ru.bezkupyur.app.ui.WaveArtworkBackground

class WaveArtworkBackgroundTest {
    @get:Rule val compose = createComposeRule()

    @Test fun motionFreezesAtCurrentPositionAndResumesWithoutRecomposingHost() {
        var playing by mutableStateOf(false)
        var compositions = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val tint = remember { mutableStateOf(Color(0xFFDA6A40)) }
            SideEffect { compositions++ }
            Box(Modifier.size(320.dp, 400.dp).background(Color.Black)) {
                WaveArtworkBackground(tint, playing, Modifier.matchParentSize())
            }
        }
        val resting = pixels()
        compose.mainClock.advanceTimeBy(800)
        assertArrayEquals(resting, pixels())
        compose.runOnIdle { playing = true }
        compose.mainClock.advanceTimeBy(100)
        val first = pixels()
        val beforeMotion = compose.runOnIdle { compositions }
        compose.mainClock.advanceTimeBy(2_000)
        assertFalse("Playing must move and pulse the light spots", first.contentEquals(pixels()))
        compose.runOnIdle { assertEquals(beforeMotion, compositions) }
        compose.runOnIdle { playing = false }
        compose.mainClock.advanceTimeByFrame()
        val stopped = pixels()
        assertFalse("Pause must preserve the advanced phase", resting.contentEquals(stopped))
        compose.mainClock.advanceTimeBy(2_000)
        assertArrayEquals("Paused spots must stay exactly in place", stopped, pixels())
        compose.runOnIdle { playing = true }
        // The first frame establishes the new animation's time origin at the retained phase.
        compose.mainClock.advanceTimeByFrame()
        assertArrayEquals("Resume must not reset the phase", stopped, pixels())
        compose.mainClock.advanceTimeBy(2_000)
        assertFalse("Resume must continue movement", stopped.contentEquals(pixels()))
    }

    @Test fun newArtworkCrossfadesWhilePausedAndThenStopsDrawing() {
        var target by mutableStateOf(Color.Red)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val tint = animateColorAsState(target, tween(450), label = "test artwork tint")
            Box(Modifier.size(320.dp, 400.dp).background(Color.Black)) {
                WaveArtworkBackground(tint, false, Modifier.matchParentSize())
            }
        }
        val red = pixels()
        compose.runOnIdle { target = Color.Blue }
        compose.mainClock.advanceTimeByFrame()
        assertArrayEquals("New artwork must start with the previous palette", red, pixels())
        compose.mainClock.advanceTimeBy(224)
        val intermediate = pixels()
        assertFalse("Palette must change gradually", red.contentEquals(intermediate))
        compose.mainClock.advanceTimeBy(600)
        val blue = pixels()
        assertFalse("Palette must reach the new artwork color", intermediate.contentEquals(blue))
        compose.mainClock.advanceTimeBy(2_000)
        assertArrayEquals("No motion after a paused palette transition", blue, pixels())
    }

    private fun pixels(): IntArray = compose.onNodeWithTag("wave-artwork-background")
        .captureToImage().let { image ->
            IntArray(image.width * image.height).also { image.readPixels(it) }
        }
}
