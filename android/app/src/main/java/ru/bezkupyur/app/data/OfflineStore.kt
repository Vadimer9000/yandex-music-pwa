package ru.bezkupyur.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class OfflineStore(private val context: Context, private val client: OkHttpClient) {
    private val dir = File(context.filesDir, "offline_tracks").apply { mkdirs() }
    private val indexFile = File(context.filesDir, "offline_index.json")

    fun trackFile(trackId: String): File = File(dir, "$trackId.mp3")

    fun isDownloaded(trackId: String): Boolean {
        val f = trackFile(trackId)
        return f.exists() && f.length() > 1024
    }

    fun getDownloadedTracks(): List<Track> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText())
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optString("id")
                if (!isDownloaded(id)) return@mapNotNull null
                Track(
                    id = id,
                    title = obj.optString("title", "Без названия"),
                    artists = obj.optString("artists", ""),
                    durationMs = obj.optLong("durationMs", 0L),
                    coverUrl = obj.optString("coverUrl").takeIf { it.isNotBlank() },
                    isUncensored = obj.optBoolean("isUncensored", false),
                    isDownloaded = true,
                    sourceTag = obj.optString("sourceTag", "Офлайн")
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun downloadTrack(track: Track, audioUrl: String): File = withContext(Dispatchers.IO) {
        val target = trackFile(track.id)
        val tmp = File(dir, "${track.id}.part")
        val req = Request.Builder().url(audioUrl).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Ошибка загрузки: ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("Пустой ответ")
            tmp.outputStream().use { out ->
                body.byteStream().copyTo(out)
            }
        }
        if (tmp.length() < 1024) {
            tmp.delete()
            throw IllegalStateException("Файл повреждён или слишком мал")
        }
        if (target.exists()) target.delete()
        tmp.renameTo(target)
        saveToIndex(track)
        target
    }

    fun deleteTrack(trackId: String) {
        trackFile(trackId).delete()
        val list = getDownloadedTracks().filter { it.id != trackId }
        writeIndex(list)
    }

    private fun saveToIndex(track: Track) {
        val existing = getDownloadedTracks().filter { it.id != track.id }
        writeIndex(listOf(track.copy(isDownloaded = true)) + existing)
    }

    private fun writeIndex(tracks: List<Track>) {
        val arr = JSONArray()
        for (t in tracks) {
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artists", t.artists)
                    put("durationMs", t.durationMs)
                    put("coverUrl", t.coverUrl ?: "")
                    put("isUncensored", t.isUncensored)
                    put("sourceTag", t.sourceTag)
                }
            )
        }
        indexFile.writeText(arr.toString())
    }
}
