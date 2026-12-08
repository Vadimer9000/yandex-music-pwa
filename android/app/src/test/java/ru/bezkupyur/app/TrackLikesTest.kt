package ru.bezkupyur.app

import android.app.Application
import android.os.Looper
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModelStore
import androidx.media3.common.ThumbRating
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import ru.bezkupyur.app.data.AlbumRef
import ru.bezkupyur.app.data.AppSettings
import ru.bezkupyur.app.data.ArtistRef
import ru.bezkupyur.app.data.AuthStore
import ru.bezkupyur.app.data.SettingsStore
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.TrackLikes
import ru.bezkupyur.app.data.YandexMusicApi
import ru.bezkupyur.app.player.toMediaItem
import ru.bezkupyur.app.player.toTrack
import ru.bezkupyur.app.ui.PlayerViewModel

@OptIn(UnstableApi::class)
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TrackLikesTest {
    private lateinit var app: Application
    private lateinit var auth: AuthStore
    private lateinit var likes: TrackLikes
    private lateinit var api: YandexMusicApi
    private val server = MockWebServer()
    private val track = Track("local-1", "Track", "Artist", originalYandexTrackId = "123")

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        app = RuntimeEnvironment.getApplication()
        auth = AuthStore(app)
        auth.clear()
        auth.token = "test-token"
        auth.uid = "42"
        SettingsStore(app).settings = AppSettings()
        app.getSharedPreferences("bezkupyur_track_likes", 0).edit().clear()
            .putStringSet("ids:42", emptySet()).commit()
        likes = TrackLikes.get(app)
        server.start()
        api = YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/'))
    }

    @After fun tearDown() {
        auth.clear()
        shadowOf(Looper.getMainLooper()).idle()
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun ok() = MockResponse().setBody("{\"result\":true}")
    private fun request() = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS))

    private fun holdFirstResponse(response: MockResponse): CountDownLatch {
        val gate = CountDownLatch(1)
        val first = AtomicBoolean(true)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (!first.getAndSet(false)) return ok()
                if (!gate.await(10, TimeUnit.SECONDS)) return MockResponse().setResponseCode(504)
                return response
            }
        }
        return gate
    }

    @Test fun systemMutationUpdatesUiAcrossTrackChangesAndUiCanUnlike() = runBlocking {
        val uiTrack = Track("123", "Track", "Artist",
            artistRefs = listOf(ArtistRef(id = "1", name = "Artist")),
            albumRefs = listOf(AlbumRef(id = "2", title = "Album")))
        val player = ExoPlayer.Builder(app).build()
        val models = ViewModelStore()
        val vm = PlayerViewModel(app, api, autoStart = false)
        models.put("likes", vm)
        try {
            player.setMediaItems(listOf(uiTrack.toMediaItem(), uiTrack.copy(id = "456", title = "Next").toMediaItem()))
            vm.attachPlayer(player)
            val gate = holdFirstResponse(ok())
            val pending = async(start = CoroutineStart.UNDISPATCHED) { likes.toggle(uiTrack, api) }
            val add = request()
            assertEquals("/users/42/likes/tracks/add-multiple", add.path)
            assertEquals("track-ids=123", add.body.readUtf8())
            assertEquals(setOf("123"), likes.state.value.pending)
            assertNull(likes.toggle(uiTrack, api))
            player.seekToNextMediaItem()
            gate.countDown()
            assertEquals(true, pending.await())
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("456", vm.state.value.currentTrack?.id)
            assertFalse(vm.state.value.currentTrack!!.isLiked)
            assertTrue(vm.state.value.currentQueue.first().isLiked)
            assertEquals(listOf("123"), vm.state.value.likedTracks.map { it.id })
            assertEquals(setOf("123"), likes.state.value.ids)

            vm.toggleLike(uiTrack)
            val remove = request()
            assertEquals("/users/42/likes/tracks/remove", remove.path)
            assertEquals("track-ids=123", remove.body.readUtf8())
            withTimeout(5_000) { likes.state.first { it.pending.isEmpty() } }
            assertFalse(likes.isLiked(track))
            assertEquals(2, server.requestCount)
        } finally {
            models.clear()
            player.release()
        }
    }

    @Test fun refreshReturnsLibraryOrderInsteadOfCachedSetOrder() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"result":{"library":{"tracks":[{"id":"30"},{"id":"10"},{"id":"20"}]}}}"""))
        assertEquals(listOf("30", "10", "20"), likes.refresh(api))
        server.enqueue(MockResponse().setBody("""{"result":{"library":{"tracks":[{"id":"20"},{"id":"30"},{"id":"10"}]}}}"""))
        assertEquals(listOf("20", "30", "10"), likes.refresh(api))
    }

    @Test fun failureKeepsConfirmedStateAndAllowsRetry() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("{}"))
        try {
            likes.toggle(track, api)
            fail("Expected HTTP failure")
        } catch (_: IllegalStateException) { }
        assertFalse(likes.isLiked(track))
        assertTrue(likes.state.value.pending.isEmpty())
        server.enqueue(ok())
        assertEquals(true, likes.toggle(track, api))
        assertTrue(likes.isLiked(track))
        request() // Failed request.
        assertEquals("track-ids=123", request().body.readUtf8())
    }

    @Test fun lateLibraryResponseCannotUndoSuccessfulLike() = runBlocking {
        val gate = holdFirstResponse(MockResponse().setBody("{\"result\":{\"library\":{\"tracks\":[]}}}"))
        val refresh = async(start = CoroutineStart.UNDISPATCHED) { likes.refresh(api) }
        request()
        assertEquals(true, likes.toggle(track, api))
        gate.countDown()
        refresh.await()
        assertTrue(likes.isLiked(track))
    }

    @Test fun accountSwitchDiscardsInflightResponse() = runBlocking {
        val gate = holdFirstResponse(ok())
        val pending = async(start = CoroutineStart.UNDISPATCHED) { likes.toggle(track, api) }
        request()
        auth.uid = "84"
        auth.token = "other-token"
        shadowOf(Looper.getMainLooper()).idle()
        gate.countDown()
        assertNull(pending.await())
        assertTrue(likes.state.value.ids.isEmpty())
        assertFalse(likes.state.value.ready)
        assertTrue(likes.state.value.pending.isEmpty())
        assertFalse(likes.canChange(track))
    }

    @Test fun offlineGuestAndUnsupportedIdsCannotMutate() = runBlocking {
        assertFalse(likes.canChange(track.copy(originalYandexTrackId = null)))
        SettingsStore(app).settings = AppSettings(offlineMode = true)
        assertNull(likes.toggle(track, api))
        SettingsStore(app).settings = AppSettings()
        auth.clear()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(likes.toggle(track, api))
        assertEquals(0, server.requestCount)
    }

    @Test fun ratingRoundTripPreservesLikeAndOriginalId() {
        val item = track.copy(isLiked = true).toMediaItem(wave = true)
        assertTrue((item.mediaMetadata.userRating as ThumbRating).isThumbsUp)
        assertTrue(item.toTrack().isLiked)
        assertEquals("123", item.toTrack().originalYandexTrackId)
    }
}
