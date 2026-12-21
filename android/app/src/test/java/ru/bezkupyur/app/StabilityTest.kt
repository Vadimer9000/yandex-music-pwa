package ru.bezkupyur.app

import android.app.Application
import android.content.ContextWrapper
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import ru.bezkupyur.app.data.*
import ru.bezkupyur.app.player.toMediaItem
import ru.bezkupyur.app.player.toTrack
import ru.bezkupyur.app.ui.PlayerViewModel
import ru.bezkupyur.app.ui.extractOAuthToken
import java.util.concurrent.TimeUnit

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class StabilityTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var server: MockWebServer
    private lateinit var app: Application
    private val models = ViewModelStore()

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        app = RuntimeEnvironment.getApplication()
        server = MockWebServer().apply { start() }
        AuthStore(app).clear()
    }

    @After fun tearDown() {
        models.clear()
        Dispatchers.resetMain()
        server.shutdown()
    }

    private fun model(): PlayerViewModel {
        val api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        return PlayerViewModel(app, api, false).also { models.put("player", it) }
    }

    @Test fun hidingCatalogTabPersistsAndKeepsDirectAccess() {
        val vm = model()
        vm.updateSettings(AppSettings(showUncensoredTab = true))
        vm.selectTab(ru.bezkupyur.app.ui.AppTab.UNCENSORED)
        vm.updateSettings(vm.state.value.settings.copy(showUncensoredTab = false))
        assertEquals(ru.bezkupyur.app.ui.AppTab.WAVE, vm.state.value.activeTab)
        assertFalse(SettingsStore(app).settings.showUncensoredTab)

        val restored = model()
        assertFalse(restored.state.value.settings.showUncensoredTab)
        restored.selectTab(ru.bezkupyur.app.ui.AppTab.UNCENSORED)
        assertEquals(ru.bezkupyur.app.ui.AppTab.UNCENSORED, restored.state.value.activeTab)
        // Other settings must not close a catalog opened through a direct entry point.
        restored.updateSettings(restored.state.value.settings.copy(autoReplaceUncensored = false))
        assertEquals(ru.bezkupyur.app.ui.AppTab.UNCENSORED, restored.state.value.activeTab)
        restored.selectTab(ru.bezkupyur.app.ui.AppTab.MY)
        restored.updateSettings(restored.state.value.settings.copy(showUncensoredTab = true))
        assertEquals(ru.bezkupyur.app.ui.AppTab.MY, restored.state.value.activeTab)
    }

    private fun store(): OfflineStore {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        return OfflineStore(context, OkHttpClient())
    }

    private fun prepareAuthenticatedLibrary() {
        AuthStore(app).apply { token = "test-token"; uid = "12" }
        // Likes are available only after a confirmed library snapshot. Keep these
        // auto-download tests independent of persisted likes and auth notifications.
        app.getSharedPreferences("bezkupyur_track_likes", 0).edit().clear()
            .putStringSet("ids:12", emptySet()).commit()
    }

    private fun audio() = ByteArray(4096).also { it[0] = 73; it[1] = 68; it[2] = 51 }
    private fun result(id: String, title: String) = """{"result":{"tracks":{"results":[{"id":"$id","title":"$title","artists":[]}]}}}"""

    @Test fun autoDownloadStartsAfterLikeButNotUnlike() = runBlocking<Unit> {
        prepareAuthenticatedLibrary()
        val vm = model()
        vm.updateSettings(AppSettings(autoDownload = true))
        val track = Track("123", "Liked", "Artist")
        server.enqueue(MockResponse().setBody("{}"))
        // An empty stream list makes the download finish without writing an audio file.
        server.enqueue(MockResponse().setBody("""{"result":[]}"""))
        vm.toggleLike(track)
        assertEquals("/users/12/likes/tracks/add-multiple", server.takeRequest(3, TimeUnit.SECONDS)?.path)
        assertEquals("/tracks/123/download-info", server.takeRequest(3, TimeUnit.SECONDS)?.path)
        withTimeout(5000) { vm.state.first { it.likedTracks.size == 1 && it.downloadingIds.isEmpty() } }
        server.enqueue(MockResponse().setBody("{}"))
        vm.toggleLike(track)
        assertEquals("/users/12/likes/tracks/remove", server.takeRequest(3, TimeUnit.SECONDS)?.path)
        withTimeout(5000) { vm.state.first { it.likedTracks.isEmpty() } }
        assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
    }

    @Test fun unlikeKeepsDownloadedAudioAndStopsNewAutomaticRequests() = runBlocking<Unit> {
        prepareAuthenticatedLibrary()
        // Like requests require a numeric Yandex track ID.
        val track = Track("987654321", "Cached", "Artist")
        val offline = OfflineStore(app, OkHttpClient())
        server.enqueue(MockResponse().setHeader("Content-Type", "audio/mpeg").setBody(Buffer().write(audio())))
        offline.downloadTrack(track, server.url("/cached.mp3").toString())
        assertEquals("/cached.mp3", server.takeRequest(3, TimeUnit.SECONDS)?.path)
        try {
            val vm = model()
            vm.updateSettings(AppSettings(autoDownload = false))
            server.enqueue(MockResponse().setBody("{}"))
            vm.toggleLike(track)
            assertEquals("/users/12/likes/tracks/add-multiple", server.takeRequest(3, TimeUnit.SECONDS)?.path)
            withTimeout(5000) { vm.state.first { it.likedTracks.size == 1 } }
            vm.updateSettings(AppSettings(autoDownload = true))
            server.enqueue(MockResponse().setBody("{}"))
            vm.toggleLike(track)
            assertEquals("/users/12/likes/tracks/remove", server.takeRequest(3, TimeUnit.SECONDS)?.path)
            withTimeout(5000) { vm.state.first { it.likedTracks.isEmpty() } }
            assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
            assertTrue(OfflineStore(app, OkHttpClient()).isDownloaded(track.id))
            assertTrue(offline.totalBytes() >= audio().size)
        } finally {
            offline.deleteTrack(track.id)
        }
    }

    @Test fun disabledAutoDownloadDoesNotStartOnLikeAndManualDownloadStillWorks() = runBlocking<Unit> {
        prepareAuthenticatedLibrary()
        val vm = model()
        vm.updateSettings(AppSettings(autoDownload = false))
        val track = Track("123", "Liked", "Artist")
        server.enqueue(MockResponse().setBody("{}"))
        vm.toggleLike(track)
        assertEquals("/users/12/likes/tracks/add-multiple", server.takeRequest(3, TimeUnit.SECONDS)?.path)
        withTimeout(5000) { vm.state.first { it.likedTracks.size == 1 } }
        assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
        server.enqueue(MockResponse().setBody("""{"result":[]}"""))
        vm.downloadTrack(track)
        assertEquals("/tracks/123/download-info", server.takeRequest(3, TimeUnit.SECONDS)?.path)
        withTimeout(5000) { vm.state.first { it.downloadingIds.isEmpty() } }
    }

    @Test fun librarySyncDownloadsLikedTracksWhenEnabled() = verifyLibraryAutoDownload(true)

    @Test fun librarySyncDoesNotDownloadWhenDisabled() = verifyLibraryAutoDownload(false)

    private fun verifyLibraryAutoDownload(enabled: Boolean) = runBlocking<Unit> {
        prepareAuthenticatedLibrary()
        val downloadRequests = java.util.concurrent.atomic.AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = when (request.requestUrl?.encodedPath) {
                    "/account/status" -> """{"result":{"account":{"uid":12,"login":"test"}}}"""
                    "/users/12/likes/tracks" -> """{"result":{"library":{"tracks":[{"id":"123"}]}}}"""
                    "/tracks" -> """{"result":[{"id":"123","title":"Liked","artists":[]}]}"""
                    "/tracks/123/download-info" -> {
                        downloadRequests.incrementAndGet()
                        """{"result":[]}"""
                    }
                    else -> """{"result":{}}"""
                }
                return MockResponse().setBody(body)
            }
        }
        val vm = model()
        vm.updateSettings(AppSettings(autoDownload = enabled))
        vm.onTokenReceived("test-token")
        withTimeout(5000) { vm.state.first { !it.isLoadingLibrary && it.likedTracks.size == 1 } }
        if (enabled) {
            withTimeout(5000) { vm.state.first { downloadRequests.get() == 1 && it.downloadingIds.isEmpty() } }
        } else {
            delay(300)
            assertEquals(0, downloadRequests.get())
        }
    }

    @Test fun delayedSearchCannotReplaceNewResults() = runBlocking {
        AuthStore(app).token = "test-token"
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.requestUrl?.queryParameter("text") == "old")
                    MockResponse().setBody(result("1", "Old")).setBodyDelay(1, TimeUnit.SECONDS)
                else MockResponse().setBody(result("2", "New"))
        }
        val vm = model()
        vm.search("old")
        assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
        vm.search("new")
        withTimeout(5000) { vm.state.first { it.searchResults.firstOrNull()?.id == "2" } }
        delay(1200)
        assertEquals("2", vm.state.value.searchResults.single().id)
        assertEquals("new", vm.state.value.searchQuery)
    }

    @Test fun expandedCatalogSearchParsesArtistArtworkAndPageMetadata() = runBlocking {
        val api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        server.enqueue(MockResponse().setBody("""{"result":{
            "tracks":{"total":21,"perPage":20,"results":[{"id":"12","title":"Song","artists":[]}]},
            "artists":{"total":1,"perPage":20,"results":[{"id":"34","name":"Artist",
              "cover":{"uri":"avatars.yandex.net/%%"}}]},
            "albums":{"total":1,"perPage":20,"results":[{"id":"56","title":"Record",
              "artists":[{"id":"34","name":"Artist"}]}]}
        }}"""))
        val page = api.searchCatalog("test-token", "query")
        assertEquals("34", page.artists?.items?.single()?.ref?.id)
        assertEquals("https://avatars.yandex.net/1000x1000", page.artists?.items?.single()?.coverUrl)
        assertEquals("56", page.albums?.items?.single()?.ref?.id)
        assertEquals(listOf("34"), page.albums?.items?.single()?.let { album -> album.artists.map { it.id } })
        assertTrue(page.tracks?.hasNextPage == true)
    }

    @Test fun artistOverviewPreservesSourcePopularityAndArtwork() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":{"artist":{"id":"34","name":"Artist",
            "cover":{"uri":"avatars.yandex.net/%%"}},"popularTracks":[
            {"id":"2","title":"Popular"},{"id":"1","title":"Other"}]}}"""))
        val api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        val overview = api.getArtistOverview("test-token", ArtistRef(id = "34", name = "Artist"))
        assertTrue(overview.sourceRanked)
        assertEquals(listOf("2", "1"), overview.popularTracks.map { it.id })
        assertEquals("https://avatars.yandex.net/1000x1000", overview.artist.coverUrl)
        assertEquals("/artists/34/brief-info", server.takeRequest().path)
    }

    @Test fun artistWithoutPopularityFallsBackToCatalogTracks() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":{"artist":{"id":"34","name":"Artist"}}}"""))
        server.enqueue(MockResponse().setBody("""{"result":{"tracks":[{"id":"1","title":"Song"}]}}"""))
        val api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        val overview = api.getArtistOverview("test-token", ArtistRef(id = "34", name = "Artist"))
        assertFalse(overview.sourceRanked)
        assertEquals("1", overview.popularTracks.single().id)
    }

    @Test fun artistAlbumsExposeNextPageAndMetadata() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":{"pager":{"total":21},"albums":[
            {"id":"56","title":"Record","year":2026}]}}"""))
        val api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        val page = api.getArtistAlbums("test-token", ArtistRef(id = "34", name = "Artist"))
        assertTrue(page.hasNextPage)
        assertEquals(2026, page.items.single().year)
        assertEquals("0", server.takeRequest().requestUrl?.queryParameter("page"))
    }

    @Test fun artistTrackPagesRetryWithoutLosingLoadedTracksOrDuplicatingRows() = runBlocking {
        AuthStore(app).token = "test-token"
        val nextPageRequests = java.util.concurrent.atomic.AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath.orEmpty()
                return when {
                    path.endsWith("/brief-info") -> MockResponse().setBody(
                        """{"result":{"artist":{"id":"34","name":"Artist"},
                            "popularTracks":[{"id":"1","title":"First"}]}}""")
                    path.endsWith("/tracks") && request.requestUrl?.queryParameter("page") == "0" ->
                        MockResponse().setBody("""{"result":{"tracks":[{"id":"1","title":"First"}],
                            "pager":{"hasNextPage":true}}}""")
                    path.endsWith("/tracks") -> {
                        if (nextPageRequests.incrementAndGet() == 1) MockResponse().setResponseCode(400)
                        else MockResponse().setBody("""{"result":{"tracks":[{"id":"1","title":"First"},
                            {"id":"2","title":"Second"}],"pager":{"hasNextPage":false}}}""")
                    }
                    else -> MockResponse().setBody("""{"result":{}}""")
                }
            }
        }
        val vm = model()
        vm.updateSettings(AppSettings())
        vm.openArtist(SearchArtist(ArtistRef(id = "34", name = "Artist")))
        withTimeout(5000) { vm.state.first { it.artistTracksPage == 0 && !it.artistLoading } }
        assertEquals(listOf("1"), vm.state.value.artistAllTracks.map { it.id })
        vm.loadArtistTracks()
        withTimeout(5000) { vm.state.first { it.artistTracksError != null } }
        assertEquals(0, vm.state.value.artistTracksPage)
        assertEquals(listOf("1"), vm.state.value.artistAllTracks.map { it.id })
        assertTrue(vm.state.value.artistTracksHasMore)
        vm.loadArtistTracks()
        withTimeout(5000) { vm.state.first { it.artistTracksPage == 1 && !it.artistTracksLoading } }
        assertNull(vm.state.value.artistTracksError)
        assertEquals(listOf("1", "2"), vm.state.value.artistAllTracks.map { it.id })
        assertFalse(vm.state.value.artistTracksHasMore)
        vm.loadArtistTracks()
        assertEquals(2, nextPageRequests.get())
        assertFalse(vm.state.value.artistTracksLoading)
    }

    @Test fun closingArtistRejectsDelayedResponsesAndPreservesSearch() = runBlocking {
        AuthStore(app).token = "test-token"
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse().setBody(
                if (request.path.orEmpty().contains("brief-info"))
                    """{"result":{"artist":{"id":"34","name":"Artist"},"popularTracks":[{"id":"1","title":"Song"}]}}"""
                else """{"result":{"albums":[]}}"""
            ).setBodyDelay(1, TimeUnit.SECONDS)
        }
        val vm = model()
        vm.openArtist(SearchArtist(ArtistRef(id = "34", name = "Artist")))
        assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
        vm.closeArtist()
        delay(1200)
        assertNull(vm.state.value.selectedArtist)
        assertTrue(vm.state.value.artistTracks.isEmpty())
        assertTrue(vm.state.value.artistAlbums.isEmpty())
        assertFalse(vm.state.value.artistLoading)
        assertFalse(vm.state.value.artistAlbumsLoading)
    }

    @Test fun albumPreservesDiscOrderAndRepeatedTracks() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":{"id":"90","title":"Album","year":2024,
          "artists":[{"id":"34","name":"Artist"}],"coverUri":"example.invalid/%%",
          "volumes":[[{"id":"3","title":"Third"},{"id":"1","title":"First"}],
                     [{"id":"3","title":"Third again"},{"id":"2","title":"Second"}]]}}"""))
        val api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        val result = api.getAlbumOverview("test", AlbumRef(id = "90", title = "Album"))
        assertEquals("/albums/90/with-tracks", server.takeRequest().path)
        assertEquals(listOf("3", "1", "3", "2"), result.tracks.map { it.id })
        assertEquals(2024, result.album.year)
        assertEquals("Artist", result.album.artists.single().name)
        assertNotNull(result.album.coverUrl)
    }

    @Test fun selectingRepeatedTrackKeepsItsQueuePosition() {
        val vm = model()
        val track = Track("3", "Repeated", "Artist")
        vm.playQueue(listOf(track, Track("1", "Other", "Artist"), track), 2)
        assertEquals(2, vm.state.value.currentIndex)
        assertEquals(listOf("3", "1", "3"), vm.state.value.currentQueue.map { it.id })
    }

    @Test fun albumPlaybackKeepsDiscOrderSelectedOccurrenceAndSourceAfterClosing() = runBlocking {
        AuthStore(app).token = "test-token"
        server.enqueue(MockResponse().setBody("""{"result":{"id":"90","title":"Album",
          "volumes":[[{"id":"3","title":"Third"},{"id":"1","title":"First"}],
                     [{"id":"3","title":"Reprise"},{"id":"2","title":"Second"}]]}}"""))
        val vm = model()
        vm.openAlbum(SearchAlbum(AlbumRef(id = "90", title = "Album")))
        withTimeout(5000) { vm.state.first { !it.albumLoading } }
        assertNull(vm.state.value.albumError)
        vm.playAlbumTracks(2)
        assertEquals(listOf("3", "1", "3", "2"), vm.state.value.currentQueue.map { it.id })
        assertEquals(2, vm.state.value.currentIndex)
        assertEquals("Reprise", vm.state.value.currentTrack?.title)
        assertEquals("Album", vm.state.value.playbackSource)
        assertFalse(vm.state.value.isWaveQueue)
        vm.closeAlbum()
        vm.playQueue(vm.state.value.currentQueue, 3)
        assertEquals("Album", vm.state.value.playbackSource)
        assertEquals("2", vm.state.value.currentTrack?.id)
        vm.playAlbumTracks()
        assertEquals("2", vm.state.value.currentTrack?.id)
    }

    @Test fun artistPlaybackUsesPopularityOrderAndWholeQueue() = runBlocking {
        AuthStore(app).token = "test-token"
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse().setBody(
                if (request.path.orEmpty().contains("brief-info"))
                    """{"result":{"artist":{"id":"34","name":"Artist"},"popularTracks":[
                      {"id":"3","title":"Popular"},{"id":"1","title":"Other"}]}}"""
                else """{"result":{"albums":[]}}"""
            )
        }
        val vm = model()
        vm.openArtist(SearchArtist(ArtistRef(id = "34", name = "Artist")))
        withTimeout(5000) { vm.state.first { !it.artistLoading } }
        assertNull(vm.state.value.artistError)
        vm.playArtistTracks()
        assertEquals(0, vm.state.value.currentIndex)
        assertEquals(listOf("3", "1"), vm.state.value.currentQueue.map { it.id })
        vm.playArtistTracks(1)
        assertEquals(1, vm.state.value.currentIndex)
        assertEquals("Artist", vm.state.value.playbackSource)
        assertFalse(vm.state.value.isWaveQueue)
        vm.playArtistTracks(99)
        assertEquals(1, vm.state.value.currentIndex)
        vm.closeArtist()
        assertEquals(listOf("3", "1"), vm.state.value.currentQueue.map { it.id })
        assertEquals("Artist", vm.state.value.playbackSource)
    }

    @Test fun albumBackRetainsArtistAndClosingArtistClearsAlbum() {
        val vm = model() // No token: deterministic authentication error, no network requests.
        val artist = SearchArtist(ArtistRef(id = "34", name = "Artist"))
        val album = SearchAlbum(AlbumRef(id = "90", title = "Album"))
        vm.openArtist(artist)
        vm.openAlbum(album)
        assertEquals(album, vm.state.value.selectedAlbum)
        assertNotNull(vm.state.value.albumError)
        assertFalse(vm.state.value.albumLoading)
        vm.closeAlbum()
        assertEquals(artist, vm.state.value.selectedArtist)
        assertNull(vm.state.value.selectedAlbum)
        vm.openAlbum(album)
        vm.closeArtist()
        assertNull(vm.state.value.selectedAlbum)
        assertNull(vm.state.value.selectedArtist)
    }

    @Test fun artistTracksSurviveAlbumFailureAndListeningCountsPersist() = runBlocking {
        AuthStore(app).token = "test-token"
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.path.orEmpty().contains("brief-info")) MockResponse().setBody(
                    """{"result":{"artist":{"id":"34","name":"Artist"},"popularTracks":[{"id":"1","title":"Song"}]}}"""
                ) else MockResponse().setResponseCode(500)
        }
        val vm = model()
        vm.openArtist(SearchArtist(ArtistRef(id = "34", name = "Artist")))
        withTimeout(5000) { vm.state.first { !it.artistLoading && it.artistAlbumsError != null } }
        assertEquals("1", vm.state.value.artistTracks.single().id)
        val store = ListeningStore(app)
        val before = store.counts()["artist-test"] ?: 0L
        store.record("artist-test")
        assertEquals(before + 1L, ListeningStore(app).counts()["artist-test"])
    }

    @Test fun clearingSearchCancelsPendingResultsAndSpinner() = runBlocking {
        AuthStore(app).token = "test-token"
        server.enqueue(MockResponse().setBody(result("1", "Old")).setBodyDelay(1, TimeUnit.SECONDS))
        val vm = model()
        vm.search("old")
        assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
        vm.search("")
        delay(1200)
        assertTrue(vm.state.value.searchResults.isEmpty())
        assertFalse(vm.state.value.isLoadingList)
    }

    @Test fun expandedSearchKeepsSuccessfulSectionsWhenAnotherSectionFails() = runBlocking {
        AuthStore(app).token = "test-token"
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.requestUrl?.queryParameter("type")) {
                "track" -> MockResponse().setBody("""{"result":{
                    "tracks":{"total":1,"perPage":20,"results":[{"id":"12","title":"Song","artists":[]}]}
                }}""")
                "album" -> MockResponse().setBody("""{"result":{
                    "albums":{"total":21,"perPage":20,"results":[{"id":"34","title":"Record",
                      "coverUri":"avatars.yandex.net/%%","year":2024,
                      "artists":[{"id":"56","name":"Artist"}]}]}
                }}""")
                "artist" -> MockResponse().setResponseCode(503).setBody("{}")
                else -> MockResponse().setResponseCode(404).setBody("{}")
            }
        }
        val vm = model()
        vm.search("query")
        val state = withTimeout(5000) {
            vm.state.first {
                it.searchErrors.containsKey(SearchSection.ARTISTS) && it.searchLoadingSections.isEmpty()
            }
        }
        assertEquals("12", state.searchResults.single().id)
        assertEquals("34", state.searchAlbums.single().ref.id)
        assertEquals("https://avatars.yandex.net/1000x1000", state.searchAlbums.single().coverUrl)
        assertEquals(listOf("56"), state.searchAlbums.single().artists.map { it.id })
        assertTrue(SearchSection.ALBUMS in state.searchHasMore)
        assertTrue(state.searchLoadingSections.isEmpty())
    }

    @Test fun unavailableTrackShowsErrorAndQueueBoundsAreSafe() = runBlocking {
        val vm = model()
        vm.playQueue(emptyList(), 0)
        vm.playNext()
        vm.playPrevious()
        vm.seekTo(-10)
        vm.togglePlayPause()
        assertNull(vm.state.value.currentTrack)
        vm.playQueue(listOf(Track("1", "Unavailable", "Artist")), 0)
        withTimeout(3000) { vm.state.first { it.statusMessage != null } }
        assertFalse(vm.state.value.isLoadingTrack)
        assertEquals("1", vm.state.value.currentTrack?.id)
    }

    @Test fun offlineDownloadSurvivesStoreRecreation() = runBlocking {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        val first = OfflineStore(context, OkHttpClient())
        server.enqueue(MockResponse().setBody(Buffer().write(audio())))
        val original = Track("12", "Title", "Artist, Guest", originalYandexTrackId = "99",
            artistRefs = listOf(ArtistRef(id = "7", name = "Artist"), ArtistRef(id = "8", name = "Guest")),
            albumRefs = listOf(AlbumRef(id = "55", title = "Record")))
        first.downloadTrack(original, server.url("/audio").toString())
        val restored = OfflineStore(context, OkHttpClient())
        val saved = restored.getDownloadedTracks().single()
        assertEquals("12", saved.id)
        assertEquals(original.originalYandexTrackId, saved.originalYandexTrackId)
        assertEquals(original.artistRefs, saved.artistRefs)
        assertEquals(original.albumRefs, saved.albumRefs)
        assertTrue(restored.isDownloaded("12"))
        assertEquals(audio().size.toLong(), restored.totalBytes())
        assertFalse(files.resolve("offline_tracks").listFiles()!!.any { it.extension == "part" })
        restored.deleteTrack("12")
        assertTrue(first.getDownloadedTracks().isEmpty())
        assertEquals(0L, restored.totalBytes())
    }

    @Test fun htmlResponseIsNeverSavedAsAudio() = runBlocking {
        val store = store()
        server.enqueue(MockResponse().setBody("<html>" + "error".repeat(500)))
        val failure = runCatching { store.downloadTrack(Track("7", "Bad", ""), server.url("/bad").toString()) }
        assertTrue(failure.isFailure)
        assertFalse(store.isDownloaded("7"))
        assertTrue(store.getDownloadedTracks().isEmpty())
    }

    @Test fun failedReplacementPreservesExistingAudio() = runBlocking {
        val store = store()
        server.enqueue(MockResponse().setBody(Buffer().write(audio())))
        store.downloadTrack(Track("7", "Saved", ""), server.url("/audio").toString())
        val before = store.trackFile("7").readBytes()
        // Duplicate taps must not issue another HTTP download or destroy the file.
        store.downloadTrack(Track("7", "Saved", ""), server.url("/missing").toString())
        assertEquals(1, server.requestCount)
        assertArrayEquals(before, store.trackFile("7").readBytes())
    }

    @Test fun offlineIdCannotEscapeStorage() {
        val store = store()
        assertFalse(store.isDownloaded("../../outside"))
        assertTrue(runCatching { store.trackFile("../../outside") }.isFailure)
    }

    @Test fun oauthOnlyAcceptsTokenFromYandexHttpsFragment() {
        assertEquals("test-token", extractOAuthToken("https://music.yandex.ru/#access_token=test-token&expires_in=0"))
        assertNull(extractOAuthToken("https://yandex.ru.attacker.invalid/#access_token=bad"))
        assertNull(extractOAuthToken("http://music.yandex.ru/#access_token=bad"))
        assertNull(extractOAuthToken("https://music.yandex.ru/?access_token=bad"))
    }

    @Test fun logoutDoesNotResurrectAccountAfterLateLogin() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":{"account":{"uid":12,"login":"test"}}}""")
            .setBodyDelay(1, TimeUnit.SECONDS))
        val vm = model()
        vm.onTokenReceived("test-token")
        assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
        vm.logout()
        delay(1200)
        assertNull(vm.state.value.account)
        assertNull(AuthStore(app).token)
    }
    @Test fun v2StorageTemplatesParseNumericIdsDurationsAndAliases() {
        val catalog = UncensoredCatalog(app, OkHttpClient())
        val parsed = HashMap<String, UncensoredCatalog.MutableTrackEntry>()
        catalog.parseV2(org.json.JSONObject("""{
          "sources": [{
            "tracksStorages": [{"urlTemplate":"raw.githubusercontent.com/example/music/main/%%",
              "trackIds":[12,{"id":13,"durationMs":123456}],
              "tracks":{"14":{"id":99,"durationMs":50000}}}],
            "tracks":{"12":{"title":"Song","artists":[{"name":"Artist"}]}},
            "albums":{"1":{"coverUri":"avatars.yandex.net/%%","volumes":[[{"id":13}]]}}
          }]
        }"""), parsed)
        assertEquals(setOf("12", "13", "14"), parsed.keys)
        assertEquals("https://raw.githubusercontent.com/example/music/main/12", parsed["12"]!!.urls.single())
        assertEquals("Song", parsed["12"]!!.title)
        assertEquals("Artist", parsed["12"]!!.artists)
        assertEquals(123456L, parsed["13"]!!.durationMs)
        assertEquals("https://avatars.yandex.net/1000x1000", parsed["13"]!!.coverUrl)
        assertEquals("https://raw.githubusercontent.com/example/music/main/99", parsed["14"]!!.urls.single())
    }

    @Test fun metadataWithoutStorageDoesNotInventAnAudioUrl() {
        val catalog = UncensoredCatalog(app, OkHttpClient())
        val parsed = HashMap<String, UncensoredCatalog.MutableTrackEntry>()
        catalog.parseV2(org.json.JSONObject("""{"sources":[{"tracks":{"12":{"title":"Metadata only"}}}]}"""), parsed)
        assertTrue(parsed.values.all { it.urls.isEmpty() })
    }

    @Test fun fullCatalogAndSearchIncludeEveryTrackBeyondFiveHundred() {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        val json = org.json.JSONArray()
        repeat(1800) { index -> json.put(org.json.JSONObject().apply {
            put("id", "${index + 1}"); put("title", "Песня ${index + 1}")
            put("artists", "Исполнитель"); put("durationMs", 123000)
            put("urls", org.json.JSONArray().put("https://example.invalid/${index + 1}.mp3"))
        }) }
        files.resolve("uncensored_catalog_v2.json").writeText(json.toString())
        val catalog = UncensoredCatalog(context, OkHttpClient())
        assertEquals(1800, catalog.loadFromDisk())
        assertEquals(1800, catalog.allTracks().size)
        assertEquals(1800, catalog.searchLocal("исполнитель").size)
        assertEquals("1799", catalog.searchLocal("исполнитель 1799").single().id)
        assertEquals(123000L, catalog.enrich(Track("1799", "Song", "")).durationMs)
    }

    @Test fun oldCachesRecoverReferencesAndRetainAudio() = runBlocking {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        files.resolve("uncensored_catalog_v2.json").writeText("""[
            {"id":"12","title":"Song","artists":"Artist","urls":["https://example.invalid/audio.mp3"]}
        ]""".trimIndent())
        val catalog = UncensoredCatalog(context, OkHttpClient())
        catalog.loadFromDisk()
        val legacy = catalog.get("12")!!
        assertTrue(legacy.artistRefs.isEmpty())
        val remote = legacy.copy(artistRefs = listOf(ArtistRef(id = "7", name = "Artist")),
            albumRefs = listOf(AlbumRef(id = "55", title = "Record")))
        catalog.updateMetadata(listOf(remote))
        val reopened = UncensoredCatalog(context, OkHttpClient())
        reopened.loadFromDisk()
        assertEquals(remote.artistRefs, reopened.enrich(legacy).artistRefs)
        assertEquals(remote.albumRefs, reopened.get("12")!!.albumRefs)
        assertEquals(legacy.uncensoredUrls, reopened.get("12")!!.uncensoredUrls)

        val offline = OfflineStore(context, OkHttpClient())
        offline.trackFile("12").writeBytes(audio())
        files.resolve("offline_index.json").writeText("""[{"id":"12","title":"Song","artists":"Artist"}]""")
        assertTrue(offline.getDownloadedTracks().single().albumRefs.isEmpty())
        offline.updateReferences(remote)
        val restored = OfflineStore(context, OkHttpClient()).getDownloadedTracks().single()
        assertEquals(remote.artistRefs, restored.artistRefs)
        assertEquals(remote.albumRefs, restored.albumRefs)
        assertArrayEquals(audio(), offline.trackFile("12").readBytes())
    }

    @Test fun russianTrackCountHandlesTeensAndThousands() {
        val expected = mapOf(0 to "треков", 1 to "трек", 2 to "трека", 5 to "треков",
            11 to "треков", 12 to "треков", 14 to "треков", 21 to "трек", 24 to "трека",
            1011 to "треков", 1672 to "трека")
        expected.forEach { (number, word) -> assertEquals("$number $word", ru.bezkupyur.app.ui.trackCount(number)) }
    }

    @Test fun artistNavigationRejectsInvalidIdsAndDeduplicatesWithoutSplittingNames() {
        val artist = ArtistRef(id = "7", name = "Artist, with comma")
        val track = Track("12", "Song", "Artist, with comma", artistRefs = listOf(
            ArtistRef(id = "", name = "Missing"), ArtistRef(id = "null", name = "Null"),
            ArtistRef(id = "7/other", name = "Invalid"), artist, artist.copy(name = "Duplicate"),
            ArtistRef(source = "other", id = "8", name = "Unsupported"),
            ArtistRef(id = "8", name = "Guest")))
        assertEquals(listOf(artist, ArtistRef(id = "8", name = "Guest")), track.navigationArtists())
    }

    @Test fun trackMenuRecoversArtistsByOriginalIdAndCachesWithoutChangingPlayback() = runBlocking {
        SettingsStore(app).settings = AppSettings()
        AuthStore(app).token = "test-token"
        val vm = model()
        val track = Track("local", "Song", "Artist, Guest", originalYandexTrackId = "12")
        val before = vm.state.value
        server.enqueue(MockResponse().setBody("""{"result":[{"id":12,"title":"Song",
            "artists":[{"id":7,"name":"Artist"},{"id":8,"name":"Guest"},{"id":7,"name":"Artist"}]}]}"""))
        assertEquals(listOf("7", "8"), vm.resolveTrackArtists(track).map { it.id })
        val request = server.takeRequest(3, TimeUnit.SECONDS)!!
        assertEquals("/tracks", request.path)
        assertEquals("track-ids=12", request.body.readUtf8())
        assertEquals(listOf("7", "8"), vm.resolveTrackArtists(track).map { it.id })
        assertEquals(1, server.requestCount)
        assertEquals(before.currentTrack, vm.state.value.currentTrack)
        assertEquals(before.currentQueue, vm.state.value.currentQueue)
        assertEquals(before.positionMs, vm.state.value.positionMs)
        assertEquals(before.isPlaying, vm.state.value.isPlaying)
    }

    @Test fun missingArtistLookupCanRetryAndNeverUsesADifferentRecording() = runBlocking {
        SettingsStore(app).settings = AppSettings()
        AuthStore(app).token = "test-token"
        val vm = model()
        val track = Track("12", "Song", "Artist")
        server.enqueue(MockResponse().setResponseCode(500))
        assertTrue(vm.resolveTrackArtists(track).isEmpty())
        server.enqueue(MockResponse().setBody("""{"result":[{"id":13,"title":"Other",
            "artists":[{"id":9,"name":"Other artist"}]}]}"""))
        assertTrue(vm.resolveTrackArtists(track).isEmpty())
        server.enqueue(MockResponse().setBody("""{"result":[{"id":12,"title":"Song",
            "artists":[{"id":7,"name":"Artist"}]}]}"""))
        assertEquals("7", vm.resolveTrackArtists(track).single().id)
    }

    @Test fun missingArtistNavigationDoesNotRequestNetworkOfflineOrWithoutAccount() = runBlocking {
        SettingsStore(app).settings = AppSettings()
        val vm = model()
        val track = Track("12", "Song", "Artist")
        assertTrue(vm.resolveTrackArtists(track).isEmpty())
        AuthStore(app).token = "test-token"
        vm.updateSettings(AppSettings(offlineMode = true))
        assertTrue(vm.resolveTrackArtists(track).isEmpty())
        assertEquals(0, server.requestCount)
        val artist = ArtistRef(id = "7", name = "Artist")
        assertEquals(listOf(artist), vm.resolveTrackArtists(track.copy(artistRefs = listOf(artist))))
    }

    @Test fun referenceRecoveryMatchesRecordingAndPreservesExistingIds() {
        val original = Track("local", "Song", "Artist", originalYandexTrackId = "12",
            artistRefs = listOf(ArtistRef(id = "7", name = "Artist")))
        val remote = Track("12", "Song", "Artist, Guest",
            artistRefs = listOf(ArtistRef(id = "8", name = "Guest")),
            albumRefs = listOf(AlbumRef(id = "55", title = "Record")))
        val restored = original.withReferencesFrom(remote)
        assertEquals(original.artistRefs + remote.artistRefs, restored.artistRefs)
        assertEquals(remote.albumRefs, restored.albumRefs)
        assertEquals(original, original.withReferencesFrom(remote.copy(id = "13")))
        val replaced = WaveRotor.preserveOriginal(original, remote.copy(id = "replacement"))
        assertEquals("12", replaced.originalYandexTrackId)
        assertEquals(original.artistRefs, replaced.artistRefs)
    }

    @Test fun mediaItemsPreserveQueueMetadataAndRadioIdentity() {
        val original = Track("77", "Title", "Artist", 123000, "https://example.invalid/cover.jpg",
            isUncensored = true, uncensoredUrls = listOf("https://example.invalid/audio.mp3"),
            originalYandexTrackId = "99", rotorBatchId = "batch",
            artistRefs = listOf(ArtistRef(id = "7", name = "Artist"), ArtistRef(id = "8", name = "Guest")),
            albumRefs = listOf(AlbumRef(id = "55", title = "Record")))
        val item = original.toMediaItem(wave = true)
        assertEquals(original, item.toTrack())
        assertEquals("bezkupyur", item.localConfiguration?.uri?.scheme)
        assertTrue(item.mediaMetadata.extras!!.getBoolean(ru.bezkupyur.app.player.WAVE_QUEUE))
    }

    @Test fun measuredDurationsSurviveRecreationAndIgnoreUnknownValues() {
        val cache = DurationCache(app)
        cache.put("duration-test", 175123)
        cache.put("duration-test", -9223372036854775807L)
        assertEquals(175123L, DurationCache(app).enrich(Track("duration-test", "", "")).durationMs)
    }

    @Test fun unauthorizedApiIsDifferentFromTemporaryServerFailure() = runBlocking {
        val api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
        assertTrue(runCatching { api.getAccountStatus("test-token") }.exceptionOrNull() is AuthenticationExpiredException)
        server.enqueue(MockResponse().setResponseCode(503).setBody("{}"))
        assertFalse(runCatching { api.getAccountStatus("test-token") }.exceptionOrNull() is AuthenticationExpiredException)
    }

    @Test fun cancellationClosesRequestWhileResponseBodyIsPending() = runBlocking {
        val cancelled = java.util.concurrent.CountDownLatch(1)
        val client = OkHttpClient.Builder().eventListener(object : okhttp3.EventListener() {
            override fun canceled(call: okhttp3.Call) { cancelled.countDown() }
        }).build()
        val api = YandexMusicApi(client, server.url("/").toString().trimEnd('/'))
        server.enqueue(MockResponse().setBody(result("1", "Late")).setBodyDelay(5, TimeUnit.SECONDS))
        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { api.searchTracks("test-token", "query") }
        assertNotNull(server.takeRequest(2, TimeUnit.SECONDS))
        delay(100)
        job.cancel()
        withTimeout(1000) { job.join() }
        assertTrue(cancelled.await(1, TimeUnit.SECONDS))
    }

    @Test fun albumMetadataCannotBecomeTrackTitleOrDuration() {
        val parsed = HashMap<String, UncensoredCatalog.MutableTrackEntry>()
        UncensoredCatalog(app, OkHttpClient()).parseV2(org.json.JSONObject("""{
          "sources":[{"albums":{"1":{"title":"Album", "durationMs":9999999,
            "coverUri":"avatars.yandex.net/%%", "volumes":[[{"id":12}]]}}}]
        }"""), parsed)
        assertEquals("", parsed["12"]!!.title)
        assertEquals(0L, parsed["12"]!!.durationMs)
        assertEquals("https://avatars.yandex.net/1000x1000", parsed["12"]!!.coverUrl)
    }

    @Test fun cancellingOfflineDownloadLeavesNoPartialFileOrIndexEntry() = runBlocking {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        val store = OfflineStore(context, OkHttpClient())
        server.enqueue(MockResponse().setBody(Buffer().write(audio())).throttleBody(32, 1, TimeUnit.SECONDS))
        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            store.downloadTrack(Track("cancel-test", "Cancelled", ""), server.url("/slow").toString())
        }
        assertNotNull(server.takeRequest(3, TimeUnit.SECONDS))
        delay(100)
        job.cancel()
        withTimeout(1500) { job.join() }
        assertFalse(store.isDownloaded("cancel-test"))
        assertTrue(store.getDownloadedTracks().isEmpty())
        assertFalse(files.resolve("offline_tracks").listFiles()!!.any { it.extension == "part" })
    }

    @Test fun metadataHydrationPersistsWithoutChangingAudioSources() = runBlocking {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        files.resolve("uncensored_catalog_v2.json").writeText("""[
          {"id":"17","title":"Трек 17","artists":"","urls":["https://example.invalid/17.mp3"]}
        ]""")
        val catalog = UncensoredCatalog(context, OkHttpClient())
        catalog.loadFromDisk()
        catalog.updateMetadata(listOf(Track("17", "Song", "Artist", 178000, "https://example.invalid/cover.jpg")))
        val restored = UncensoredCatalog(context, OkHttpClient())
        assertEquals(1, restored.loadFromDisk())
        val track = restored.allTracks().single()
        assertEquals("Song", track.title)
        assertEquals(178000L, track.durationMs)
        assertEquals(listOf("https://example.invalid/17.mp3"), track.uncensoredUrls)
        assertTrue(track.isUncensored)
        assertEquals("17", restored.searchLocal("artist song").single().id)
    }

    @Test fun interruptedCatalogWriteRecoversAtomicBackup() {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        files.resolve("uncensored_catalog_v2.json.bak").writeText("""[
          {"id":"17","title":"Recovered","urls":["https://example.invalid/17.mp3"]}
        ]""")
        val catalog = UncensoredCatalog(context, OkHttpClient())
        assertEquals(1, catalog.loadFromDisk())
        assertEquals("Recovered", catalog.allTracks().single().title)
    }

    @Test fun committedAudioWithoutIndexCanBeRecoveredWithoutNetwork() = runBlocking {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        val store = OfflineStore(context, OkHttpClient())
        store.trackFile("orphan").writeBytes(audio())
        assertTrue(store.getDownloadedTracks().isEmpty())
        store.downloadTrack(Track("orphan", "Recovered audio", "Artist"))
        assertEquals(0, server.requestCount)
        assertEquals("orphan", OfflineStore(context, OkHttpClient()).getDownloadedTracks().single().id)
    }

    @Test fun audioProbeSkipsHtmlSuccessAndUsesNextSource() = runBlocking {
        server.enqueue(MockResponse().setBody("<html>Rate limited</html>"))
        server.enqueue(MockResponse().setBody(Buffer().write(audio())))
        val catalog = UncensoredCatalog(app, OkHttpClient())
        val good = server.url("/good").toString()
        assertEquals(good, catalog.findWorkingAudioUrl(listOf(server.url("/html").toString(), good)))
        assertEquals(2, server.requestCount)
        assertEquals("bytes=0-1023", server.takeRequest().getHeader("Range"))
    }

    @Test fun resolvedAudioCacheIsBoundedExpiresAndSeparatesAccounts() {
        var now = 0L
        val cache = ru.bezkupyur.app.player.AudioUriCache { now }
        val uri = android.net.Uri.parse("https://example.invalid/signed.mp3")
        cache.put("1", "account-a", uri)
        assertEquals(uri, cache.get("1", "account-a"))
        assertNull(cache.get("1", "account-b"))
        assertNull(cache.get("1", null))
        now = 300001
        assertNull(cache.get("1", "account-a"))
        cache.put("1", "account-a", uri)
        cache.remove("1")
        assertNull(cache.get("1", "account-a"))
        repeat(40) { cache.put("$it", "account-a", uri) }
        assertNull(cache.get("0", "account-a"))
        assertEquals(uri, cache.get("39", "account-a"))
    }

    @Test fun audioProbeAcceptsM4aOggFlacAndRejectsHtml() {
        val catalog = UncensoredCatalog(app, OkHttpClient())
        assertTrue(catalog.isLikelyAudioHeader(byteArrayOf(0, 0, 0, 24, 0x66, 0x74, 0x79, 0x70, 0x4d, 0x34, 0x41, 0x20), null))
        assertTrue(catalog.isLikelyAudioHeader("OggS\u0000".toByteArray(), null))
        assertTrue(catalog.isLikelyAudioHeader("fLaC\u0000".toByteArray(), null))
        assertTrue(catalog.isLikelyAudioHeader(byteArrayOf(0, 0, 0, 1), "audio/mpeg"))
        assertFalse(catalog.isLikelyAudioHeader("<!doctype html>".toByteArray(), "text/html"))
        assertFalse(catalog.isLikelyAudioHeader("{\"error\":true}".toByteArray(), "application/json"))
    }

    @Test fun mergeKnownMetadataMakesPlaceholderCatalogTrackSearchable() = runBlocking {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        val catalog = UncensoredCatalog(context, OkHttpClient())
        val initial = mapOf("12345" to Track("12345", "Трек 12345", "", isUncensored = true, uncensoredUrls = listOf("https://example.invalid/12345.mp3"), sourceTag = "Без купюр"))
        val publish = UncensoredCatalog::class.java.getDeclaredMethod("publish", Map::class.java).apply { isAccessible = true }
        publish.invoke(catalog, initial)
        assertTrue(catalog.searchLocal("Моя песня").isEmpty())
        assertTrue(catalog.mergeKnownMetadata(listOf(Track("12345", "Моя песня", "Исполнитель", durationMs = 180_000))))
        val found = catalog.searchLocal("Моя песня")
        assertEquals(1, found.size)
        assertEquals("Исполнитель", found.single().artists)
    }

    @Test fun lastPlaybackStorePersistsQueueWindowAndClears() {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) {
            override fun getFilesDir() = files
            override fun getApplicationContext() = this
        }
        val store = LastPlaybackStore(context)
        assertNull(store.load())
        val queue = (1..120).map {
            Track(
                id = it.toString(),
                title = "Track $it",
                artists = "Artist $it",
                durationMs = it * 1000L,
                originalYandexTrackId = (1000 + it).toString(),
                artistRefs = listOf(ArtistRef(id = it.toString(), name = "Artist $it"))
            )
        }
        store.save(queue, currentIndex = 80, positionMs = 45_000L, source = "Альбом", isWaveQueue = true)
        val restored = store.load()!!
        assertEquals(100, restored.queue.size)
        assertEquals("81", restored.currentTrack?.id)
        assertEquals(45_000L, restored.positionMs)
        assertEquals("Альбом", restored.source)
        assertTrue(restored.isWaveQueue)
        assertEquals("81", restored.currentTrack?.artistRefs?.single()?.id)
        store.clear()
        assertNull(store.load())
    }

    @Test fun logoutClearsCurrentTrackQueueAndLastPlayback() = runBlocking {
        val store = LastPlaybackStore(app)
        val track = Track("42", "Last Song", "Artist")
        store.save(listOf(track), 0, 12_000L, source = "Моя волна", isWaveQueue = true)
        val vm = model()
        vm.playQueue(listOf(track), 0, source = "Моя волна")
        assertEquals("42", vm.state.value.currentTrack?.id)
        vm.logout()
        assertNull(vm.state.value.currentTrack)
        assertTrue(vm.state.value.currentQueue.isEmpty())
        assertTrue(vm.state.value.historyTracks.isEmpty())
        assertNull(store.load())
    }

    @Test fun waveFeedbackSanitizesNonFiniteSeconds() {
        val nanJson = org.json.JSONObject(WaveRotor.feedback("skip", "123", Double.NaN, 100L))
        assertEquals(0.0, nanJson.getDouble("totalPlayedSeconds"), 0.0001)
        val infJson = org.json.JSONObject(WaveRotor.feedback("trackFinished", "123", Double.POSITIVE_INFINITY, 100L))
        assertEquals(0.0, infJson.getDouble("totalPlayedSeconds"), 0.0001)
    }

    @Test fun jsonNullFieldsDoNotBecomeLiteralNull() = runBlocking {
        val api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
        server.enqueue(MockResponse().setBody("""{"result":{"batchId":null,"sequence":[{"track":{
            "id":"12","title":"Song","version":null,"coverUri":null,"artists":[{"id":7,"name":null}]
        }}]}}"""))
        val batch = api.getWave("token", "user:onyourwave")
        assertNull(batch.batchId)
        val track = batch.tracks.single()
        assertEquals("Song", track.title)
        assertNull(track.coverUrl)
        assertEquals("Неизвестный исполнитель", track.artists)
        assertTrue(track.artistRefs.isEmpty())
    }

    @Test fun offlineStoreAcceptsFlacAndM4aHeaders() = runBlocking {
        val store = store()
        val flac = ByteArray(2048).also { "fLaC".toByteArray().copyInto(it) }
        val m4a = ByteArray(2048).also {
            byteArrayOf(0, 0, 0, 24, 0x66, 0x74, 0x79, 0x70, 0x4d, 0x34, 0x41, 0x20).copyInto(it)
        }
        server.enqueue(MockResponse().setHeader("Content-Type", "audio/flac").setBody(Buffer().write(flac)))
        server.enqueue(MockResponse().setHeader("Content-Type", "audio/mp4").setBody(Buffer().write(m4a)))
        store.downloadTrack(Track("flac1", "FLAC", "Artist"), server.url("/a.flac").toString())
        store.downloadTrack(Track("m4a1", "M4A", "Artist"), server.url("/a.m4a").toString())
        assertTrue(store.isDownloaded("flac1"))
        assertTrue(store.isDownloaded("m4a1"))
    }

}
