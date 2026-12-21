package ru.bezkupyur.app.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class LastPlayback(
    val queue: List<Track>,
    val currentIndex: Int,
    val positionMs: Long,
    val source: String,
    val isWaveQueue: Boolean,
    val savedAtMs: Long
) {
    val currentTrack: Track? get() = queue.getOrNull(currentIndex)
}

/** Persists the last played track, queue window, and position across service restarts and BT reconnects. */
internal class LastPlaybackStore(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.filesDir, "last_playback.json"))

    fun save(
        queue: List<Track>,
        currentIndex: Int,
        positionMs: Long,
        source: String = "Без купюр",
        isWaveQueue: Boolean = false
    ) {
        if (queue.isEmpty() || currentIndex !in queue.indices) return
        val windowStart = (currentIndex - MAX_WINDOW / 2).coerceAtLeast(0)
        val windowEnd = (windowStart + MAX_WINDOW).coerceAtMost(queue.size)
        val adjustedStart = (windowEnd - MAX_WINDOW).coerceAtLeast(0)
        val slice = queue.subList(adjustedStart, windowEnd)
        val index = currentIndex - adjustedStart
        val json = JSONObject().apply {
            put("currentIndex", index)
            put("positionMs", positionMs.coerceAtLeast(0L))
            put("source", source.ifBlank { if (isWaveQueue) "Моя волна" else "Без купюр" })
            put("isWaveQueue", isWaveQueue)
            put("savedAtMs", System.currentTimeMillis())
            put("queue", JSONArray().apply {
                slice.forEach { track ->
                    put(JSONObject().apply {
                        put("id", track.id)
                        put("title", track.title)
                        put("artists", track.artists)
                        put("durationMs", track.durationMs)
                        if (track.coverUrl != null) put("coverUrl", track.coverUrl)
                        put("isUncensored", track.isUncensored)
                        put("uncensoredUrls", JSONArray(track.uncensoredUrls))
                        put("isLiked", track.isLiked)
                        put("sourceTag", track.sourceTag)
                        if (track.originalYandexTrackId != null) put("originalYandexTrackId", track.originalYandexTrackId)
                        if (track.rotorBatchId != null) put("rotorBatchId", track.rotorBatchId)
                        put("catalogAddedAtMs", track.catalogAddedAtMs)
                        val refs = track.referencesJson()
                        put("artistRefs", refs.getJSONArray("artistRefs"))
                        put("albumRefs", refs.getJSONArray("albumRefs"))
                    })
                }
            })
        }
        synchronized(lock) {
            val stream = file.startWrite()
            try {
                stream.write(json.toString().toByteArray(Charsets.UTF_8))
                file.finishWrite(stream)
            } catch (_: Exception) {
                file.failWrite(stream)
            }
        }
    }

    fun load(): LastPlayback? = synchronized(lock) {
        runCatching {
            val raw = file.openRead().bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            val arr = json.optJSONArray("queue") ?: return@runCatching null
            val queue = (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optNonBlankString("id") ?: return@mapNotNull null
                val urlsArr = obj.optJSONArray("uncensoredUrls")
                val urls = if (urlsArr == null) emptyList() else
                    (0 until urlsArr.length()).mapNotNull { j ->
                        urlsArr.opt(j)?.takeIf { it is String }?.toString()?.takeIf(String::isNotBlank)
                    }
                Track(
                    id = id,
                    title = obj.optNonBlankString("title") ?: "Без названия",
                    artists = obj.optNonBlankString("artists").orEmpty(),
                    durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                    coverUrl = obj.optNonBlankString("coverUrl"),
                    isUncensored = obj.optBoolean("isUncensored", false),
                    uncensoredUrls = urls,
                    isLiked = obj.optBoolean("isLiked", false),
                    sourceTag = obj.optNonBlankString("sourceTag").orEmpty(),
                    originalYandexTrackId = obj.optNonBlankString("originalYandexTrackId"),
                    rotorBatchId = obj.optNonBlankString("rotorBatchId"),
                    catalogAddedAtMs = obj.optLong("catalogAddedAtMs", 0L).coerceAtLeast(0L)
                ).withReferencesJson(obj)
            }
            val index = json.optInt("currentIndex", -1)
            if (queue.isEmpty() || index !in queue.indices) return@runCatching null
            val isWave = json.optBoolean("isWaveQueue", false)
            LastPlayback(
                queue = queue,
                currentIndex = index,
                positionMs = json.optLong("positionMs", 0L).coerceAtLeast(0L),
                source = json.optNonBlankString("source") ?: if (isWave) "Моя волна" else "Без купюр",
                isWaveQueue = isWave,
                savedAtMs = json.optLong("savedAtMs", 0L).coerceAtLeast(0L)
            )
        }.getOrNull()
    }

    fun clear() = synchronized(lock) {
        file.delete()
    }

    companion object {
        private const val MAX_WINDOW = 100
        private val lock = Any()
    }
}

internal fun JSONObject.optNonBlankString(key: String): String? =
    opt(key)?.takeIf { it is String }?.toString()?.takeIf(String::isNotBlank)
