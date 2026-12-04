package ru.bezkupyur.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShakeDetectorTest {
    @Test fun restAndOrdinaryMovementDoNotTrigger() {
        val detector = ShakeDetector()
        assertFalse(detector.onAcceleration(0f, 0f, 1f, 0))
        assertFalse(detector.onAcceleration(0f, 2.6f, 0f, 100))
        assertTrue(detector.onAcceleration(2.7f, 0f, 0f, 200))
    }

    @Test fun debounceUsesSensorTimeAndIncludesBoundary() {
        val detector = ShakeDetector()
        assertTrue(detector.onAcceleration(3f, 0f, 0f, 0))
        assertFalse(detector.onAcceleration(0f, -3f, 0f, 1199))
        assertTrue(detector.onAcceleration(0f, 0f, 3f, 1200))
        assertFalse(detector.onAcceleration(3f, 0f, 0f, 1201))
    }

    @Test fun magnitudeIsIndependentOfOrientation() {
        assertTrue(ShakeDetector().onAcceleration(-2f, -2f, 0f, 0))
        assertTrue(ShakeDetector().onAcceleration(0f, 2f, 2f, 0))
        assertFalse(ShakeDetector().onAcceleration(Float.NaN, 0f, 0f, 0))
        assertFalse(ShakeDetector().onAcceleration(Float.POSITIVE_INFINITY, 0f, 0f, 0))
    }
}
