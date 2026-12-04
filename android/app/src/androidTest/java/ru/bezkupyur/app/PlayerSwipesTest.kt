package ru.bezkupyur.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.bezkupyur.app.ui.playerSwipes

class PlayerSwipesTest {
    @get:Rule val compose = createComposeRule()

    @Test fun playerDirectionsAndHapticsFireOncePerSwipe() {
        val actions = mutableListOf<String>()
        var feedback = 0
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { feedback++ }
            }) {
                Box(Modifier.size(300.dp).testTag("surface").playerSwipes("track",
                    onLeft = { actions += "next" }, onRight = { actions += "previous" },
                    onUp = { actions += "open" }, onDown = { actions += "close" }))
            }
        }
        compose.onNodeWithTag("surface").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithTag("surface").performTouchInput { swipeRight() }
        compose.waitForIdle()
        compose.onNodeWithTag("surface").performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNodeWithTag("surface").performTouchInput { swipeDown() }
        compose.runOnIdle {
            assertEquals(listOf("next", "previous", "open", "close"), actions)
            assertEquals(4, feedback)
        }
    }

    @Test fun cancellationDoesNotSwitchTracks() {
        var switches = 0
        compose.setContent {
            Box(Modifier.size(300.dp).testTag("surface").playerSwipes("track", onLeft = { switches++ }))
        }
        compose.onNodeWithTag("surface").performTouchInput {
            down(centerRight)
            moveTo(centerLeft, 200)
            cancel()
        }
        compose.runOnIdle { assertEquals(0, switches) }
    }

    @Test fun rowSwipeTogglesLikeAndYieldsVerticalScrolling() {
        var liked = true
        var scrollPosition = 0
        compose.setContent {
            val scroll = rememberScrollState()
            scrollPosition = scroll.value
            Column(Modifier.size(300.dp).verticalScroll(scroll)) {
                Box(Modifier.fillMaxWidth().height(250.dp).testTag("row")
                    .playerSwipes("track", onLeft = { liked = !liked }))
                Spacer(Modifier.height(1000.dp))
            }
        }
        compose.onNodeWithTag("row").performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(false, liked) }
        compose.onNodeWithTag("row").performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(true, liked) }
        compose.onNodeWithTag("row").performTouchInput { swipeUp() }
        compose.runOnIdle {
            assertTrue(scrollPosition > 0)
            assertEquals(true, liked)
        }
    }

    @Test fun scrubberAndChipsRemainOutsideGestureSurface() {
        var switches = 0
        var position = 0f
        var chipScroll = 0
        compose.setContent {
            val value = remember { mutableFloatStateOf(0.5f) }
            val scroll = rememberScrollState()
            chipScroll = scroll.value
            Column(Modifier.width(300.dp)) {
                Box(Modifier.size(200.dp).playerSwipes("track", onLeft = { switches++ }))
                Slider(value = value.floatValue, onValueChange = { value.floatValue = it; position = it },
                    modifier = Modifier.testTag("scrubber"))
                Row(Modifier.horizontalScroll(scroll).testTag("chips")) {
                    repeat(12) { Text("Чип $it", Modifier.width(90.dp)) }
                }
            }
        }
        compose.onNodeWithTag("scrubber").performTouchInput { swipeRight() }
        compose.onNodeWithTag("chips").performTouchInput { swipeLeft() }
        compose.runOnIdle {
            assertTrue(position > 0.5f)
            assertTrue(chipScroll > 0)
            assertEquals(0, switches)
        }
    }
}
