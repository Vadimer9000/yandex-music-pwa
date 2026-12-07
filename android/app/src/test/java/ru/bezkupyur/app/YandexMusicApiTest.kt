package ru.bezkupyur.app

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.bezkupyur.app.data.AlbumRef
import ru.bezkupyur.app.data.AuthenticationExpiredException
import ru.bezkupyur.app.data.ArtistRef
import ru.bezkupyur.app.data.PlaylistItem
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.YandexMusicApi
import ru.bezkupyur.app.player.toMediaItem
import ru.bezkupyur.app.player.toTrack
import java.net.URLDecoder
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class YandexMusicApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: YandexMusicApi

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
    }

    @After fun tearDown() = server.shutdown()

    @Test fun libraryWaveAndSearchKeepAllReferencesThroughPlaybackItems() = runBlocking {
        val json = """{"id":12,"title":"Song","artists":[{"id":7,"name":"Artist"},{"id":8,"name":"Guest"}],
            "albums":[{"id":55,"title":"Record"}]}""".trimIndent()
        server.enqueue(MockResponse().setBody("""{"result":[$json]}"""))
        val library = api.getTracksByIds("token", listOf("12")).single()
        server.enqueue(MockResponse().setBody("""{"result":{"batchId":"batch","sequence":[{"track":$json}]}}"""))
        val wave = api.getWave("token", "user:onyourwave").tracks.single()
        server.enqueue(MockResponse().setBody("""{"result":{"tracks":{"results":[$json]}}}"""))
        val search = api.searchTracksPage("token", "Song", 0).items.single()
        listOf(library, wave, search).forEach { track ->
            val restored = track.toMediaItem(track === wave).toTrack()
            assertEquals(listOf("7", "8"), restored.artistRefs.map { it.id })
            assertEquals("55", restored.albumRefs.single().id)
        }
        assertEquals("12", wave.toMediaItem(true).toTrack().originalYandexTrackId)
        assertEquals("batch", wave.toMediaItem(true).toTrack().rotorBatchId)
    }

    @Test fun nullReferenceIdsDoNotEnableNavigation() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":[{"id":12,"title":"Song",
            "artists":[{"id":null,"name":"Artist"}],"albums":[{"id":null,"title":"Record"}]}]}"""))
        val track = api.getTracksByIds("token", listOf("12")).single()
        assertTrue(track.artistRefs.isEmpty())
        assertTrue(track.albumRefs.isEmpty())
    }

    @Test fun artistTracksParseMetadataAndPagination() = runBlocking {
        server.enqueue(MockResponse().setBody("""
            {"result":{"tracks":[{"id":12,"title":"Song","artists":[{"id":7,"name":"Artist"}],
              "albums":[{"id":55,"title":"Record"}]}],"pager":{"total":201}}}
        """.trimIndent()))

        val page = api.getArtistTracks("token", ArtistRef(id = "7", name = "Artist"), page = 1, pageSize = 100)

        assertEquals(1, page.page)
        assertEquals(201, page.total)
        assertTrue(page.hasNextPage)
        assertEquals("7", page.items.single().artistRefs.single().id)
        assertEquals(AlbumRef(id = "55", title = "Record"), page.items.single().albumRefs.single())
        assertEquals("/artists/7/tracks?page=1&page-size=100", server.takeRequest().path)
    }

    @Test fun albumKeepsVolumesAndAdditionalReleaseData() = runBlocking {
        server.enqueue(MockResponse().setBody("""
            {"result":{"id":55,"title":"Record","year":2024,"releaseDate":"2024-02-03T00:00:00+00:00",
              "type":"compilation","isCompilation":true,"trackCount":3,"genre":"rock",
              "artists":[{"id":7,"name":"Artist"}],"volumes":[[{"id":1,"title":"One"}],[],[{"id":2,"title":"Two"}]]}}
        """.trimIndent()))

        val album = api.getAlbumOverview("token", AlbumRef(id = "55", title = "Record"))

        assertEquals("2024-02-03T00:00:00+00:00", album.album.releaseDate)
        assertEquals("rock", album.album.genre)
        assertEquals(3, album.album.trackCount)
        assertTrue(album.album.isCompilation)
        assertEquals(listOf(1, 2, 3), album.volumes.map { it.number })
        assertEquals(listOf("1", "2"), album.tracks.map { it.id })
        assertEquals("55", album.tracks.first().albumRefs.single().id)
    }

    @Test fun artistOverviewParsesProfileAndLikeState() = runBlocking {
        server.enqueue(MockResponse().setBody("""
            {"result":{"artist":{"id":7,"name":"Artist","description":{"text":"Bio"},
              "genres":["rock","indie"],"various":false,"counts":{"tracks":11,"directAlbums":4,"compilations":2,"likes":9}},
              "popularTracks":[{"id":12,"title":"Song"}]}}
        """.trimIndent()))

        val overview = api.getArtistOverview("token", ArtistRef(id = "7", name = "Artist"), setOf("7"))

        assertEquals("Bio", overview.artist.description)
        assertEquals(listOf("rock", "indie"), overview.artist.genres)
        assertEquals(11, overview.artist.trackCount)
        assertEquals(4, overview.artist.directAlbumCount)
        assertEquals(2, overview.artist.compilationCount)
        assertEquals(9, overview.artist.likesCount)
        assertTrue(overview.artist.isLiked)
    }

    @Test fun likeOperationsUseEntitySpecificEndpointsAndParameters() = runBlocking {
        repeat(4) { server.enqueue(MockResponse().setBody("{\"result\":{}}")) }

        assertTrue(api.setArtistLike("token", "42", "7", true))
        assertTrue(api.setArtistLike("token", "42", "7", false))
        assertTrue(api.setAlbumLike("token", "42", "55", true))
        assertTrue(api.setAlbumLike("token", "42", "55", false))

        val requests = (0 until 4).map { server.takeRequest() }
        assertEquals("/users/42/likes/artists/add-multiple", requests[0].path)
        assertTrue(requests[0].body.readUtf8().contains("artist-ids=7"))
        assertEquals("/users/42/likes/artists/remove", requests[1].path)
        assertEquals("/users/42/likes/albums/add-multiple", requests[2].path)
        assertTrue(requests[2].body.readUtf8().contains("album-ids=55"))
        assertEquals("/users/42/likes/albums/remove", requests[3].path)
    }

    @Test fun likedArtistAndAlbumIdsAreReadFromLibrary() = runBlocking {
        server.enqueue(MockResponse().setBody("""
            {"result":{"library":{"artists":[{"id":7},{"id":"8"}]}}}
        """.trimIndent()))
        server.enqueue(MockResponse().setBody("""
            {"result":{"library":{"albums":[{"id":55}]}}}
        """.trimIndent()))

        assertEquals(listOf("7", "8"), api.getLikedArtistIds("token", "42"))
        assertEquals(listOf("55"), api.getLikedAlbumIds("token", "42"))
        assertEquals("/users/42/likes/artists", server.takeRequest().path)
        assertEquals("/users/42/likes/albums", server.takeRequest().path)
    }

    @Test fun lyricsAreDownloadedAndPlaylistAdditionKeepsAlbumId() = runBlocking {
        server.enqueue(MockResponse().setBody("""
            {"result":{"downloadUrl":"${server.url("/lyrics")}","format":"LRC"}}
        """.trimIndent()))
        server.enqueue(MockResponse().setBody("[00:01.00]line one"))
        server.enqueue(MockResponse().setBody("""
            {"result":{"revision":9}}
        """.trimIndent()))

        val lyrics = api.getTrackLyrics("token", "12")
        assertEquals("[00:01.00]line one", lyrics?.text)
        assertEquals("LRC", lyrics?.format)
        val request = server.takeRequest()
        val url = request.requestUrl!!
        assertEquals("/tracks/12/lyrics", url.encodedPath)
        assertEquals("LRC", url.queryParameter("format"))
        assertEquals("OAuth token", request.getHeader("Authorization"))
        val timestamp = url.queryParameter("timeStamp")!!
        assertTrue(kotlin.math.abs(System.currentTimeMillis() / 1000 - timestamp.toLong()) < 10)
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec("p93jhgh689SBReK6ghtw62".toByteArray(), "HmacSHA256"))
        }
        assertEquals(Base64.getEncoder().encodeToString(mac.doFinal("12$timestamp".toByteArray())), url.queryParameter("sign"))
        val download = server.takeRequest()
        assertEquals("/lyrics", download.path)
        assertNull(download.getHeader("Authorization"))

        val nextRevision = api.addTracksToPlaylist(
            "token",
            PlaylistItem("42", "3", "Mix", 1, revision = 8),
            listOf(Track("12", "Song", "Artist", albumRefs = listOf(AlbumRef(id = "55", title = "Record"))))
        )
        assertEquals(9L, nextRevision)
        val addRequest = server.takeRequest()
        assertEquals("/users/42/playlists/3/tracks/add", addRequest.path)
        val fields = addRequest.body.readUtf8().split('&').associate {
            val parts = it.split('=', limit = 2)
            URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts.getOrElse(1) { "" }, "UTF-8")
        }
        assertEquals("8", fields["revision"])
        val addedTracks = JSONArray(fields.getValue("tracks"))
        assertEquals("12", addedTracks.getJSONObject(0).getString("id"))
        assertEquals("55", addedTracks.getJSONObject(0).getString("albumId"))
    }

    @Test fun lyricsFallBackToPlainTextWhenLrcIsMissing() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setBody("""{"result":{"downloadUrl":"${server.url("/plain")}"}}"""))
        server.enqueue(MockResponse().setBody("Обычный текст\nВторая строка"))

        val lyrics = api.getTrackLyrics("token", "12")

        assertEquals("TEXT", lyrics?.format)
        assertEquals("Обычный текст\nВторая строка", lyrics?.text)
        assertEquals("LRC", server.takeRequest().requestUrl!!.queryParameter("format"))
        assertEquals("TEXT", server.takeRequest().requestUrl!!.queryParameter("format"))
        assertEquals("/plain", server.takeRequest().path)
    }

    @Test fun nullAndBlankLyricsAreAbsenceRatherThanLiteralNull() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":{"text":null,"fullLyrics":null,"downloadUrl":null}}"""))
        server.enqueue(MockResponse().setBody("""{"result":{"text":"   "}}"""))
        assertNull(api.getTrackLyrics("token", "12"))
        assertEquals(2, server.requestCount)
    }

    @Test fun explicitTextRequestDoesNotTryLrc() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":{"fullLyrics":"Plain text"}}"""))
        assertEquals("Plain text", api.getTrackLyrics("token", "12", "TEXT")?.text)
        assertEquals("TEXT", server.takeRequest().requestUrl!!.queryParameter("format"))
        assertEquals(1, server.requestCount)
    }

    @Test fun lyricsErrorsDoNotMasqueradeAsMissingText() = runBlocking {
        for (response in listOf(
            MockResponse().setResponseCode(500),
            MockResponse().setBody("""{"error":{"message":"unavailable"}}""")
        )) {
            server.enqueue(response)
            val error = runCatching { api.getTrackLyrics("token", "12") }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
        }
        assertEquals(2, server.requestCount)
    }

    @Test fun cdnFailureDoesNotExpireAccountSession() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":{"downloadUrl":"${server.url("/expired")}"}}"""))
        server.enqueue(MockResponse().setResponseCode(403))
        val error = runCatching { api.getTrackLyrics("token", "12") }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertFalse(error is AuthenticationExpiredException)
        assertEquals(2, server.requestCount)
    }

    @Test fun lyricsAuthenticationFailureIsNotRetriedAsAnotherFormat() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))
        val error = runCatching { api.getTrackLyrics("token", "12") }.exceptionOrNull()
        assertTrue(error is AuthenticationExpiredException)
        assertEquals(1, server.requestCount)
    }

    @Test fun artistRotorUsesQueueContinuation() = runBlocking {
        server.enqueue(MockResponse().setBody("""
            {"result":{"batchId":"batch","sequence":[{"track":{"id":12,"title":"Song"}}]}}
        """.trimIndent()))

        val batch = api.getArtistWave("token", ArtistRef(id = "7", name = "Artist"), queueTrackId = "12")

        assertEquals("batch", batch.batchId)
        assertEquals("12", batch.tracks.single().originalYandexTrackId)
        val request = server.takeRequest()
        assertTrue(request.path!!.startsWith("/rotor/station/artist:7/tracks?"))
        assertTrue(request.path!!.contains("queue=12"))
        assertFalse(batch.tracks.single().isLiked)
    }
}
