package ru.bezkupyur.app

/** Acceleration in Earth gravities; monotonic sensor timestamps in milliseconds. */
internal class ShakeDetector {
    private var lastShakeMs: Long? = null

    fun onAcceleration(x: Float, y: Float, z: Float, timestampMs: Long): Boolean {
        val forceSquared = x * x + y * y + z * z
        if (!forceSquared.isFinite() || forceSquared < 2.7f * 2.7f) return false
        val last = lastShakeMs
        if (last != null && timestampMs - last < 1_200L) return false
        lastShakeMs = timestampMs
        return true
    }
}
