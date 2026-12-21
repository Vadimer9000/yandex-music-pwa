package ru.bezkupyur.app.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.CancellationException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class UncensoredCatalog(
    private val context: Context,
    private val client: OkHttpClient
) {
    private val cacheFile = File(context.filesDir, "uncensored_catalog_v2.json")
    @Volatile private var loadedMtime: Long = 0L
    @Volatile private var records: Map<String, Track> = emptyMap()
    @Volatile private var sortedTracks: List<Track> = emptyList()
    @Volatile private var searchIndex: List<Pair<Track, String>> = emptyList()

    private fun publish(tracks: Map<String, Track>) {
        val sorted = tracks.values.sortedWith(compareByDescending<Track> {
            it.artists.isNotBlank() && !it.title.startsWith("Трек ")
        }.thenBy { it.artists }.thenBy { it.title }.thenBy { it.id })
        records = tracks.toMap()
        sortedTracks = sorted
        searchIndex = sorted.map { it to normalize("${it.id} ${it.title} ${it.artists}") }
    }

    private fun normalize(text: String) = text.lowercase(Locale.ROOT).replace('ё', 'е')

    val size: Int get() = records.size

    val activeSourceCount: Int get() = records.values.asSequence()
        .flatMap { it.uncensoredUrls.asSequence() }
        .mapNotNull(::sourceKey)
        .distinct()
        .count()

    private fun sourceKey(url: String): String? = runCatching {
        val uri = java.net.URI(url)
        val parts = uri.path.split('/').filter(String::isNotBlank)
        if (uri.host != "raw.githubusercontent.com" || parts.size < 2) null
        else "${parts[0]}/${parts[1]}"
    }.getOrNull()

    private data class SourceSpec(
        val name: String,
        val url: String,
        val kind: String, // "v1", "v2", "project"
        val audioBase: String?
    )

    private val sources = listOf(
        SourceSpec(
            name = "Hazzz895-v2",
            url = "https://raw.githubusercontent.com/Hazzz895/FckCensorData/refs/heads/main/list_v2.json",
            kind = "v2",
            audioBase = "https://raw.githubusercontent.com/Hazzz895/FckCensorData/refs/heads/main/tracks/"
        ),
        SourceSpec(
            name = "Hazzz895-v1",
            url = "https://raw.githubusercontent.com/Hazzz895/FckCensorData/refs/heads/main/list.json",
            kind = "v1",
            audioBase = "https://raw.githubusercontent.com/Hazzz895/FckCensorData/refs/heads/main/tracks/"
        ),
        SourceSpec(
            name = "fcensor-v2",
            url = "https://raw.githubusercontent.com/fcensor-data/FkCensorData/refs/heads/main/list_v2.json",
            kind = "v2",
            audioBase = null
        ),
        SourceSpec(
            name = "seuyh-v2",
            url = "https://raw.githubusercontent.com/seuyh/FckCensorDataAdditional/refs/heads/main/list_v2.json",
            kind = "v2",
            audioBase = "https://raw.githubusercontent.com/seuyh/FckCensorDataAdditional/refs/heads/main/tracks/"
        ),
        SourceSpec(
            name = "seuyh-v1",
            url = "https://raw.githubusercontent.com/seuyh/FckCensorDataAdditional/refs/heads/main/list.json",
            kind = "v1",
            audioBase = "https://raw.githubusercontent.com/seuyh/FckCensorDataAdditional/refs/heads/main/tracks/"
        ),
        SourceSpec(
            name = "kotzillac",
            url = "https://raw.githubusercontent.com/kotzillac/FckCensorData/refs/heads/main/list.json",
            kind = "v1",
            audioBase = "https://raw.githubusercontent.com/kotzillac/FckCensorData/refs/heads/main/tracks/"
        ),
        SourceSpec(
            name = "d134324",
            url = "https://raw.githubusercontent.com/d1343243423234/FckCensorData/refs/heads/main/list.json",
            kind = "v1",
            audioBase = "https://raw.githubusercontent.com/d1343243423234/FckCensorData/refs/heads/main/tracks/"
        ),
        SourceSpec(
            name = "S4YN3X",
            url = "https://raw.githubusercontent.com/S4YN3X/FkCensorData/refs/heads/main/list_v2.json",
            kind = "v2",
            audioBase = "https://raw.githubusercontent.com/S4YN3X/FkCensorData/refs/heads/main/tracks/"
        ),
        SourceSpec(
            name = "artikl95",
            url = "https://raw.githubusercontent.com/artikl95-source/FckCensorData/refs/heads/main/list_v2_combined.json",
            kind = "v2",
            audioBase = "https://raw.githubusercontent.com/artikl95-source/FckCensorData/refs/heads/main/tracks/"
        ),
        SourceSpec(
            name = "YandexUnCensored",
            url = "https://raw.githubusercontent.com/Iakovyt/Yandex-Music-UnCensored-Data/refs/heads/main/catalog.json",
            kind = "project",
            audioBase = "https://raw.githubusercontent.com/Iakovyt/Yandex-Music-UnCensored-Data/refs/heads/main/tracks/"
        )
    )

    fun loadFromDisk(): Int {
        return runCatching {
            val arr = JSONArray(AtomicFile(cacheFile).openRead().bufferedReader().use { it.readText() })
            val loaded = HashMap<String, Track>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val urlsArr = obj.optJSONArray("urls") ?: JSONArray()
                val urls = (0 until urlsArr.length()).mapNotNull { urlsArr.optString(it).takeIf { u -> u.isNotBlank() } }
                if (urls.isEmpty()) continue
                loaded[id] = Track(
                    id = id,
                    title = obj.optString("title", "Трек $id"),
                    artists = obj.optString("artists", ""),
                    durationMs = obj.optLong("durationMs", 0L),
                    coverUrl = obj.optString("coverUrl").takeIf { it.isNotBlank() },
                    isUncensored = true,
                    uncensoredUrls = urls,
                    sourceTag = "Без купюр",
                    catalogAddedAtMs = obj.optLong("catalogAddedAtMs", 0L)
                ).withReferencesJson(obj)
            }
            publish(loaded)
            loadedMtime = cacheFile.lastModified()
            records.size
        }.getOrDefault(0)
    }

    fun reloadIfChanged(): Boolean {
        val mtime = cacheFile.lastModified()
        if (mtime <= 0L || (records.isNotEmpty() && mtime == loadedMtime)) return false
        return loadFromDisk() > 0
    }

    suspend fun refreshFromGitHub(): Int = withContext(Dispatchers.IO) {
        val merged = HashMap<String, MutableTrackEntry>()
        val results = coroutineScope {
            sources.map { src ->
                async {
                    runCatching {
                        val req = Request.Builder().url(src.url).get().build()
                        val body = client.newCall(req).readResponse { resp ->
                            if (!resp.isSuccessful) null else resp.body?.string()
                        } ?: return@runCatching null
                        src to JSONObject(body)
                    }.getOrElse { if (it is CancellationException) throw it else null }
                }
            }.awaitAll().filterNotNull()
        }
        results.forEach { (src, json) ->
                when (src.kind) {
                    "v1" -> parseV1(json, src, merged)
                    "v2" -> parseV2(json, merged)
                    "project" -> parseProject(json, merged)
                }
        }

        check(results.isNotEmpty()) { "Не удалось обновить каталог. Проверьте соединение" }
        if (merged.isNotEmpty()) synchronized(this@UncensoredCatalog) {
            // A failed source must not erase tracks already available offline.
            val updated = if (results.size == sources.size) HashMap<String, Track>() else HashMap(records)
            val importedAt = System.currentTimeMillis()
            for ((id, entry) in merged) {
                if (entry.urls.isEmpty()) continue
                updated[id] = Track(
                    id = id,
                    title = entry.title.ifBlank { records[id]?.title ?: "Трек $id" },
                    artists = entry.artists.ifBlank { records[id]?.artists.orEmpty() },
                    durationMs = entry.durationMs.takeIf { it > 0 } ?: records[id]?.durationMs ?: 0,
                    coverUrl = entry.coverUrl ?: records[id]?.coverUrl,
                    isUncensored = true,
                    uncensoredUrls = entry.urls.toList(),
                    sourceTag = "Без купюр",
                    artistRefs = records[id]?.artistRefs.orEmpty(),
                    albumRefs = records[id]?.albumRefs.orEmpty(),
                    catalogAddedAtMs = records[id]?.catalogAddedAtMs?.takeIf { it > 0 } ?: importedAt
                )
            }
            publish(updated)
            saveToDisk()
        }
        records.size
    }

    suspend fun updateMetadata(metadata: List<Track>) = withContext(Dispatchers.IO) {
        mergeKnownMetadata(metadata)
    }

    fun mergeKnownMetadata(metadata: List<Track>): Boolean {
        return synchronized(this@UncensoredCatalog) {
            val updated = HashMap(records)
            var changed = false
            metadata.forEach { remote ->
                val local = updated[remote.id] ?: return@forEach
                val nextTitle = if (local.title.startsWith("Трек ") && remote.title.isNotBlank() && !remote.title.startsWith("Трек ")) remote.title else local.title
                val nextArtists = local.artists.ifBlank { remote.artists }
                val nextDuration = local.durationMs.takeIf { it > 0 } ?: remote.durationMs
                val nextCover = local.coverUrl ?: remote.coverUrl
                val merged = local.copy(
                    title = nextTitle,
                    artists = nextArtists,
                    durationMs = nextDuration,
                    coverUrl = nextCover
                ).withReferencesFrom(remote)
                if (merged != local) {
                    updated[remote.id] = merged
                    changed = true
                }
            }
            if (changed) {
                publish(updated)
                saveToDisk()
            }
            changed
        }
    }

    fun get(trackId: String): Track? = records[trackId]

    fun enrich(track: Track): Track {
        val unc = records[track.id] ?: return track
        return track.copy(
            isUncensored = true,
            durationMs = track.durationMs.takeIf { it > 0 } ?: unc.durationMs,
            uncensoredUrls = unc.uncensoredUrls,
            coverUrl = track.coverUrl ?: unc.coverUrl,
            catalogAddedAtMs = track.catalogAddedAtMs.takeIf { it > 0 } ?: unc.catalogAddedAtMs,
            sourceTag = "Без купюр"
        ).withReferencesFrom(unc)
    }

    fun allTracks(): List<Track> = sortedTracks

    fun searchLocal(query: String): List<Track> {
        val words = normalize(query.trim()).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return allTracks()
        return searchIndex.filter { (_, text) -> words.all(text::contains) }.map { it.first }
    }

    suspend fun findWorkingAudioUrl(urls: List<String>): String? = withContext(Dispatchers.IO) {
        for (url in urls) {
            val ok = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Range", "bytes=0-1023")
                    .get()
                    .build()
                withTimeoutOrNull(8000) {
                    client.newCall(req).readResponse { resp ->
                        if (!resp.isSuccessful) false else {
                            val header = resp.peekBody(64).bytes()
                            isLikelyAudioHeader(header, resp.header("Content-Type"))
                        }
                    }
                } ?: false
            }.getOrElse { if (it is CancellationException) throw it else false }
            if (ok) return@withContext url
        }
        null
    }

    internal fun isLikelyAudioHeader(bytes: ByteArray, contentType: String?): Boolean {
        if (bytes.isEmpty()) return false
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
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

    private fun saveToDisk() {
        val arr = JSONArray()
        for (t in records.values) {
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artists", t.artists)
                    put("durationMs", t.durationMs)
                    put("coverUrl", t.coverUrl ?: "")
                    put("urls", JSONArray(t.uncensoredUrls))
                    put("catalogAddedAtMs", t.catalogAddedAtMs)
                    put("artistRefs", t.referencesJson().getJSONArray("artistRefs"))
                    put("albumRefs", t.referencesJson().getJSONArray("albumRefs"))
                }
            )
        }
        val file = AtomicFile(cacheFile)
        val stream = file.startWrite()
        try {
            stream.write(arr.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
            loadedMtime = cacheFile.lastModified()
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    internal class MutableTrackEntry {
        var title: String = ""
        var artists: String = ""
        var durationMs: Long = 0L
        var coverUrl: String? = null
        val urls = LinkedHashSet<String>()
    }

    private fun parseV1(json: JSONObject, src: SourceSpec, out: MutableMap<String, MutableTrackEntry>) {
        val tracks = json.optJSONObject("tracks") ?: return
        val keys = tracks.keys()
        while (keys.hasNext()) {
            val rawId = keys.next()
            val id = rawId.substringBefore(':').trim()
            if (!id.all { it.isDigit() } || id.isEmpty()) continue
            val url = tracks.optString(rawId).takeIf { it.startsWith("https://") }
                ?: src.audioBase?.let { "$it$id" }
                ?: continue
            val entry = out.getOrPut(id) { MutableTrackEntry() }
            entry.urls.add(url)
        }
    }

    internal fun parseV2(json: JSONObject, out: MutableMap<String, MutableTrackEntry>) {
        val sourcesArr = json.optJSONArray("sources") ?: return
        for (i in 0 until sourcesArr.length()) {
            val block = sourcesArr.optJSONObject(i) ?: continue
            val blockUrlPrefix = block.optString("url").takeIf { it.startsWith("https://") }
                ?.let { if (it.endsWith("/")) it else "$it/" }


            val storages = block.optJSONArray("tracksStorages") ?: JSONArray()
            for (storageIndex in 0 until storages.length()) {
                val storage = storages.optJSONObject(storageIndex) ?: continue
                val template = storage.optString("urlTemplate")
                if (template.split("%%").size != 2) continue
                fun addAudio(rawId: String, rawTarget: String, meta: JSONObject?) {
                    val id = rawId.substringBefore(':').trim()
                    val target = rawTarget.substringBefore(':').trim()
                    if (!id.matches(Regex("[0-9]{1,20}")) || !target.matches(Regex("[0-9]{1,20}"))) return
                    val rawUrl = template.replace("%%", target)
                    val url = if (rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
                    val parsed = runCatching { java.net.URI(url) }.getOrNull() ?: return
                    if (parsed.host.isNullOrBlank() || parsed.userInfo != null || rawUrl.contains("://") && !rawUrl.startsWith("https://")) return
                    val entry = out.getOrPut(id) { MutableTrackEntry() }
                    entry.urls.add(url)
                    meta?.let { applyMeta(entry, it) }
                }
                val ids = storage.optJSONArray("trackIds") ?: JSONArray()
                for (trackIndex in 0 until ids.length()) {
                    val meta = ids.optJSONObject(trackIndex)
                    val id = meta?.opt("id")?.toString() ?: ids.opt(trackIndex).toString()
                    addAudio(id, id, meta)
                }
                val aliases = storage.optJSONObject("tracks") ?: JSONObject()
                for (id in aliases.keys()) {
                    val meta = aliases.optJSONObject(id)
                    val target = meta?.opt("id")?.toString() ?: aliases.opt(id).toString()
                    addAudio(id, target, meta)
                }
            }

            val tracksObj = block.optJSONObject("tracks")
            if (tracksObj != null) {
                val keys = tracksObj.keys()
                while (keys.hasNext()) {
                    val rawId = keys.next()
                    val id = rawId.substringBefore(':').trim()
                    if (!id.all { it.isDigit() } || id.isEmpty()) continue
                    val meta = tracksObj.optJSONObject(rawId) ?: JSONObject()
                    val entry = out.getOrPut(id) { MutableTrackEntry() }
                    applyMeta(entry, meta)
                    val custom = meta.optString("customUrl").takeIf { it.startsWith("https://") }
                        ?: meta.optString("url").takeIf { it.startsWith("https://") }
                    if (custom != null) entry.urls.add(custom)
                    if (blockUrlPrefix != null) entry.urls.add("$blockUrlPrefix$id")
                }
            }

            val albumsObj = block.optJSONObject("albums")
            if (albumsObj != null) {
                val aKeys = albumsObj.keys()
                while (aKeys.hasNext()) {
                    val aKey = aKeys.next()
                    val album = albumsObj.optJSONObject(aKey) ?: continue
                    val volumes = album.optJSONArray("volumes") ?: continue
                    for (v in 0 until volumes.length()) {
                        val vol = volumes.optJSONArray(v) ?: continue
                        for (tIdx in 0 until vol.length()) {
                            val meta = vol.optJSONObject(tIdx) ?: continue
                            val id = meta.opt("id")?.toString()?.substringBefore(':')?.trim().orEmpty()
                            if (!id.all { it.isDigit() } || id.isEmpty()) continue
                            val entry = out.getOrPut(id) { MutableTrackEntry() }
                            applyMeta(entry, meta)
                            if (entry.coverUrl == null) {
                                album.optString("coverUri").takeIf { it.isNotBlank() }?.let { cover ->
                                    val clean = cover.replace("%%", "1000x1000")
                                    entry.coverUrl = if (clean.startsWith("http")) clean else "https://$clean"
                                }
                            }
                            if (blockUrlPrefix != null) entry.urls.add("$blockUrlPrefix$id")
                        }
                    }
                }
            }
        }
    }

    private fun parseProject(json: JSONObject, out: MutableMap<String, MutableTrackEntry>) {
        val arr = json.optJSONArray("tracks") ?: return
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (!id.all { it.isDigit() } || id.isEmpty()) continue
            val url = obj.optString("url").takeIf { it.startsWith("https://") } ?: continue
            val entry = out.getOrPut(id) { MutableTrackEntry() }
            if (entry.title.isBlank()) entry.title = obj.optString("title", "")
            if (entry.artists.isBlank()) entry.artists = obj.optString("artists", "")
            if (entry.durationMs <= 0L) entry.durationMs = obj.optLong("durationMs", 0L)
            entry.urls.add(url)
        }
    }

    private fun applyMeta(entry: MutableTrackEntry, meta: JSONObject) {
        if (entry.durationMs <= 0) entry.durationMs = meta.optLong("durationMs", 0).coerceAtLeast(0)
        if (entry.title.isBlank()) {
            val t = meta.optString("title", "")
            if (t.isNotBlank()) entry.title = t
        }
        if (entry.artists.isBlank()) {
            val artistsArr = meta.optJSONArray("artists")
            if (artistsArr != null) {
                val names = (0 until artistsArr.length())
                    .mapNotNull { artistsArr.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
                    .joinToString(", ")
                if (names.isNotBlank()) entry.artists = names
            }
        }
        if (entry.coverUrl == null) {
            val cover = meta.optString("coverUri").takeIf { it.isNotBlank() }
            if (cover != null) {
                val clean = cover.replace("%%", "1000x1000")
                entry.coverUrl = if (clean.startsWith("http")) clean else "https://$clean"
            }
        }
    }
}
