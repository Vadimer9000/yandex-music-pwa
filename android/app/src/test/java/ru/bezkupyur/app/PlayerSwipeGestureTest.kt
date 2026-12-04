package ru.bezkupyur.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.bezkupyur.app.ui.PlayerSwipeGesture
import ru.bezkupyur.app.ui.SwipeDirection

class PlayerSwipeGestureTest {
    @Test fun directionsMatchPlayerActions() {
        for ((delta, expected) in listOf(
            (-60f to 0f) to SwipeDirection.LEFT,
            (60f to 0f) to SwipeDirection.RIGHT,
            (0f to -60f) to SwipeDirection.UP,
            (0f to 60f) to SwipeDirection.DOWN
        )) {
            val gesture = PlayerSwipeGesture(56f)
            gesture.drag(delta.first, delta.second)
            assertEquals(expected, gesture.finish())
        }
    }

    @Test fun shortDragDoesNotCommit() {
        val gesture = PlayerSwipeGesture(56f)
        gesture.drag(-55f, 0f)
        assertNull(gesture.finish())
    }

    @Test fun diagonalStaysOnFirstAxis() {
        val gesture = PlayerSwipeGesture(56f)
        gesture.drag(-20f, 10f)
        gesture.drag(-40f, 200f)
        assertEquals(SwipeDirection.LEFT, gesture.finish())
        assertEquals(0f, gesture.y, 0f)
    }

    @Test fun returningToOriginDoesNotCommit() {
        val gesture = PlayerSwipeGesture(56f)
        gesture.drag(-90f, 0f)
        gesture.drag(90f, 0f)
        assertNull(gesture.finish())
    }
}
