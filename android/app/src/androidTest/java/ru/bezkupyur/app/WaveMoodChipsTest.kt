package ru.bezkupyur.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.bezkupyur.app.data.WaveSettings
import ru.bezkupyur.app.ui.MusicTheme
import ru.bezkupyur.app.ui.WaveMoodChips

@RunWith(AndroidJUnit4::class)
class WaveMoodChipsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun narrowChipsSelectMoodAndPreserveOtherSettings() {
        val settings = mutableStateOf(WaveSettings("discover", "all", "russian"))
        val enabled = mutableStateOf(true)
        compose.setContent {
            MusicTheme {
                // Match the screen's outer inset and card padding at 320 dp.
                Box(Modifier.width(320.dp).padding(horizontal = 36.dp)) {
                    WaveMoodChips(settings.value, enabled.value) { settings.value = it }
                }
            }
        }
        compose.onNodeWithTag("wave-mood-all").assertIsDisplayed().assertIsSelected()
        listOf("active", "calm", "all").forEach { mood ->
            compose.onNodeWithTag("wave-mood-$mood").assertIsDisplayed().performClick().assertIsSelected()
            compose.runOnIdle { assertEquals(WaveSettings("discover", mood, "russian"), settings.value) }
        }
        compose.runOnIdle { settings.value = settings.value.copy(moodEnergy = "fun") }
        listOf("all", "active", "calm").forEach { mood ->
            compose.onNodeWithTag("wave-mood-$mood").assertIsNotSelected()
        }
        compose.runOnIdle { enabled.value = false }
        listOf("all", "active", "calm").forEach { mood ->
            compose.onNodeWithTag("wave-mood-$mood").assertIsNotEnabled()
        }
    }
}
