package ru.bezkupyur.app.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class OfflineStore(context: Context, private val client: OkHttpClient) {
    private val dir = File(context.filesDir, "offline_tracks").apply { mkdirs() }
    private val indexFile = AtomicFile(File(context.filesDir, "offline_index.json"))
    private val lock = Any()
    private val downloadMutex = Mutex()
    private val durations = DurationCache(context)

    private fun validId(id: String) = id.matches(Regex("[A-Za-z0-9:_-]{1,160}"))

    fun trackFile(trackId: String): File {
        require(validId(trackId)) { "Некорректный идентификатор трека" }
        return File(dir, "$trackId.mp3")
    }

    fun isDownloaded(trackId: String): Boolean = validId(trackId) &&
        trackFile(trackId).let { it.isFile && it.length() > 1024 }

    fun totalBytes(): Long = dir.listFiles()
        ?.asSequence()
        ?.filter { it.isFile && it.extension.equals("mp3", ignoreCase = true) && isDownloaded(it.nameWithoutExtension) }
        ?.sumOf { it.length() }
        ?: 0L

    fun getDownloadedTracks(): List<Track> = synchronized(lock) {
        runCatching {
            val arr = JSONArray(indexFile.openRead().bufferedReader().use { it.readText() })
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
                    sourceTag = obj.optString("sourceTag", "Офлайн"),
                    catalogAddedAtMs = obj.optLong("catalogAddedAtMs", 0L),
                    originalYandexTrackId = obj.optString("originalYandexTrackId").takeIf { it.isNotBlank() }
                ).withReferencesJson(obj)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun downloadTrack(track: Track, audioUrl: String? = null): File = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            val target = trackFile(track.id)
            if (isDownloaded(track.id)) {
                // Recover a crash between committing the audio file and committing its index.
                synchronized(lock) {
                    val known = getDownloadedTracks()
                    if (known.none { it.id == track.id }) writeIndex(listOf(track.copy(isDownloaded = true)) + known)
                    else writeIndex(known.map { it.withReferencesFrom(track) })
                }
                return@withLock target
            }
            val tmp = File.createTempFile("audio-", ".part", dir)
            try {
                val req = Request.Builder().url(requireNotNull(audioUrl) { "Нет доступного источника аудио" }).get().build()
                val coroutineContext = currentCoroutineContext()
                tmp.outputStream().use { out ->
                    client.newCall(req).readResponse { resp ->
                        check(resp.isSuccessful) { "Ошибка загрузки: ${resp.code}" }
                        val body = resp.body ?: error("Пустой ответ")
                        check(body.contentLength() <= MAX_AUDIO_BYTES) { "Файл слишком большой" }
                        body.byteStream().use { input ->
                            val buffer = ByteArray(32 * 1024)
                            var total = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val size = input.read(buffer)
                                if (size < 0) break
                                total += size
                                check(total <= MAX_AUDIO_BYTES) { "Файл слишком большой" }
                                out.write(buffer, 0, size)
                            }
                            check(body.contentLength() < 0 || total == body.contentLength()) { "Неполная загрузка" }
                        }
                    }
                }
                val header = tmp.inputStream().use { input -> ByteArray(3).also { input.read(it) } }
                val mp3 = header.contentEquals(byteArrayOf(73, 68, 51)) ||
                    (header[0].toInt() and 0xff == 0xff && header[1].toInt() and 0xe0 == 0xe0)
                check(tmp.length() > 1024 && mp3) { "Источник вернул некорректный аудиофайл" }
                val measured = runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(tmp.absolutePath)
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    } finally { retriever.release() }
                }.getOrNull()?.takeIf { it > 0 }
                currentCoroutineContext().ensureActive()
                val saved = track.copy(isDownloaded = true, durationMs = measured ?: track.durationMs)
                synchronized(lock) {
                    Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                    try {
                        writeIndex(listOf(saved) + getDownloadedTracks().filterNot { it.id == track.id })
                    } catch (e: Exception) {
                        target.delete()
                        throw e
                    }
                }
                measured?.let { durations.put(track.id, it) }
                target
            } finally {
                tmp.delete()
            }
        }
    }

    fun updateReferences(track: Track) = synchronized(lock) {
        val tracks = getDownloadedTracks()
        if (tracks.any { it.id == track.id }) writeIndex(tracks.map { it.withReferencesFrom(track) })
    }

    fun deleteTrack(trackId: String) = synchronized(lock) {
        val file = trackFile(trackId)
        check(!file.exists() || file.delete()) { "Не удалось удалить файл" }
        writeIndex(getDownloadedTracks().filterNot { it.id == trackId })
    }

    fun clearOfflineCache() = synchronized(lock) {
        val filesDeleted = dir.listFiles()?.all { !it.isFile || it.delete() } ?: true
        check(filesDeleted) { "Не удалось удалить все загрузки" }
        indexFile.delete()
    }

    private fun writeIndex(tracks: List<Track>) {
        val arr = JSONArray()
        for (t in tracks) {
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("artists", t.artists)
                put("durationMs", t.durationMs)
                put("coverUrl", t.coverUrl ?: "")
                put("isUncensored", t.isUncensored)
                put("sourceTag", t.sourceTag)
                put("catalogAddedAtMs", t.catalogAddedAtMs)
                put("originalYandexTrackId", t.originalYandexTrackId ?: "")
                put("artistRefs", t.referencesJson().getJSONArray("artistRefs"))
                put("albumRefs", t.referencesJson().getJSONArray("albumRefs"))
            })
        }
        val stream = indexFile.startWrite()
        try {
            stream.write(arr.toString().toByteArray(Charsets.UTF_8))
            indexFile.finishWrite(stream)
        } catch (e: Exception) {
            indexFile.failWrite(stream)
            throw e
        }
    }

    companion object {
        private const val MAX_AUDIO_BYTES = 200L * 1024 * 1024
    }
}
