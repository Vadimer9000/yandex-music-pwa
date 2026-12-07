package ru.bezkupyur.app

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.bezkupyur.app.ui.MusicTheme
import ru.bezkupyur.app.ui.PlaybackProgress
import ru.bezkupyur.app.ui.PlaybackState

class PlaybackProgressSeekTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tapDragPreviewAndDisabledSeekingAtNarrowWidth() {
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val duration = mutableLongStateOf(100_000L)
        val seeks = mutableListOf<Float>()
        val progress = mutableStateOf(0.2f)
        val previews = mutableListOf<Float?>()
        var parentDrags = 0
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                MusicTheme {
                    Box(Modifier.width(320.dp).pointerInput(Unit) {
                        detectVerticalDragGestures { _, _ -> parentDrags++ }
                    }) {
                        // Deliberately delay external progress to exercise the local preview.
                        PlaybackProgress(progress.value, duration.longValue, PlaybackState.Paused,
                            { seeks.add(it) }, onScrubPreview = { previews.add(it) })
                    }
                }
            }
        }
        val timeline = compose.onNodeWithContentDescription("Позиция воспроизведения")
        for (layout in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            compose.runOnIdle { direction.value = layout; seeks.clear() }
            timeline.performTouchInput {
                click(Offset(width * 0.75f, centerY))
            }
            compose.runOnIdle {
                assertTrue(seeks.isNotEmpty())
                assertEquals(if (layout == LayoutDirection.Ltr) 0.75f else 0.25f, seeks.last(), 0.06f)
            }
            timeline.performTouchInput {
                down(Offset(width * 0.5f, centerY))
                moveTo(Offset(width * 0.9f, centerY))
            }
            val preview = timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
            assertEquals(if (layout == LayoutDirection.Ltr) 0.9f else 0.1f, preview, 0.06f)
            compose.runOnIdle { progress.value = 0.4f }
            assertEquals(preview, timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, 0.001f)
            // Vertical drift must not transfer the gesture to a scrolling/swiping parent.
            timeline.performTouchInput {
                moveTo(Offset(width * 0.65f, centerY + height * 0.4f))
            }
            val continuedPreview = timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
            assertEquals(if (layout == LayoutDirection.Ltr) 0.65f else 0.35f, continuedPreview, 0.06f)
            compose.runOnIdle {
                assertEquals(continuedPreview, seeks.last(), 0.001f)
            }
            compose.runOnIdle {
                assertEquals(continuedPreview, previews.last()!!, 0.001f)
                assertEquals(0, parentDrags)
            }
            timeline.performTouchInput { up() }
            compose.runOnIdle { assertEquals(null, previews.last()) }
            compose.runOnIdle { assertTrue(seeks.all { it.isFinite() && it in 0f..1f }) }
            val restored = timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
            assertEquals(0.4f, restored, 0.001f)
        }
        timeline.performTouchInput { down(center); moveTo(Offset(width * 0.8f, centerY)); cancel() }
        compose.runOnIdle { assertEquals(null, previews.last()) }
        for (unknownDuration in listOf(0L, -1L)) {
            compose.runOnIdle { duration.longValue = unknownDuration; seeks.clear() }
            timeline.performTouchInput {
                click(center)
                swipe(Offset(0f, centerY), Offset(width.toFloat(), centerY))
            }
            compose.runOnIdle { assertTrue(seeks.isEmpty()) }
        }
    }
}
