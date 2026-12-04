package ru.bezkupyur.app.data

import android.content.Context

/** Count one listen after 30 seconds of actual playback, once per queue transition. */
class ListeningStore(context: Context) {
    private val prefs = context.getSharedPreferences("artist_listening", Context.MODE_PRIVATE)

    fun counts(): Map<String, Long> = prefs.all.mapNotNull { (id, value) ->
        (value as? Long)?.let { id to it }
    }.toMap()

    fun record(id: String) {
        prefs.edit().putLong(id, prefs.getLong(id, 0L) + 1L).apply()
    }
}
