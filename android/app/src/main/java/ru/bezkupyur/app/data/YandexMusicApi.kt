package ru.bezkupyur.app.data

import android.util.Base64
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
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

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
        // Protocol signing key used by the lyrics endpoint (not an account credential).
        private const val LYRICS_SIGN_KEY = "p93jhgh689SBReK6ghtw62"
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

    private suspend fun getJson(url: String, token: String?, notFoundAsEmpty: Boolean = false): JSONObject = withContext(Dispatchers.IO) {
        checkNetworkAllowed()
        val req = requestBuilder(url, token).get().build()
        client.newCall(req).readResponse { resp ->
            if (notFoundAsEmpty && resp.code == 404) return@readResponse JSONObject().put("result", JSONObject.NULL)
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

    private suspend fun getText(url: String): String = withContext(Dispatchers.IO) {
        checkNetworkAllowed()
        // downloadUrl is already signed and may point to a separate CDN.
        val request = requestBuilder(url, null).get().build()
        client.newCall(request).readResponse { response ->
            val body = response.body?.string() ?: throw IllegalStateException("Пустой ответ API")
            if (!response.isSuccessful) throw IllegalStateException("API ${response.code}: Сервис временно недоступен")
            body
        }
    }

    suspend fun getAccountStatus(token: String): AccountInfo {
        val json = getJson("$baseUrl/account/status", token).getJSONObject("result")
        val account = json.getJSONObject("account")
        val rawUid = account.optLong("uid", -1L)
        check(rawUid > 0L) { "Некорректный ответ аккаунта: отсутствует uid" }
        val uid = rawUid.toString()
        val login = account.optNonBlankString("login").orEmpty()
        val display = account.optNonBlankString("displayName")
            ?: account.optNonBlankString("fullName")
            ?: login.ifBlank { "Яндекс ID" }
        val plusObj = json.optJSONObject("plus")
        val hasPlus = plusObj?.optBoolean("hasPlus", false) ?: false
        return AccountInfo(uid = uid, login = login, displayName = display, hasPlus = hasPlus)
    }

    suspend fun getMyWave(token: String, queue: List<String> = emptyList()): List<Track> =
        getWave(token, "user:onyourwave", queue.lastOrNull()).tracks

    suspend fun getWave(token: String, station: String, queue: String? = null): WaveBatch {
        val result = getJson(WaveRotor.tracksUrl(baseUrl, station, queue), token).getJSONObject("result")
        val batchId = result.optNonBlankString("batchId")
        val seq = result.optJSONArray("sequence") ?: return WaveBatch(batchId, emptyList())
        val tracks = (0 until seq.length()).mapNotNull { i ->
            seq.optJSONObject(i)?.optJSONObject("track")?.let(::parseTrack)?.let {
                it.copy(originalYandexTrackId = it.id, rotorBatchId = batchId)
            }
        }
        return WaveBatch(batchId, tracks)
    }

    suspend fun getTrackWave(token: String, trackId: String, queueTrackId: String? = null): WaveBatch {
        require(trackId.isNotBlank() && trackId.all(Char::isDigit))
        return getWave(token, WaveRotor.trackStation(trackId), queueTrackId)
    }

    suspend fun getArtistWave(token: String, artist: ArtistRef, queueTrackId: String? = null): WaveBatch {
        require(artist.source == "yandex" && artist.id.isNotBlank() && artist.id.all(Char::isDigit))
        return getWave(token, WaveRotor.artistStation(artist.id), queueTrackId)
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
        return getLikedIds(token, uid, "tracks", "tracks")
    }

    suspend fun getLikedArtistIds(token: String, uid: String): List<String> =
        getLikedIds(token, uid, "artists", "artists")

    suspend fun getLikedAlbumIds(token: String, uid: String): List<String> =
        getLikedIds(token, uid, "albums", "albums")

    private suspend fun getLikedIds(token: String, uid: String, entity: String, key: String): List<String> {
        val result = getJson("$baseUrl/users/$uid/likes/$entity", token).optJSONObject("result") ?: return emptyList()
        val library = result.optJSONObject("library") ?: return emptyList()
        val items = library.optJSONArray(key) ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            item.opt("id")?.toString()?.takeIf(String::isNotBlank)
        }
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
            val title = obj.optNonBlankString("title") ?: "Плейлист"
            val count = obj.optInt("trackCount", 0)
            val coverUri = obj.optJSONObject("cover")?.optNonBlankString("uri")
                ?: obj.optNonBlankString("ogImage")
            out.add(
                PlaylistItem(
                    uid = obj.optLong("uid", uid.toLongOrNull() ?: 0L).toString(),
                    kind = kind.toString(),
                    title = title,
                    trackCount = count,
                    coverUrl = formatCover(coverUri),
                    revision = obj.optLong("revision", 0L)
                )
            )
        }
        return out
    }

    suspend fun addTracksToPlaylist(token: String, playlist: PlaylistItem, tracks: List<Track>): Long {
        require(playlist.uid.isNotBlank() && playlist.kind.isNotBlank())
        require(tracks.isNotEmpty()) { "Нужно выбрать хотя бы один трек" }
        val playlistTracks = JSONArray()
        tracks.forEach { track ->
            val trackId = track.originalYandexTrackId ?: track.id
            require(trackId.isNotBlank() && trackId.all(Char::isDigit))
            val albumId = track.albumRefs.firstOrNull()?.id
                ?: throw IllegalArgumentException("У трека нет ссылки на альбом")
            playlistTracks.put(JSONObject().put("id", trackId).put("albumId", albumId))
        }
        val response = postFormJson(
            "$baseUrl/users/${playlist.uid}/playlists/${playlist.kind}/tracks/add",
            token,
            mapOf("revision" to playlist.revision.toString(), "tracks" to playlistTracks.toString())
        )
        return response.optJSONObject("result")?.optLong("revision", playlist.revision) ?: playlist.revision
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

    suspend fun searchCatalog(token: String, query: String, page: Int = 0, likedSet: Set<String> = emptySet()): CatalogSearchPage {
        val result = searchResult(token, query, "all", page)
        return CatalogSearchPage(
            tracks = parseSearchSection(result, "tracks", page) { parseTrack(it, likedSet) },
            artists = parseSearchSection(result, "artists", page) { parseSearchArtist(it) },
            albums = parseSearchSection(result, "albums", page) { parseSearchAlbum(it) }
        )
    }

    suspend fun searchTracks(token: String, query: String, likedSet: Set<String> = emptySet()): List<Track> =
        searchTracksPage(token, query, 0, likedSet).items

    suspend fun searchTracksPage(
        token: String,
        query: String,
        page: Int,
        likedSet: Set<String> = emptySet()
    ): SearchPage<Track> = searchSectionPage(token, query, "track", "tracks", page) { parseTrack(it, likedSet) }

    suspend fun searchArtistsPage(token: String, query: String, page: Int): SearchPage<SearchArtist> =
        searchSectionPage(token, query, "artist", "artists", page) { parseSearchArtist(it) }

    suspend fun searchAlbumsPage(token: String, query: String, page: Int): SearchPage<SearchAlbum> =
        searchSectionPage(token, query, "album", "albums", page) { parseSearchAlbum(it) }

    private suspend fun searchResult(token: String, query: String, type: String, page: Int): JSONObject {
        val encoded = withContext(Dispatchers.IO) { URLEncoder.encode(query, "UTF-8") }
        return getJson("$baseUrl/search?text=$encoded&type=$type&page=$page", token).optJSONObject("result")
            ?: JSONObject()
    }

    private suspend fun <T : Any> searchSectionPage(
        token: String,
        query: String,
        type: String,
        sectionName: String,
        page: Int,
        parse: (JSONObject) -> T?
    ): SearchPage<T> {
        val result = searchResult(token, query, type, page)
        return parseSearchSection(result, sectionName, page, parse)
            ?: SearchPage(emptyList(), page)
    }

    private fun <T : Any> parseSearchSection(
        result: JSONObject,
        sectionName: String,
        page: Int,
        parse: (JSONObject) -> T?
    ): SearchPage<T>? {
        val section = result.optJSONObject(sectionName) ?: return null
        val results = section.optJSONArray("results") ?: return null
        val items = (0 until results.length()).mapNotNull { results.optJSONObject(it)?.let(parse) }
        val pager = section.optJSONObject("pager")
        val total = section.optInt("total", -1).takeIf { it >= 0 }
            ?: pager?.optInt("total", -1)?.takeIf { it >= 0 }
        val perPage = section.optInt("perPage", -1).takeIf { it > 0 }
            ?: pager?.optInt("perPage", -1)?.takeIf { it > 0 }
        val hasNextPage = when {
            section.has("hasNextPage") -> section.optBoolean("hasNextPage")
            section.has("hasMore") -> section.optBoolean("hasMore")
            total != null -> (page + 1) * (perPage ?: 20) < total
            else -> results.length() >= (perPage ?: 20)
        }
        return SearchPage(items, page, total, hasNextPage)
    }

    private fun parseSearchArtist(obj: JSONObject, likedIds: Set<String> = emptySet()): SearchArtist? {
        val id = obj.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        val name = obj.optNonBlankString("name") ?: return null
        val cover = obj.optJSONObject("cover")?.optNonBlankString("uri")
            ?: obj.optNonBlankString("coverUri")
            ?: obj.optNonBlankString("ogImage")
        val description = obj.optJSONObject("description")?.optNonBlankString("text")
            ?: obj.optNonBlankString("description")
        val counts = obj.optJSONObject("counts")
        return SearchArtist(
            ref = ArtistRef(id = id, name = name),
            coverUrl = formatCover(cover),
            description = description,
            genres = obj.optJSONArray("genres").stringValues(),
            trackCount = counts?.optInt("tracks", -1)?.takeIf { it >= 0 },
            directAlbumCount = counts?.optInt("directAlbums", -1)?.takeIf { it >= 0 },
            compilationCount = counts?.optInt("compilations", -1)?.takeIf { it >= 0 },
            likesCount = counts?.optInt("likes", -1)?.takeIf { it >= 0 },
            various = obj.optBoolean("various", false),
            isLiked = id in likedIds,
            similarArtists = (obj.optJSONArray("similarArtists") ?: obj.optJSONArray("similarArtistsIds"))
                .let { array ->
                    if (array == null) emptyList() else (0 until array.length()).mapNotNull { index ->
                        val item = array.optJSONObject(index) ?: return@mapNotNull null
                        val similarId = item.opt("id")?.toString()?.takeIf(String::isNotBlank)
                            ?: return@mapNotNull null
                        val similarName = item.optString("name").takeIf(String::isNotBlank)
                            ?: return@mapNotNull null
                        ArtistRef(id = similarId, name = similarName)
                    }
                }
        )
    }

    suspend fun getSimilarArtists(token: String, ref: ArtistRef, likedArtistIds: Set<String> = emptySet()): List<SearchArtist> {
        require(ref.source == "yandex" && ref.id.isNotBlank() && ref.id.all(Char::isDigit))
        val result = getJson("$baseUrl/artists/${ref.id}/similar", token).opt("result")
        val array = when (result) {
            is JSONArray -> result
            is JSONObject -> result.optJSONArray("artists") ?: result.optJSONArray("similarArtists")
            else -> null
        } ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let { artist -> parseSearchArtist(artist, likedArtistIds) } }
    }

    private fun parseSearchAlbum(obj: JSONObject, likedIds: Set<String> = emptySet()): SearchAlbum? {
        val id = obj.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        val title = obj.optNonBlankString("title") ?: return null
        val artists = obj.optJSONArray("artists")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                val artist = array.optJSONObject(index) ?: return@mapNotNull null
                val artistId = artist.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
                val artistName = artist.optNonBlankString("name") ?: return@mapNotNull null
                ArtistRef(id = artistId, name = artistName)
            }
        }.orEmpty()
        val cover = obj.optNonBlankString("coverUri")
            ?: obj.optJSONObject("cover")?.optNonBlankString("uri")
            ?: obj.optNonBlankString("ogImage")
        val year = obj.optInt("year", 0).takeIf { it > 0 }
        val type = obj.optNonBlankString("type")
        return SearchAlbum(
            ref = AlbumRef(id = id, title = title),
            artists = artists,
            coverUrl = formatCover(cover),
            year = year,
            type = type,
            releaseDate = obj.optNonBlankString("releaseDate"),
            genre = obj.optNonBlankString("genre"),
            trackCount = obj.optInt("trackCount", -1).takeIf { it >= 0 }
                ?: obj.optInt("tracksCount", -1).takeIf { it >= 0 },
            isCompilation = obj.optBoolean("isCompilation", false),
            isLiked = id in likedIds
        )
    }

    suspend fun getAlbumOverview(token: String, ref: AlbumRef, likedAlbumIds: Set<String> = emptySet()): AlbumOverview {
        require(ref.source == "yandex" && ref.id.isNotEmpty() && ref.id.all(Char::isDigit))
        val result = getJson("$baseUrl/albums/${ref.id}/with-tracks", token).getJSONObject("result")
        val album = parseSearchAlbum(result, likedAlbumIds) ?: error("Некорректные данные альбома")
        val volumes = result.getJSONArray("volumes")
        // Flatten discs in source order, preserving repeated tracks and their positions.
        val parsedVolumes = buildList {
            for (disc in 0 until volumes.length()) {
                val volume = volumes.optJSONArray(disc) ?: JSONArray()
                val volumeTracks = (0 until volume.length()).mapNotNull { position ->
                    volume.optJSONObject(position)?.let { parseTrack(it) }
                }
                add(AlbumVolume(disc + 1, volumeTracks))
            }
        }
        val volumesWithAlbumRefs = parsedVolumes.map { volume ->
            volume.copy(tracks = volume.tracks.map { track ->
                if (track.albumRefs.isEmpty()) track.copy(albumRefs = listOf(album.ref)) else track
            })
        }
        return AlbumOverview(album, volumesWithAlbumRefs.flatMap { it.tracks }, volumesWithAlbumRefs)
    }

    suspend fun getArtistOverview(token: String, ref: ArtistRef, likedArtistIds: Set<String> = emptySet()): ArtistOverview {
        require(ref.source == "yandex" && ref.id.all(Char::isDigit) && ref.id.isNotEmpty())
        val result = getJson("$baseUrl/artists/${ref.id}/brief-info", token).getJSONObject("result")
        val artist = result.optJSONObject("artist")?.let { parseSearchArtist(it, likedArtistIds) }
            ?: SearchArtist(ref, isLiked = ref.id in likedArtistIds)
        val popular = result.optJSONArray("popularTracks") ?: JSONArray()
        val ranked = (0 until popular.length()).mapNotNull { popular.optJSONObject(it)?.let(::parseTrack) }
        if (ranked.isNotEmpty()) return ArtistOverview(artist, ranked, sourceRanked = true)
        val fallback = getArtistTracks(token, ref, page = 0).items
        return ArtistOverview(artist, fallback, sourceRanked = false)
    }

    suspend fun getArtistTracks(
        token: String,
        ref: ArtistRef,
        page: Int = 0,
        pageSize: Int = 100,
        likedSet: Set<String> = emptySet()
    ): SearchPage<Track> {
        require(ref.source == "yandex" && ref.id.isNotBlank() && ref.id.all(Char::isDigit))
        require(page >= 0 && pageSize in 1..100)
        val result = getJson(
            "$baseUrl/artists/${ref.id}/tracks?page=$page&page-size=$pageSize", token
        ).optJSONObject("result") ?: JSONObject()
        val array = result.optJSONArray("tracks") ?: JSONArray()
        val tracks = (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let { item -> parseTrack(item, likedSet) } }
        val pager = result.optJSONObject("pager")
        val total = pager?.optInt("total", -1)?.takeIf { it >= 0 }
            ?: result.optInt("total", -1).takeIf { it >= 0 }
        val hasMore = when {
            pager?.has("hasNextPage") == true -> pager.optBoolean("hasNextPage")
            pager?.has("hasMore") == true -> pager.optBoolean("hasMore")
            total != null -> (page + 1) * pageSize < total
            else -> array.length() >= pageSize
        }
        return SearchPage(tracks, page, total, hasMore)
    }

    suspend fun getArtistAlbums(
        token: String,
        ref: ArtistRef,
        page: Int = 0,
        likedAlbumIds: Set<String> = emptySet()
    ): SearchPage<SearchAlbum> {
        require(ref.source == "yandex" && ref.id.all(Char::isDigit) && ref.id.isNotEmpty())
        val result = getJson("$baseUrl/artists/${ref.id}/direct-albums?page=$page&page-size=20&sort-by=year", token)
            .getJSONObject("result")
        val array = result.optJSONArray("albums") ?: JSONArray()
        val albums = (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let { album -> parseSearchAlbum(album, likedAlbumIds) } }
        val pager = result.optJSONObject("pager")
        val total = pager?.optInt("total", -1)?.takeIf { it >= 0 }
        val perPage = pager?.optInt("perPage", -1)?.takeIf { it > 0 } ?: 20
        val hasMore = when {
            pager?.has("hasNextPage") == true -> pager.optBoolean("hasNextPage")
            pager?.has("hasMore") == true -> pager.optBoolean("hasMore")
            total != null -> (page + 1) * perPage < total
            else -> array.length() >= perPage
        }
        return SearchPage(albums, page, total, hasMore)
    }

    suspend fun setLike(token: String, uid: String, trackId: String, like: Boolean): Boolean {
        return setLikeEntity(token, uid, "tracks", "track-ids", trackId, like)
    }

    suspend fun setArtistLike(token: String, uid: String, artistId: String, like: Boolean): Boolean =
        setLikeEntity(token, uid, "artists", "artist-ids", artistId, like)

    suspend fun setAlbumLike(token: String, uid: String, albumId: String, like: Boolean): Boolean =
        setLikeEntity(token, uid, "albums", "album-ids", albumId, like)

    private suspend fun setLikeEntity(
        token: String,
        uid: String,
        entity: String,
        idParameter: String,
        id: String,
        like: Boolean
    ): Boolean {
        require(uid.isNotBlank() && id.isNotBlank() && id.all(Char::isDigit))
        val action = if (like) "add-multiple" else "remove"
        postFormJson("$baseUrl/users/$uid/likes/$entity/$action", token, mapOf(idParameter to id))
        return true
    }

    suspend fun getTrackLyrics(token: String, trackId: String, format: String = "LRC"): TrackLyrics? {
        require(trackId.isNotBlank() && trackId.all(Char::isDigit))
        require(format == "LRC" || format == "TEXT")
        val formats = if (format == "LRC") listOf("LRC", "TEXT") else listOf("TEXT")
        for (requestedFormat in formats) {
            val timestamp = (System.currentTimeMillis() / 1000).toString()
            val mac = Mac.getInstance("HmacSHA256").apply {
                init(SecretKeySpec(LYRICS_SIGN_KEY.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            }
            val sign = Base64.encodeToString(mac.doFinal("$trackId$timestamp".toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
            val url = "$baseUrl/tracks/$trackId/lyrics".toHttpUrl().newBuilder()
                .addQueryParameter("format", requestedFormat)
                .addQueryParameter("timeStamp", timestamp)
                .addQueryParameter("sign", sign)
                .build()
            val response = getJson(url.toString(), token, notFoundAsEmpty = true)
            check(response.has("result")) { "Некорректный ответ сервиса текстов" }
            if (response.isNull("result")) continue
            val result = response.getJSONObject("result")
            fun stringValue(key: String) = result.opt(key)?.takeIf { it is String }?.toString()?.takeIf(String::isNotBlank)
            val text = stringValue("text") ?: stringValue("fullLyrics")
                ?: stringValue("downloadUrl")?.let { getText(it) }
            if (!text.isNullOrBlank()) {
                return TrackLyrics(trackId, text, stringValue("format") ?: requestedFormat)
            }
        }
        return null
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
        val apiHost = runCatching { baseUrl.toHttpUrl().host }.getOrNull()
        val downloadHost = runCatching { downloadInfoUrl.toHttpUrl().host }.getOrNull()
        val xmlJson = getJson(
            "${downloadInfoUrl}${sep}format=json",
            token.takeIf { apiHost != null && apiHost.equals(downloadHost, ignoreCase = true) }
        )
        val host = xmlJson.getString("host")
        val path = xmlJson.getString("path")
        val ts = xmlJson.getString("ts")
        val s = xmlJson.getString("s")
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        val sign = md5(SIGN_SALT + normalizedPath.removePrefix("/") + s)
        return "https://$host/get-mp3/$sign/$ts$normalizedPath"
    }

    private fun md5(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun parseTrack(obj: JSONObject, likedSet: Set<String> = emptySet()): Track? {
        val id = obj.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: return null
        val title = obj.optNonBlankString("title") ?: "Без названия"
        val version = obj.optNonBlankString("version")
        val fullTitle = if (version != null) "$title ($version)" else title
        val artistsArr = obj.optJSONArray("artists") ?: JSONArray()
        val artists = (0 until artistsArr.length())
            .mapNotNull { artistsArr.optJSONObject(it)?.optNonBlankString("name") }
            .joinToString(", ")
            .ifBlank { "Неизвестный исполнитель" }
        val durationMs = obj.optLong("durationMs", 0L)
        val coverUri = obj.optNonBlankString("coverUri")
            ?: obj.optJSONArray("albums")?.optJSONObject(0)?.optNonBlankString("coverUri")
        val artistRefs = parseArtistRefs(artistsArr)
        val albumRefs = obj.optJSONArray("albums")?.let { albums ->
            (0 until albums.length()).mapNotNull { index ->
                val album = albums.optJSONObject(index) ?: return@mapNotNull null
                val albumId = album.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
                val albumTitle = album.optNonBlankString("title") ?: "Альбом"
                AlbumRef(id = albumId, title = albumTitle)
            }
        }.orEmpty()
        return Track(
            id = id,
            title = fullTitle,
            artists = artists,
            durationMs = durationMs,
            coverUrl = formatCover(coverUri),
            isLiked = id in likedSet,
            artistRefs = artistRefs,
            albumRefs = albumRefs
        )
    }

    private fun parseArtistRefs(array: JSONArray): List<ArtistRef> =
        (0 until array.length()).mapNotNull { index ->
            val artist = array.optJSONObject(index) ?: return@mapNotNull null
            val id = artist.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
            val name = artist.optNonBlankString("name") ?: return@mapNotNull null
            ArtistRef(id = id, name = name)
        }

    private fun JSONArray?.stringValues(): List<String> = this?.let { array ->
        (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
    }.orEmpty()

    private fun formatCover(coverUri: String?): String? {
        if (coverUri.isNullOrBlank()) return null
        val clean = coverUri.replace("%%", "1000x1000")
        return if (clean.startsWith("http")) clean else "https://$clean"
    }
}
