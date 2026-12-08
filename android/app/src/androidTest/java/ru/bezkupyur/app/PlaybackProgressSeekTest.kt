package ru.bezkupyur.app

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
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

    @Test fun releaseThatFirstCrossesTouchSlopCommitsFinalPosition() {
        val seeks = mutableListOf<Float>()
        val previews = mutableListOf<Float?>()
        compose.setContent {
            MusicTheme {
                Box(Modifier.width(320.dp)) {
                    PlaybackProgress(0.2f, 100_000L, PlaybackState.Paused,
                        { seeks.add(it) }, onScrubPreview = { previews.add(it) })
                }
            }
        }
        compose.onNodeWithContentDescription("Позиция воспроизведения").performTouchInput {
            down(center)
            // Change the up coordinates without emitting an intermediate move.
            updatePointerTo(0, Offset(width * 0.8f, centerY))
            up()
        }
        compose.runOnIdle {
            assertEquals(1, seeks.size)
            assertEquals(0.8f, seeks.single(), 0.001f)
            assertEquals(null, previews.last())
        }
    }

    @Test fun continuousScrubClampsEdgesAndCommitsOnceAcrossPlaybackChanges() {
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val playback = mutableStateOf(PlaybackState.Playing)
        val progress = mutableStateOf(0.2f)
        val seeks = mutableListOf<Float>()
        val previews = mutableListOf<Float?>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                MusicTheme {
                    Box(Modifier.width(320.dp)) {
                        PlaybackProgress(progress.value, 100_000L, playback.value,
                            onSeek = { seeks.add(it); progress.value = it },
                            onScrubPreview = { previews.add(it) })
                    }
                }
            }
        }
        val timeline = compose.onNodeWithContentDescription("Позиция воспроизведения")
        for (layout in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            compose.runOnIdle { direction.value = layout; seeks.clear(); playback.value = PlaybackState.Playing }
            compose.mainClock.advanceTimeByFrame()
            timeline.performTouchInput { down(center); moveTo(Offset(width * 0.8f, centerY)) }
            for ((x, expected) in listOf(-0.2f to 0f, 1.2f to 1f, 0.65f to 0.65f)) {
                // A frame, a player tick and buffering must not interrupt the gesture.
                compose.runOnIdle { playback.value = PlaybackState.Buffering; progress.value = 0.4f }
                compose.mainClock.advanceTimeByFrame()
                timeline.performTouchInput { moveTo(Offset(width * x, centerY)) }
                compose.mainClock.advanceTimeByFrame()
                val fraction = if (layout == LayoutDirection.Ltr) expected else 1f - expected
                assertEquals(fraction,
                    timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, 0.001f)
                compose.runOnIdle {
                    assertEquals(fraction, previews.last()!!, 0.001f)
                    assertTrue("Player must not seek during scrub", seeks.isEmpty())
                }
            }
            compose.runOnIdle { playback.value = PlaybackState.Paused }
            compose.mainClock.advanceTimeByFrame()
            timeline.performTouchInput { up() }
            compose.mainClock.advanceTimeByFrame()
            val target = if (layout == LayoutDirection.Ltr) 0.65f else 0.35f
            compose.runOnIdle {
                assertEquals(1, seeks.size)
                assertEquals(target, seeks.single(), 0.001f)
                assertEquals(null, previews.last())
                assertEquals(PlaybackState.Paused, playback.value)
            }
            assertEquals(target,
                timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, 0.001f)
            for (endpoint in listOf(0f, 1f)) {
                compose.runOnIdle { seeks.clear() }
                timeline.performTouchInput {
                    down(center)
                    val x = if (layout == LayoutDirection.Ltr) endpoint else 1f - endpoint
                    moveTo(Offset(width * x, centerY))
                    up()
                }
                compose.mainClock.advanceTimeByFrame()
                compose.runOnIdle {
                    assertEquals(1, seeks.size)
                    assertEquals(endpoint, seeks.single(), 0.001f)
                    assertEquals(null, previews.last())
                }
            }
        }
    }

    @Test fun interruptedScrubDiscardsPreviewAndAllowsNextGesture() {
        val duration = mutableLongStateOf(100_000L)
        val trackId = mutableStateOf("first")
        val seeks = mutableListOf<Float>()
        val previews = mutableListOf<Float?>()
        compose.setContent {
            MusicTheme {
                Box(Modifier.width(320.dp)) {
                    key(trackId.value) {
                        PlaybackProgress(0.2f, duration.longValue, PlaybackState.Paused,
                            { seeks.add(it) }, onScrubPreview = { previews.add(it) })
                    }
                }
            }
        }
        val timeline = compose.onNodeWithContentDescription("Позиция воспроизведения")
        for (interruption in listOf("duration", "track", "second finger")) {
            timeline.performTouchInput { down(center); moveTo(Offset(width * 0.8f, centerY)) }
            compose.runOnIdle { assertTrue(previews.last() != null) }
            when (interruption) {
                "duration" -> compose.runOnIdle { duration.longValue = 120_000L }
                "track" -> compose.runOnIdle { trackId.value = "second" }
                else -> timeline.performTouchInput { down(1, center) }
            }
            compose.runOnIdle {
                assertEquals(null, previews.last())
                assertTrue("Interrupted scrub must not seek", seeks.isEmpty())
            }
            timeline.performTouchInput {
                if (interruption == "second finger") up(1)
                up()
            }
            compose.runOnIdle { assertTrue("Old release must not seek", seeks.isEmpty()) }
            assertEquals(0.2f,
                timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, 0.001f)
            timeline.performTouchInput { click(center) }
            compose.runOnIdle {
                assertEquals("Next gesture must work", 1, seeks.size)
                seeks.clear()
            }
        }
    }

    @Test fun bufferingKeepsKnownDurationSeekable() {
        val seeks = mutableListOf<Float>()
        compose.setContent {
            MusicTheme {
                PlaybackProgress(0.2f, 100_000L, PlaybackState.Buffering, { seeks.add(it) })
            }
        }
        val timeline = compose.onNodeWithContentDescription("Позиция воспроизведения")
        timeline.performTouchInput { click(Offset(width * 0.75f, centerY)) }
        compose.runOnIdle {
            assertEquals(1, seeks.size)
            assertEquals(0.75f, seeks.single(), 0.06f)
        }
    }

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
                seeks.clear()
            }
            timeline.performTouchInput {
                down(Offset(width * 0.5f, centerY))
                moveTo(Offset(width * 0.9f, centerY))
            }
            val preview = timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
            assertEquals(if (layout == LayoutDirection.Ltr) 0.9f else 0.1f, preview, 0.06f)
            compose.runOnIdle { assertTrue("Drag must defer seek until release", seeks.isEmpty()) }
            compose.runOnIdle { progress.value = 0.4f }
            assertEquals(preview, timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, 0.001f)
            // Vertical drift after horizontal capture stays in the scrub gesture.
            timeline.performTouchInput {
                moveTo(Offset(width * 0.65f, centerY + height * 0.4f))
            }
            val continuedPreview = timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
            assertEquals(if (layout == LayoutDirection.Ltr) 0.65f else 0.35f, continuedPreview, 0.06f)
            compose.runOnIdle {
                assertTrue("Drag must not seek before release", seeks.isEmpty())
            }
            compose.runOnIdle {
                assertEquals(continuedPreview, previews.last()!!, 0.001f)
                assertEquals(0, parentDrags)
            }
            timeline.performTouchInput { up() }
            compose.runOnIdle {
                assertEquals(null, previews.last())
                assertEquals(1, seeks.size)
                assertEquals(continuedPreview, seeks.single(), 0.001f)
            }
            compose.runOnIdle { assertTrue(seeks.all { it.isFinite() && it in 0f..1f }) }
            val restored = timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
            assertEquals(0.4f, restored, 0.001f)
        }
        seeks.clear()
        timeline.performTouchInput {
            swipe(center, Offset(center.x, center.y + height * 0.6f))
        }
        compose.runOnIdle {
            assertTrue("Vertical movement must remain available to the parent", parentDrags > 0)
            assertTrue("Vertical movement must not seek", seeks.isEmpty())
        }
        for (layout in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            compose.runOnIdle { direction.value = layout; seeks.clear() }
            timeline.performTouchInput { down(center); cancel() }
            compose.runOnIdle {
                assertEquals(null, previews.last())
                assertTrue("Cancelled press must not seek", seeks.isEmpty())
            }
            timeline.performTouchInput {
                down(center)
                moveTo(Offset(width * 0.8f, centerY))
            }
            compose.runOnIdle {
                assertTrue("Drag must produce a preview", previews.last() != null)
                assertTrue("Drag must defer seek", seeks.isEmpty())
            }
            timeline.performTouchInput { cancel() }
            compose.runOnIdle {
                assertEquals(null, previews.last())
                assertTrue("Cancelled drag must not seek", seeks.isEmpty())
            }
            assertEquals(0.4f,
                timeline.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current,
                0.001f)
        }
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
