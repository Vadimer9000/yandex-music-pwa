package ru.bezkupyur.app

import android.app.Application
import android.os.Looper
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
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
import ru.bezkupyur.app.data.AppSettings
import ru.bezkupyur.app.data.AuthStore
import ru.bezkupyur.app.data.SettingsStore
import ru.bezkupyur.app.data.YandexMusicApi
import ru.bezkupyur.app.ui.PlayerViewModel
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TrackLinkOpeningTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = ViewModelStore()
    private lateinit var server: MockWebServer
    private lateinit var vm: PlayerViewModel
    private lateinit var auth: AuthStore

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        val app: Application = RuntimeEnvironment.getApplication()
        SettingsStore(app).settings = AppSettings()
        auth = AuthStore(app).apply { clear(); token = "token" }
        server = MockWebServer().apply { start() }
        vm = PlayerViewModel(app, YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/')), false)
        models.put("links", vm)
    }

    @After fun tearDown() {
        models.clear()
        dispatcher.scheduler.runCurrent()
        auth.clear()
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun awaitLink() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        do {
            dispatcher.scheduler.runCurrent()
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        } while ((vm.state.value.linkLoading || vm.state.value.albumLoading) && System.nanoTime() < deadline)
        assertFalse("Link request did not complete", vm.state.value.linkLoading)
        assertFalse("Album request did not complete", vm.state.value.albumLoading)
    }

    private fun enqueueTrack(id: String, album: String) {
        val track = """{"id":"$id","title":"Song $id","artists":[{"id":7,"name":"Artist"}],"albums":[{"id":"$album","title":"Album $album"}]}"""
        server.enqueue(MockResponse().setBody("""{"result":[$track]}"""))
        server.enqueue(MockResponse().setBody("""{"result":{"id":"$album","title":"Album $album","volumes":[[$track]]}}"""))
    }

    @Test fun opensRealTrackAndAlbumThenAcceptsAnotherLinkInSameModel() {
        enqueueTrack("12", "34")
        vm.openTrackLink("https://music.yandex.ru/album/34/track/12?utm_source=share")
        awaitLink()
        assertEquals("12", vm.state.value.currentTrack?.id)
        assertEquals("Song 12", vm.state.value.currentTrack?.title)
        assertEquals("34", vm.state.value.selectedAlbum?.ref?.id)
        assertEquals("12", vm.state.value.linkedTrackId)
        val firstNavigation = vm.state.value.linkNavigationId
        assertEquals("/tracks", server.takeRequest().path)
        assertEquals("/albums/34/with-tracks", server.takeRequest().path)

        enqueueTrack("56", "78")
        vm.openSharedText("Послушай https://music.yandex.ru/track/56")
        awaitLink()
        assertEquals("56", vm.state.value.currentTrack?.id)
        assertEquals("78", vm.state.value.selectedAlbum?.ref?.id)
        assertEquals("56", vm.state.value.linkedTrackId)
        vm.clearLinkedTrack(firstNavigation)
        assertEquals("56", vm.state.value.linkedTrackId)
        vm.clearLinkedTrack(vm.state.value.linkNavigationId)
        assertNull(vm.state.value.linkedTrackId)
    }

    @Test fun missingTrackAndNetworkFailurePreserveCurrentPlayback() {
        enqueueTrack("12", "34")
        vm.openTrackLink("https://music.yandex.ru/track/12")
        awaitLink()
        for (response in listOf(MockResponse().setBody("""{"result":[]}"""), MockResponse().setResponseCode(500))) {
            server.enqueue(response)
            vm.openTrackLink("https://music.yandex.ru/track/99")
            awaitLink()
            assertEquals("12", vm.state.value.currentTrack?.id)
            assertNotNull(vm.state.value.statusMessage)
        }
    }

    @Test fun albumFailureStillLeavesResolvedTrackInPlayer() {
        server.enqueue(MockResponse().setBody("""{"result":[{"id":"12","title":"Song","albums":[{"id":"34","title":"Album"}]}]}"""))
        server.enqueue(MockResponse().setResponseCode(500))
        vm.openTrackLink("https://music.yandex.ru/track/12")
        awaitLink()
        assertEquals("12", vm.state.value.currentTrack?.id)
        assertNotNull(vm.state.value.albumError)
        assertNull(vm.state.value.linkedTrackId)
    }

    @Test fun invalidLinkPreservesPlaybackAndAlbumWithoutNetworkRequest() {
        enqueueTrack("12", "34")
        vm.openTrackLink("https://music.yandex.ru/track/12")
        awaitLink()
        val before = vm.state.value

        vm.openTrackLink("https://music.yandex.ru.evil.com/track/99")

        assertEquals(before.currentTrack, vm.state.value.currentTrack)
        assertEquals(before.selectedAlbum, vm.state.value.selectedAlbum)
        assertEquals(before.linkNavigationId, vm.state.value.linkNavigationId)
        assertEquals("Ссылка на трек Яндекс Музыки не распознана", vm.state.value.statusMessage)
        assertFalse(vm.state.value.linkLoading)
        assertEquals(2, server.requestCount)
    }

    @Test fun trackWithoutAlbumStillOpensInPlayer() {
        server.enqueue(MockResponse().setBody("""{"result":[{"id":"12","title":"Single","albums":[]}]}"""))
        vm.openSharedText("Послушай https://music.yandex.ru/track/12")
        awaitLink()
        assertEquals("12", vm.state.value.currentTrack?.id)
        assertNull(vm.state.value.selectedAlbum)
        assertNull(vm.state.value.linkedTrackId)
        assertEquals(1, server.requestCount)
    }

    @Test fun missingAccountRequestsLoginAndOfflineModeExplainsFailureWithoutNetwork() {
        auth.clear()
        vm.openTrackLink("https://music.yandex.ru/track/12")
        assertTrue(vm.state.value.showAuthDialog)
        assertNull(vm.state.value.currentTrack)
        vm.openAuthDialog(false)
        vm.updateSettings(vm.state.value.settings.copy(offlineMode = true))
        vm.openTrackLink("https://music.yandex.ru/track/12")
        assertTrue(vm.state.value.statusMessage!!.contains("офлайн"))
        assertFalse(vm.state.value.showAuthDialog)
        assertFalse(vm.state.value.linkLoading)
        assertEquals(0, server.requestCount)
    }
}
