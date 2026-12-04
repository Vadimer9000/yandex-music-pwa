package ru.bezkupyur.app.data

import android.content.Context

/** Only measured durations are persisted; an unknown duration is never displayed as zero. */
class DurationCache(context: Context) {
    private val prefs = context.getSharedPreferences("measured_durations", Context.MODE_PRIVATE)
    fun get(id: String): Long = prefs.getLong(id, 0L)
    fun put(id: String, durationMs: Long) {
        if (durationMs > 0 && get(id) != durationMs) prefs.edit().putLong(id, durationMs).apply()
    }
    fun enrich(track: Track): Track = track.copy(durationMs = get(track.id).takeIf { it > 0 } ?: track.durationMs)
}
