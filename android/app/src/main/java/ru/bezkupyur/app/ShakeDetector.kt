package ru.bezkupyur.app

/** Acceleration in Earth gravities; monotonic sensor timestamps in milliseconds. */
internal class ShakeDetector {
    private var lastShakeMs: Long? = null
    private var quietSinceMs: Long? = null
    private var armed = true

    fun onAcceleration(x: Float, y: Float, z: Float, timestampMs: Long): Boolean {
        val forceSquared = x * x + y * y + z * z
        if (!forceSquared.isFinite()) {
            quietSinceMs = null
            return false
        }
        // A new gesture needs a brief calm period, even after the cooldown expires.
        if (forceSquared <= QUIET_GRAVITY * QUIET_GRAVITY) {
            val quietSince = quietSinceMs ?: timestampMs.also { quietSinceMs = it }
            if (timestampMs - quietSince >= QUIET_PERIOD_MS) armed = true
        } else {
            quietSinceMs = null
        }
        if (forceSquared < SHAKE_GRAVITY * SHAKE_GRAVITY || !armed) return false
        // Consume gestures during cooldown too, so their tail cannot trigger later.
        armed = false
        val last = lastShakeMs
        if (last != null && timestampMs - last < COOLDOWN_MS) return false
        lastShakeMs = timestampMs
        return true
    }

    private companion object {
        const val SHAKE_GRAVITY = 3.0f
        const val QUIET_GRAVITY = 1.5f
        const val QUIET_PERIOD_MS = 250L
        const val COOLDOWN_MS = 2_000L
    }
}
