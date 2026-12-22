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
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.YandexMusicApi
import ru.bezkupyur.app.ui.PlayerViewModel
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class LyricsLoadingTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = ViewModelStore()
    private lateinit var server: MockWebServer
    private lateinit var vm: PlayerViewModel
    private lateinit var auth: AuthStore
    private val track = Track("local-song", "Song", "Artist", originalYandexTrackId = "12")

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        val app: Application = RuntimeEnvironment.getApplication()
        SettingsStore(app).settings = AppSettings()
        auth = AuthStore(app).apply { clear(); token = "token" }
        server = MockWebServer().apply { start() }
        vm = PlayerViewModel(app, YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/')), false)
        models.put("lyrics", vm)
    }

    @After fun tearDown() {
        models.clear()
        dispatcher.scheduler.runCurrent()
        auth.clear()
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun awaitLyrics() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (vm.state.value.lyricsLoading && System.nanoTime() < deadline) {
            dispatcher.scheduler.runCurrent()
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertFalse("Lyrics request did not complete", vm.state.value.lyricsLoading)
    }

    @Test fun failureCanBeRetriedAndSuccessfulTextIsReused() {
        server.enqueue(MockResponse().setResponseCode(500))
        vm.loadLyrics(track)
        assertTrue(vm.state.value.lyricsLoading)
        vm.loadLyrics(track) // Repeated taps must not duplicate an in-flight request.
        awaitLyrics()
        assertTrue(vm.state.value.lyricsError!!.contains("Не удалось загрузить текст"))
        assertNull(vm.state.value.lyricsUnavailable)
        assertEquals("/tracks/12/lyrics", server.takeRequest().requestUrl!!.encodedPath)

        server.enqueue(MockResponse().setBody("""{"result":{"text":"Текст песни"}}"""))
        vm.loadLyrics(track)
        assertNull(vm.state.value.lyricsError)
        awaitLyrics()
        assertEquals("Текст песни", vm.state.value.lyricsText)
        assertNull(vm.state.value.lyricsError)
        vm.loadLyrics(track)
        assertEquals(2, server.requestCount)
    }

    @Test fun missingTextHasItsOwnStateAndAnotherTrackClearsIt() {
        repeat(2) { server.enqueue(MockResponse().setBody("""{"result":null}""")) }
        vm.loadLyrics(track)
        awaitLyrics()
        assertNull(vm.state.value.lyricsError)
        assertNull(vm.state.value.lyricsText)
        assertEquals("Текст для этой записи не найден", vm.state.value.lyricsUnavailable)

        server.enqueue(MockResponse().setBody("""{"result":{"text":"Другой текст"}}"""))
        vm.loadLyrics(Track("13", "Other", "Artist"))
        assertNull(vm.state.value.lyricsUnavailable)
        awaitLyrics()
        assertEquals("13", vm.state.value.lyricsTrackId)
        assertEquals("Другой текст", vm.state.value.lyricsText)
    }

    @Test fun expiredSessionPromptsLoginInsteadOfReportingMissingText() {
        server.enqueue(MockResponse().setResponseCode(401))
        vm.loadLyrics(track)
        awaitLyrics()
        assertEquals("Войдите в аккаунт заново, чтобы загрузить текст", vm.state.value.lyricsError)
        assertNull(vm.state.value.lyricsUnavailable)
        assertNull(vm.state.value.lyricsText)
        assertTrue(vm.state.value.showAuthDialog)
        assertEquals(1, server.requestCount)
    }

    @Test fun offlineModeExplainsUnavailableTextWithoutNetwork() {
        vm.updateSettings(vm.state.value.settings.copy(offlineMode = true))
        vm.loadLyrics(track)
        assertEquals("Текст недоступен в офлайн-режиме", vm.state.value.lyricsUnavailable)
        assertNull(vm.state.value.lyricsError)
        assertFalse(vm.state.value.lyricsLoading)
        assertEquals(0, server.requestCount)
    }

    @Test fun missingAccountAndLocalTracksExplainWhyTextIsUnavailableWithoutNetwork() {
        auth.clear()
        vm.loadLyrics(track)
        assertEquals("Войдите в аккаунт, чтобы открыть текст", vm.state.value.lyricsUnavailable)
        vm.loadLyrics(Track("local-only", "Local", "Artist"))
        assertEquals("Для этой записи текст недоступен", vm.state.value.lyricsUnavailable)
        assertNull(vm.state.value.lyricsError)
        assertFalse(vm.state.value.lyricsLoading)
        assertEquals(0, server.requestCount)
    }

    @Test fun cachedLyricsWorkOfflineAndWithoutAccount() {
        server.enqueue(MockResponse().setBody("""{"result":{"format":"LRC","text":"[00:01.00]Строка из кэша"}}"""))
        vm.loadLyrics(track)
        awaitLyrics()
        assertEquals("[00:01.00]Строка из кэша", vm.state.value.lyricsText)
        assertEquals("LRC", vm.state.value.lyricsFormat)
        assertEquals(1, server.requestCount)

        // Fresh ViewModel instance with offline mode and no account must read from disk cache.
        val app: Application = RuntimeEnvironment.getApplication()
        SettingsStore(app).settings = AppSettings(offlineMode = true)
        auth.clear()
        val offlineVm = PlayerViewModel(app, YandexMusicApi(OkHttpClient(), server.url("/").toString().trimEnd('/')), false)
        models.put("offline-lyrics", offlineVm)
        offlineVm.loadLyrics(track)
        assertEquals("[00:01.00]Строка из кэша", offlineVm.state.value.lyricsText)
        assertEquals("LRC", offlineVm.state.value.lyricsFormat)
        assertFalse(offlineVm.state.value.lyricsLoading)
        assertNull(offlineVm.state.value.lyricsUnavailable)
        assertEquals(1, server.requestCount)
    }
}
