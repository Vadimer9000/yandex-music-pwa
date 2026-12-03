package ru.bezkupyur.app

import android.app.Application
import android.content.ContextWrapper
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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

    private fun store(): OfflineStore {
        val files = temp.newFolder()
        val context = object : ContextWrapper(app) { override fun getFilesDir() = files }
        return OfflineStore(context, OkHttpClient())
    }

    private fun audio() = ByteArray(4096).also { it[0] = 73; it[1] = 68; it[2] = 51 }
    private fun result(id: String, title: String) = """{"result":{"tracks":{"results":[{"id":"$id","title":"$title","artists":[]}]}}}"""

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
        first.downloadTrack(Track("12", "Title", "Artist"), server.url("/audio").toString())
        val restored = OfflineStore(context, OkHttpClient())
        assertEquals("12", restored.getDownloadedTracks().single().id)
        assertTrue(restored.isDownloaded("12"))
        assertFalse(files.resolve("offline_tracks").listFiles()!!.any { it.extension == "part" })
        restored.deleteTrack("12")
        assertTrue(first.getDownloadedTracks().isEmpty())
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
        assertEquals("https://avatars.yandex.net/400x400", parsed["13"]!!.coverUrl)
        assertEquals("https://raw.githubusercontent.com/example/music/main/99", parsed["14"]!!.urls.single())
    }

    @Test fun metadataWithoutStorageDoesNotInventAnAudioUrl() {
        val catalog = UncensoredCatalog(app, OkHttpClient())
        val parsed = HashMap<String, UncensoredCatalog.MutableTrackEntry>()
        catalog.parseV2(org.json.JSONObject("""{"sources":[{"tracks":{"12":{"title":"Metadata only"}}}]}"""), parsed)
        assertTrue(parsed.values.all { it.urls.isEmpty() })
    }

}
