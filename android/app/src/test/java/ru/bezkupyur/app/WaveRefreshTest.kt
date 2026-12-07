package ru.bezkupyur.app

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
import ru.bezkupyur.app.data.WaveSettings
import java.util.Collections
import ru.bezkupyur.app.data.YandexMusicApi
import ru.bezkupyur.app.player.toMediaItem
import ru.bezkupyur.app.ui.PlayerViewModel
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class WaveRefreshTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = ViewModelStore()
    private lateinit var server: MockWebServer
    private lateinit var player: ExoPlayer
    private lateinit var vm: PlayerViewModel
    private lateinit var auth: AuthStore
    @Volatile private var response = MockResponse()
    private val requests = AtomicInteger()
    private val settingsRequests = Collections.synchronizedList(mutableListOf<String>())
    @Volatile private var settingsResponse = MockResponse().setBody("""{"result":true}""")
    @Volatile private var anchor: String? = null

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        val app: Application = RuntimeEnvironment.getApplication()
        SettingsStore(app).settings = AppSettings()
        auth = AuthStore(app).apply { clear() }
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.requestUrl!!.encodedPath.endsWith("/settings2")) {
                    val reply = settingsResponse
                    settingsRequests.add(request.body.readUtf8())
                    return reply
                }
                if (request.requestUrl!!.encodedPath.endsWith("/tracks") && request.method == "GET") {
                    anchor = request.requestUrl!!.queryParameter("queue")
                    requests.incrementAndGet()
                    return response
                }
                return MockResponse().setBody("""{"result":[]}""")
            }
        }
        server.start()
        player = ExoPlayer.Builder(app).build()
        vm = PlayerViewModel(app, YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/')), false)
        models.put("wave", vm)
        vm.attachPlayer(player)
        player.setMediaItems((1..5).map { track(it.toString()).toMediaItem(true) }, 1, 12_000)
        pump()
        auth.token = "test-token"
    }

    @After fun tearDown() {
        models.clear()
        pump()
        player.release()
        auth.clear()
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun track(id: String) = Track(id, "Track $id", "Artist", durationMs = 60_000,
        artistRefs = listOf(ArtistRef(id = "7", name = "Artist")),
        albumRefs = listOf(AlbumRef(id = "8", title = "Album")))

    private fun batch(vararg ids: Int) = MockResponse().setBody("""{"result":{"batchId":"new","sequence":[${
        ids.joinToString(",") { """{"track":{"id":$it,"title":"Track $it","durationMs":60000,
            "artists":[{"id":7,"name":"Artist"}],"albums":[{"id":8,"title":"Album"}]}}""" }
    }]}}""")

    private fun pump() {
        dispatcher.scheduler.runCurrent()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun refresh() {
        vm.refreshWave()
        pump()
    }

    private fun awaitRefresh() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (vm.state.value.isLoadingWave && System.nanoTime() < deadline) {
            Thread.sleep(10)
            pump()
        }
        assertFalse("Wave request did not complete", vm.state.value.isLoadingWave)
    }

    private fun assertQueue(vararg ids: String) {
        assertEquals(ids.toList(), vm.state.value.waveTracks.map { it.id })
        assertEquals(ids.toList(), vm.state.value.currentQueue.map { it.id })
        assertEquals(ids.toList(), (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId })
        assertEquals(player.currentMediaItemIndex, vm.state.value.currentIndex)
        assertEquals(player.currentMediaItem?.mediaId, vm.state.value.currentTrack?.id)
    }

    @Test fun refreshReplacesFutureTracksAndPreservesCurrentPositionAndPlaybackIntent() {
        response = batch(2, 6, 6, 7).setBodyDelay(100, TimeUnit.MILLISECONDS)
        player.playWhenReady = true
        refresh()
        assertTrue(vm.state.value.isLoadingWave)
        vm.refreshWave() // Repeated taps cannot start a second request.
        awaitRefresh()
        assertQueue("1", "2", "6", "7")
        assertEquals("2", anchor)
        assertEquals(1, requests.get())
        assertEquals(12_000L, player.currentPosition)
        assertTrue(player.playWhenReady)
        assertNull(vm.state.value.waveError)
        assertEquals("new", vm.state.value.waveStation.batchId)
    }

    @Test fun refreshUsesCurrentQueueWhenPlaybackAdvancesDuringRequest() {
        response = batch(3, 6, 7).setBodyDelay(150, TimeUnit.MILLISECONDS)
        refresh()
        player.seekTo(2, 24_000)
        pump()
        awaitRefresh()
        assertQueue("1", "2", "3", "6", "7")
        assertEquals(24_000L, player.currentPosition)
        assertFalse(player.playWhenReady)
    }

    @Test fun failureAndEmptyBatchKeepQueueAndAllowRetry() {
        listOf(MockResponse().setResponseCode(500), batch(), batch(1, 2)).forEach { failed ->
            response = failed
            refresh()
            awaitRefresh()
            assertQueue("1", "2", "3", "4", "5")
            assertNotNull(vm.state.value.waveError)
            assertEquals(12_000L, player.currentPosition)
            assertFalse(player.playWhenReady)
        }
        response = batch(6, 7)
        refresh()
        assertNull(vm.state.value.waveError)
        awaitRefresh()
        assertQueue("1", "2", "6", "7")
        assertNull(vm.state.value.waveError)
    }

    @Test fun refreshWhileAnotherQueuePlaysOnlyUpdatesWaveSelection() {
        auth.clear()
        player.setMediaItems(listOf(track("10").toMediaItem(false)), 0, 34_000)
        pump()
        auth.token = "test-token"
        response = batch(6, 7)
        refresh()
        awaitRefresh()
        assertEquals(listOf("6", "7"), vm.state.value.waveTracks.map { it.id })
        assertEquals(listOf("10"), vm.state.value.currentQueue.map { it.id })
        assertEquals(34_000L, player.currentPosition)
        assertFalse(player.playWhenReady)
    }

    @Test fun appendStillKeepsExistingFutureTracks() {
        response = batch(5, 6, 7)
        vm.loadWave(append = true)
        pump()
        awaitRefresh()
        assertQueue("1", "2", "3", "4", "5", "6", "7")
        assertEquals("5", anchor)
        assertEquals(12_000L, player.currentPosition)
        assertFalse(player.playWhenReady)
    }

    @Test fun switchingAwayFromWaveDuringRefreshPreservesNewQueue() {
        response = batch(6, 7).setBodyDelay(150, TimeUnit.MILLISECONDS)
        refresh()
        player.setMediaItems(listOf(track("10").toMediaItem(false)), 0, 34_000)
        player.playWhenReady = true
        pump()
        awaitRefresh()

        assertEquals(listOf("6", "7"), vm.state.value.waveTracks.map { it.id })
        assertEquals(listOf("10"), vm.state.value.currentQueue.map { it.id })
        assertEquals(1, player.mediaItemCount)
        assertEquals("10", player.currentMediaItem?.mediaId)
        assertEquals("10", vm.state.value.currentTrack?.id)
        assertEquals(34_000L, player.currentPosition)
        assertTrue(player.playWhenReady)
        assertFalse(vm.state.value.isWaveQueue)
        assertNull(vm.state.value.waveError)
    }

    @Test fun seekingBackwardDuringRefreshPreservesLiveTrackAndPosition() {
        response = batch(6, 7).setBodyDelay(150, TimeUnit.MILLISECONDS)
        refresh()
        player.seekTo(0, 8_000)
        pump()
        awaitRefresh()

        assertQueue("1", "6", "7")
        assertEquals(8_000L, player.currentPosition)
        assertFalse(player.playWhenReady)
        assertNull(vm.state.value.waveError)
    }

    @Test fun expiredSessionKeepsQueueAndPromptsForLogin() {
        response = MockResponse().setResponseCode(401)
        refresh()
        awaitRefresh()
        assertQueue("1", "2", "3", "4", "5")
        assertNotNull(vm.state.value.waveError)
        assertTrue(vm.state.value.showAuthDialog)
    }

    @Test fun moodChangeUpdatesFutureQueueWithoutInterruptingPlaybackOrPause() {
        listOf(true, false).forEachIndexed { index, playing ->
            response = batch(6 + index * 2, 7 + index * 2)
            player.playWhenReady = playing
            val settings = WaveSettings("discover", if (playing) "active" else "calm", "russian")
            vm.updateWaveSettings(settings)
            pump()
            awaitRefresh()
            assertQueue("1", "2", (6 + index * 2).toString(), (7 + index * 2).toString())
            assertEquals(12_000L, player.currentPosition)
            assertEquals(playing, player.playWhenReady)
            assertEquals(settings, vm.state.value.waveStation.settings)
            assertTrue(settingsRequests.last().contains("\"moodEnergy\":\"${settings.moodEnergy}\""))
            assertTrue(settingsRequests.last().contains("\"diversity\":\"discover\""))
            assertTrue(settingsRequests.last().contains("\"language\":\"russian\""))
            assertNull(vm.state.value.pendingWaveSettings)
        }
    }

    @Test fun failedSettingsPostKeepsSelectionAndQueueAndAllowsRetry() {
        settingsResponse = MockResponse().setResponseCode(500)
        val settings = WaveSettings(moodEnergy = "calm")
        vm.updateWaveSettings(settings)
        pump()
        awaitRefresh()
        assertEquals(WaveSettings(), vm.state.value.waveStation.settings)
        assertNull(vm.state.value.pendingWaveSettings)
        assertNotNull(vm.state.value.waveError)
        assertQueue("1", "2", "3", "4", "5")
        assertEquals(0, requests.get())
        settingsResponse = MockResponse().setBody("""{"result":true}""")
        response = batch(6, 7)
        vm.updateWaveSettings(settings)
        pump()
        awaitRefresh()
        assertEquals(settings, vm.state.value.waveStation.settings)
        assertQueue("1", "2", "6", "7")
    }

    @Test fun successfulSettingsPostWithFailedBatchKeepsAppliedMoodAndOldQueue() {
        response = MockResponse().setResponseCode(500)
        val settings = WaveSettings(moodEnergy = "active")
        vm.updateWaveSettings(settings)
        pump()
        awaitRefresh()
        assertEquals(settings, vm.state.value.waveStation.settings)
        assertNotNull(vm.state.value.waveError)
        assertQueue("1", "2", "3", "4", "5")
        response = batch(6, 7)
        refresh()
        awaitRefresh()
        assertEquals(settings, vm.state.value.waveStation.settings)
        assertNull(vm.state.value.waveError)
        assertQueue("1", "2", "6", "7")
    }

    @Test fun rapidMoodChangesFinishPostsInOrderAndOnlyApplyLatestBatch() {
        settingsResponse = MockResponse().setBody("""{"result":true}""").setBodyDelay(150, TimeUnit.MILLISECONDS)
        response = batch(6, 7)
        vm.updateWaveSettings(WaveSettings(moodEnergy = "active"))
        pump()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (settingsRequests.isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(10)
            pump()
        }
        assertEquals(1, settingsRequests.size)
        // Returning to the original mood must still overwrite the in-flight POST.
        vm.updateWaveSettings(WaveSettings())
        vm.updateWaveSettings(WaveSettings()) // Duplicate pending choice is ignored.
        pump()
        assertEquals(WaveSettings(), vm.state.value.pendingWaveSettings)
        awaitRefresh()
        assertEquals(2, settingsRequests.size)
        assertTrue(settingsRequests.last().contains("\"moodEnergy\":\"all\""))
        assertEquals(1, requests.get())
        assertEquals(WaveSettings(), vm.state.value.waveStation.settings)
        assertNull(vm.state.value.pendingWaveSettings)
        assertQueue("1", "2", "6", "7")
    }

    @Test fun failedLatestChoiceShowsPreviouslyAcknowledgedMood() {
        settingsResponse = MockResponse().setBody("""{"result":true}""").setBodyDelay(150, TimeUnit.MILLISECONDS)
        val active = WaveSettings(moodEnergy = "active")
        vm.updateWaveSettings(active)
        pump()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (settingsRequests.isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(10)
            pump()
        }
        assertEquals(1, settingsRequests.size)
        settingsResponse = MockResponse().setResponseCode(500)
        vm.updateWaveSettings(WaveSettings(moodEnergy = "calm"))
        pump()
        awaitRefresh()
        assertEquals(active, vm.state.value.waveStation.settings)
        assertNull(vm.state.value.pendingWaveSettings)
        assertNotNull(vm.state.value.waveError)
        assertQueue("1", "2", "3", "4", "5")
        assertEquals(0, requests.get())
    }

    @Test fun moodChangeWhileAnotherQueuePlaysDoesNotReplaceIt() {
        player.setMediaItems(listOf(track("10").toMediaItem(false)), 0, 34_000)
        pump()
        response = batch(6, 7)
        vm.updateWaveSettings(WaveSettings(moodEnergy = "calm"))
        pump()
        awaitRefresh()
        assertEquals(listOf("6", "7"), vm.state.value.waveTracks.map { it.id })
        assertEquals("10", player.currentMediaItem?.mediaId)
        assertEquals(34_000L, player.currentPosition)
        assertFalse(player.playWhenReady)
    }

    @Test fun offlineAndMissingTokenDoNotChangeMoodOrSendRequests() {
        auth.clear()
        vm.updateWaveSettings(WaveSettings(moodEnergy = "active"))
        pump()
        assertEquals(WaveSettings(), vm.state.value.waveStation.settings)
        auth.token = "test-token"
        vm.updateSettings(vm.state.value.settings.copy(offlineMode = true))
        vm.updateWaveSettings(WaveSettings(moodEnergy = "calm"))
        pump()
        assertEquals(WaveSettings(), vm.state.value.waveStation.settings)
        assertNull(vm.state.value.pendingWaveSettings)
        assertTrue(settingsRequests.isEmpty())
        assertEquals(0, requests.get())
    }

    @Test fun cancellingForOfflineModeClearsLoadingAndIgnoresLateResponse() {
        response = batch(6, 7).setBodyDelay(150, TimeUnit.MILLISECONDS)
        refresh()
        vm.updateSettings(vm.state.value.settings.copy(offlineMode = true))
        assertFalse("Offline mode must clear loading before cancellation completes", vm.state.value.isLoadingWave)
        pump()
        assertFalse(vm.state.value.isLoadingWave)
        assertEquals(listOf("1", "2", "3", "4", "5"), vm.state.value.waveTracks.map { it.id })
        assertNull(vm.state.value.waveError)
        vm.refreshWave()
        assertNotNull(vm.state.value.waveError)
    }
}
