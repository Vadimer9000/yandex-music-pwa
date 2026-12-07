package ru.bezkupyur.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShakeDetectorTest {
    @Test fun restAndOrdinaryMovementDoNotTrigger() {
        val detector = ShakeDetector()
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 0))
        assertFalse(detector.onAcceleration(0f, 2.6f, 0f, 100))
        assertFalse(detector.onAcceleration(2.7f, 0f, 0f, 200))
        assertFalse(detector.onAcceleration(2.99f, 0f, 0f, 300))
        assertTrue(detector.onAcceleration(3f, 0f, 0f, 400))
    }

    @Test fun debounceUsesSensorTimeAndIncludesBoundary() {
        val detector = ShakeDetector()
        assertTrue(detector.onAcceleration(3f, 0f, 0f, 0))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 100))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 350))
        assertFalse(detector.onAcceleration(0f, -3f, 0f, 1999))
        assertFalse(detector.onAcceleration(0f, 0f, 3f, 2000))

        val boundary = ShakeDetector()
        assertTrue(boundary.onAcceleration(3f, 0f, 0f, 0))
        assertFalse(boundary.onAcceleration(0f, 0f, 1f, 100))
        assertFalse(boundary.onAcceleration(0f, 0f, 1f, 350))
        assertTrue(boundary.onAcceleration(0f, 0f, 3f, 2000))
        assertFalse(boundary.onAcceleration(3f, 0f, 0f, 2001))
    }

    @Test fun continuousShakingDoesNotRetriggerAfterCooldown() {
        val detector = ShakeDetector()
        assertTrue(detector.onAcceleration(3f, 0f, 0f, 0))
        for (time in 100L..6000L step 100L) {
            assertFalse(detector.onAcceleration(0f, -3f, 0f, time))
        }
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 6100))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 6350))
        assertTrue(detector.onAcceleration(-3f, 0f, 0f, 6400))
    }

    @Test fun briefLullsDoNotRearmDetector() {
        val detector = ShakeDetector()
        assertTrue(detector.onAcceleration(3f, 0f, 0f, 0))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 2000))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 2249))
        assertFalse(detector.onAcceleration(0f, 2f, 0f, 2250))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 2300))
        assertFalse(detector.onAcceleration(3f, 0f, 0f, 2400))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 2500))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 2750))
        assertTrue(detector.onAcceleration(3f, 0f, 0f, 2800))
    }

    @Test fun magnitudeIsIndependentOfOrientation() {
        assertTrue(ShakeDetector().onAcceleration(-2.2f, -2.2f, 0f, 0))
        assertTrue(ShakeDetector().onAcceleration(0f, 2.2f, 2.2f, 0))
    }

    @Test fun invalidSamplesDoNotTriggerOrCountAsCalm() {
        assertFalse(ShakeDetector().onAcceleration(Float.NaN, 0f, 0f, 0))
        assertFalse(ShakeDetector().onAcceleration(Float.POSITIVE_INFINITY, 0f, 0f, 0))
        val detector = ShakeDetector()
        assertTrue(detector.onAcceleration(3f, 0f, 0f, 0))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 2000))
        assertFalse(detector.onAcceleration(Float.NaN, 0f, 0f, 2100))
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 2250))
        assertFalse(detector.onAcceleration(3f, 0f, 0f, 2300))
    }
}
