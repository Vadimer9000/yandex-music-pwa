package ru.bezkupyur.app.player

import android.net.Uri
import android.os.SystemClock
import android.util.LruCache

/** Reopening a stream for a seek must not repeat the source probe and signing requests. */
internal class AudioUriCache(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private data class Entry(val uri: Uri, val uid: String?, val variant: String, val expiresAt: Long)
    private val entries = LruCache<String, Entry>(32)

    fun get(id: String, uid: String?, variant: String = ""): Uri? {
        val entry = entries.get(id) ?: return null
        return entry.uri.takeIf { entry.uid == uid && entry.variant == variant && entry.expiresAt > clock() }
    }

    fun put(id: String, uid: String?, uri: Uri, variant: String = "") {
        entries.put(id, Entry(uri, uid, variant, clock() + 5 * 60_000))
    }

    fun remove(id: String) { entries.remove(id) }
}
