package ru.bezkupyur.app.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File

/** Persistent local cache of fetched track lyrics (LRC/TEXT) keyed by numeric Yandex track ID. */
class LyricsCache(context: Context) {
    private val dir = File(context.filesDir, "lyrics_cache").apply { mkdirs() }
    private val lock = Any()

    private fun validTrackId(trackId: String): Boolean =
        trackId.isNotBlank() && trackId.all(Char::isDigit) && trackId.length <= 32

    private fun fileFor(trackId: String): File = File(dir, "$trackId.json")

    fun get(trackId: String): TrackLyrics? = synchronized(lock) {
        if (!validTrackId(trackId)) return null
        val target = fileFor(trackId)
        if (!target.isFile) return null
        runCatching {
            val raw = AtomicFile(target).openRead().bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            val text = json.optString("text").takeIf(String::isNotBlank) ?: return null
            val format = json.optString("format").takeIf(String::isNotBlank)
            TrackLyrics(trackId = trackId, text = text, format = format)
        }.getOrNull()
    }

    fun put(lyrics: TrackLyrics) = synchronized(lock) {
        if (!validTrackId(lyrics.trackId) || lyrics.text.isBlank()) return
        dir.mkdirs()
        val target = AtomicFile(fileFor(lyrics.trackId))
        val payload = JSONObject().apply {
            put("trackId", lyrics.trackId)
            put("text", lyrics.text)
            lyrics.format?.takeIf(String::isNotBlank)?.let { put("format", it) }
        }.toString().toByteArray(Charsets.UTF_8)
        val stream = target.startWrite()
        try {
            stream.write(payload)
            target.finishWrite(stream)
        } catch (e: Exception) {
            target.failWrite(stream)
            throw e
        }
    }

    fun clear() = synchronized(lock) {
        dir.listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
        }
    }
}
