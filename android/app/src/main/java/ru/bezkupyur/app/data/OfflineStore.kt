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
                val id = obj.optNonBlankString("id") ?: return@mapNotNull null
                if (!isDownloaded(id)) return@mapNotNull null
                Track(
                    id = id,
                    title = obj.optNonBlankString("title") ?: "Без названия",
                    artists = obj.optNonBlankString("artists").orEmpty(),
                    durationMs = obj.optLong("durationMs", 0L),
                    coverUrl = obj.optNonBlankString("coverUrl"),
                    isUncensored = obj.optBoolean("isUncensored", false),
                    isDownloaded = true,
                    sourceTag = obj.optNonBlankString("sourceTag") ?: "Офлайн",
                    catalogAddedAtMs = obj.optLong("catalogAddedAtMs", 0L),
                    originalYandexTrackId = obj.optNonBlankString("originalYandexTrackId")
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
                    if (known.none { it.id == track.id }) {
                        writeIndex(listOf(track.copy(isDownloaded = true)) + known)
                    } else {
                        val updated = known.map { it.withReferencesFrom(track) }
                        if (updated != known) writeIndex(updated)
                    }
                }
                return@withLock target
            }
            val tmp = File.createTempFile("audio-", ".part", dir)
            try {
                val req = Request.Builder().url(requireNotNull(audioUrl) { "Нет доступного источника аудио" }).get().build()
                val coroutineContext = currentCoroutineContext()
                var downloadedContentType: String? = null
                tmp.outputStream().use { out ->
                    client.newCall(req).readResponse { resp ->
                        check(resp.isSuccessful) { "Ошибка загрузки: ${resp.code}" }
                        downloadedContentType = resp.header("Content-Type")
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
                val contentType = tmp.inputStream().use { input ->
                    ByteArray(16).let { buf ->
                        val n = input.read(buf)
                        if (n > 0) buf.copyOf(n) else ByteArray(0)
                    }
                }
                val validAudio = tmp.length() > 1024 && isSupportedAudioHeader(contentType, downloadedContentType)
                check(validAudio) { "Источник вернул некорректный аудиофайл" }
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

    private fun isSupportedAudioHeader(bytes: ByteArray, contentType: String?): Boolean {
        if (bytes.isEmpty()) return false
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase(java.util.Locale.ROOT)
        if (ct != null && (ct.startsWith("text/") || ct == "application/json" || ct == "application/xml")) {
            return false
        }
        val prefix = bytes.copyOfRange(0, minOf(bytes.size, 16)).toString(Charsets.ISO_8859_1).trimStart()
        if (prefix.startsWith("<") || prefix.startsWith("{")) return false
        val hasMagic = (bytes.size >= 3 && bytes[0] == 0x49.toByte() && bytes[1] == 0x44.toByte() && bytes[2] == 0x33.toByte()) ||
            (bytes.size >= 2 && (bytes[0].toInt() and 0xff) == 0xff && (bytes[1].toInt() and 0xe0) == 0xe0) ||
            (bytes.size >= 4 && bytes[0] == 0x4f.toByte() && bytes[1] == 0x67.toByte() && bytes[2] == 0x67.toByte() && bytes[3] == 0x53.toByte()) ||
            (bytes.size >= 4 && bytes[0] == 0x66.toByte() && bytes[1] == 0x4c.toByte() && bytes[2] == 0x61.toByte() && bytes[3] == 0x43.toByte()) ||
            (bytes.size >= 4 && bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte()) ||
            (bytes.size >= 8 && bytes[4] == 0x66.toByte() && bytes[5] == 0x74.toByte() && bytes[6] == 0x79.toByte() && bytes[7] == 0x70.toByte())
        return hasMagic || ct?.startsWith("audio/") == true
    }

    companion object {
        private const val MAX_AUDIO_BYTES = 200L * 1024 * 1024
    }
}
