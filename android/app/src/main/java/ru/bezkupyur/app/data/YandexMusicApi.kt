package ru.bezkupyur.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class YandexMusicApi(
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build(),
    private val baseUrl: String = "https://api.music.yandex.net"
) {
    @Volatile
    var offlineMode: Boolean = false

    companion object {
        private const val SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA"
        const val OAUTH_URL =
            "https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d"
    }

    private fun requestBuilder(url: String, token: String?): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "Yandex-Music-API")
            .header("X-Yandex-Music-Client", "YandexMusicAndroid/24023621")
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "OAuth $token")
        }
        return builder
    }

    private fun checkNetworkAllowed() {
        check(!offlineMode) { "Офлайн-режим включён: сетевой запрос заблокирован" }
    }

    private suspend fun getJson(url: String, token: String?): JSONObject = withContext(Dispatchers.IO) {
        checkNetworkAllowed()
        val req = requestBuilder(url, token).get().build()
        client.newCall(req).readResponse { resp ->
            val body = resp.body?.string() ?: throw IllegalStateException("Пустой ответ API")
            if (resp.code == 401 || resp.code == 403) throw AuthenticationExpiredException()
            if (!resp.isSuccessful) {
                throw IllegalStateException("API ${resp.code}: Сервис временно недоступен")
            }
            JSONObject(body)
        }
    }

    private suspend fun postFormJson(url: String, token: String, params: Map<String, String>): JSONObject =
        withContext(Dispatchers.IO) {
            checkNetworkAllowed()
            val form = FormBody.Builder().apply {
                for ((k, v) in params) add(k, v)
            }.build()
            val req = requestBuilder(url, token).post(form).build()
            client.newCall(req).readResponse { resp ->
                val body = resp.body?.string() ?: throw IllegalStateException("Пустой ответ API")
                if (resp.code == 401 || resp.code == 403) throw AuthenticationExpiredException()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("API ${resp.code}: Сервис временно недоступен")
                }
                JSONObject(body)
            }
        }

    suspend fun getAccountStatus(token: String): AccountInfo {
        val json = getJson("$baseUrl/account/status", token).getJSONObject("result")
        val account = json.getJSONObject("account")
        val uid = account.optLong("uid").toString()
        val login = account.optString("login", "")
        val display = account.optString("displayName", "").ifBlank {
            account.optString("fullName", "").ifBlank { login.ifBlank { "Яндекс ID" } }
        }
        val plusObj = json.optJSONObject("plus")
        val hasPlus = plusObj?.optBoolean("hasPlus", false) ?: false
        return AccountInfo(uid = uid, login = login, displayName = display, hasPlus = hasPlus)
    }

    suspend fun getMyWave(token: String, queue: List<String> = emptyList()): List<Track> =
        getWave(token, "user:onyourwave", queue.lastOrNull()).tracks

    suspend fun getWave(token: String, station: String, queue: String? = null): WaveBatch {
        val result = getJson(WaveRotor.tracksUrl(baseUrl, station, queue), token).getJSONObject("result")
        val batchId = result.optString("batchId").takeIf { it.isNotBlank() }
        val seq = result.optJSONArray("sequence") ?: return WaveBatch(batchId, emptyList())
        val tracks = (0 until seq.length()).mapNotNull { i ->
            seq.optJSONObject(i)?.optJSONObject("track")?.let(::parseTrack)?.let {
                it.copy(originalYandexTrackId = it.id, rotorBatchId = batchId)
            }
        }
        return WaveBatch(batchId, tracks)
    }

    suspend fun sendWaveFeedback(token: String, station: String, batchId: String?, payload: String) {
        val url = "$baseUrl/rotor/station/$station/feedback".toHttpUrl()
            .newBuilder().apply { batchId?.let { addQueryParameter("batch-id", it) } }.build()
        withContext(Dispatchers.IO) {
            checkNetworkAllowed()
            val request = requestBuilder(url.toString(), token).post(payload.toRequestBody("application/json".toMediaType())).build()
            client.newCall(request).readResponse { response ->
                if (response.code == 401 || response.code == 403) throw AuthenticationExpiredException()
                check(response.isSuccessful) { "Rotor feedback: ${response.code}" }
            }
        }
    }

    suspend fun setWaveSettings(token: String, station: String, settings: WaveSettings) {
        val body = WaveRotor.settingsJson(settings).toRequestBody("application/json; charset=utf-8".toMediaType())
        withContext(Dispatchers.IO) {
            checkNetworkAllowed()
            val request = requestBuilder("$baseUrl/rotor/station/$station/settings2", token).post(body).build()
            client.newCall(request).readResponse { response ->
                val responseBody = response.body?.string() ?: throw IllegalStateException("Пустой ответ API")
                if (response.code == 401 || response.code == 403) throw AuthenticationExpiredException()
                if (!response.isSuccessful) throw IllegalStateException("API ${response.code}: Сервис временно недоступен")
                JSONObject(responseBody)
            }
        }
    }

    suspend fun getLikedTrackIds(token: String, uid: String): List<String> {
        val result = getJson("$baseUrl/users/$uid/likes/tracks", token).getJSONObject("result")
        val lib = result.optJSONObject("library") ?: return emptyList()
        val tracks = lib.optJSONArray("tracks") ?: return emptyList()
        val ids = ArrayList<String>(tracks.length())
        for (i in 0 until tracks.length()) {
            val id = tracks.optJSONObject(i)?.optString("id").orEmpty()
            if (id.isNotBlank()) ids.add(id)
        }
        return ids
    }

    suspend fun getTracksByIds(token: String, ids: List<String>, likedSet: Set<String> = emptySet()): List<Track> {
        if (ids.isEmpty()) return emptyList()
        val out = ArrayList<Track>(ids.size)
        for (chunk in ids.chunked(100)) {
            val res = postFormJson("$baseUrl/tracks", token, mapOf("track-ids" to chunk.joinToString(",")))
            val arr = res.optJSONArray("result") ?: continue
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseTrack(obj, likedSet)?.let { out.add(it) }
            }
        }
        return out
    }

    suspend fun getPlaylists(token: String, uid: String): List<PlaylistItem> {
        val arr = getJson("$baseUrl/users/$uid/playlists/list", token).optJSONArray("result") ?: return emptyList()
        val out = ArrayList<PlaylistItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val kind = obj.optInt("kind", -1)
            if (kind < 0) continue
            val title = obj.optString("title", "Плейлист")
            val count = obj.optInt("trackCount", 0)
            val coverUri = obj.optJSONObject("cover")?.optString("uri")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("ogImage").takeIf { it.isNotBlank() }
            out.add(
                PlaylistItem(
                    uid = obj.optLong("uid", uid.toLongOrNull() ?: 0L).toString(),
                    kind = kind.toString(),
                    title = title,
                    trackCount = count,
                    coverUrl = formatCover(coverUri)
                )
            )
        }
        return out
    }

    suspend fun getPlaylistTracks(
        token: String,
        uid: String,
        kind: String,
        likedSet: Set<String> = emptySet()
    ): List<Track> {
        val result = getJson("$baseUrl/users/$uid/playlists/$kind", token).getJSONObject("result")
        val tracks = result.optJSONArray("tracks") ?: return emptyList()
        val out = ArrayList<Track>(tracks.length())
        for (i in 0 until tracks.length()) {
            val item = tracks.optJSONObject(i) ?: continue
            val trackObj = item.optJSONObject("track") ?: item
            parseTrack(trackObj, likedSet)?.let { out.add(it) }
        }
        return out
    }

    suspend fun searchTracks(token: String, query: String, likedSet: Set<String> = emptySet()): List<Track> {
        val encoded = withContext(Dispatchers.IO) { URLEncoder.encode(query, "UTF-8") }
        val result = getJson("$baseUrl/search?text=$encoded&type=track&page=0", token).getJSONObject("result")
        val results = result.optJSONObject("tracks")?.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<Track>(results.length())
        for (i in 0 until results.length()) {
            val obj = results.optJSONObject(i) ?: continue
            parseTrack(obj, likedSet)?.let { out.add(it) }
        }
        return out
    }

    suspend fun setLike(token: String, uid: String, trackId: String, like: Boolean): Boolean {
        val action = if (like) "add-multiple" else "remove"
        postFormJson("$baseUrl/users/$uid/likes/tracks/$action", token, mapOf("track-ids" to trackId))
        return true
    }

    suspend fun resolveYandexAudioUrl(
        token: String,
        trackId: String,
        quality: AudioQuality = AudioQuality.AUTO
    ): String {
        val infoArr = getJson("$baseUrl/tracks/$trackId/download-info", token).optJSONArray("result")
            ?: throw IllegalStateException("Нет потоков для трека $trackId")
        val streams = (0 until infoArr.length()).mapNotNull { i ->
            val item = infoArr.optJSONObject(i) ?: return@mapNotNull null
            val url = item.optString("downloadInfoUrl")
            val bitrate = item.optInt("bitrateInKbps", 0)
            if (item.optString("codec") != "mp3" || !url.startsWith("https://") || bitrate <= 0) null
            else bitrate to url
        }
        val selectedBitrate = chooseBitrate(quality, streams.map { it.first })
        val downloadInfoUrl = streams.firstOrNull { it.first == selectedBitrate }?.second
            ?: throw IllegalStateException("Поток mp3 не найден")
        val sep = if ('?' in downloadInfoUrl) "&" else "?"
        val xmlJson = getJson("${downloadInfoUrl}${sep}format=json", token)
        val host = xmlJson.getString("host")
        val path = xmlJson.getString("path")
        val ts = xmlJson.getString("ts")
        val s = xmlJson.getString("s")
        val sign = md5(SIGN_SALT + path.removePrefix("/") + s)
        return "https://$host/get-mp3/$sign/$ts$path"
    }

    private fun md5(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun parseTrack(obj: JSONObject, likedSet: Set<String> = emptySet()): Track? {
        val id = obj.opt("id")?.toString()?.takeIf { it.isNotBlank() } ?: return null
        val title = obj.optString("title", "Без названия")
        val version = obj.optString("version", "").takeIf { it.isNotBlank() }
        val fullTitle = if (version != null) "$title ($version)" else title
        val artistsArr = obj.optJSONArray("artists") ?: JSONArray()
        val artists = (0 until artistsArr.length())
            .mapNotNull { artistsArr.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
            .joinToString(", ")
            .ifBlank { "Неизвестный исполнитель" }
        val durationMs = obj.optLong("durationMs", 0L)
        val coverUri = obj.optString("coverUri").takeIf { it.isNotBlank() }
            ?: obj.optJSONArray("albums")?.optJSONObject(0)?.optString("coverUri")?.takeIf { it.isNotBlank() }
        return Track(
            id = id,
            title = fullTitle,
            artists = artists,
            durationMs = durationMs,
            coverUrl = formatCover(coverUri),
            isLiked = id in likedSet
        )
    }

    private fun formatCover(coverUri: String?): String? {
        if (coverUri.isNullOrBlank()) return null
        val clean = coverUri.replace("%%", "1000x1000")
        return if (clean.startsWith("http")) clean else "https://$clean"
    }
}
