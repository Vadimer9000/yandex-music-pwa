package ru.bezkupyur.app

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.bezkupyur.app.data.AccountInfo
import ru.bezkupyur.app.ui.AppScreen
import ru.bezkupyur.app.ui.MusicTheme
import ru.bezkupyur.app.ui.PlayerViewModel

@RunWith(AndroidJUnit4::class)
class NavigationSmokeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun hiddenWaveListHasNoHeadingOrPlaceholdersAtNarrowWidth() {
        val showList = mutableStateOf(false)
        compose.setContent {
            val vm = androidx.lifecycle.viewmodel.compose.viewModel<PlayerViewModel>(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        @Suppress("UNCHECKED_CAST")
                        return PlayerViewModel(ApplicationProvider.getApplicationContext<Application>(), autoStart = false) as T
                    }
                }
            )
            val state = vm.state.collectAsState().value
            MusicTheme {
                Box(Modifier.width(320.dp)) {
                    AppScreen(state.copy(account = AccountInfo("test", "test", "Test", true),
                        settings = state.settings.copy(showMyWaveList = showList.value, showUncensoredTab = false),
                        waveTracks = emptyList(), isLoadingWave = false, waveError = null), vm)
                }
            }
        }
        compose.onNodeWithTag("wave-card").assertIsDisplayed()
        compose.onNodeWithTag("wave-artwork-background").assertExists()
        listOf("all", "active", "calm").forEach { mood ->
            compose.onNodeWithTag("wave-mood-$mood").performScrollTo().assertIsDisplayed().assertIsEnabled()
        }
        compose.onNodeWithTag("wave-mood-all").assertIsSelected()
        compose.onNodeWithText("Сейчас в волне").assertDoesNotExist()
        compose.onNodeWithText("Треков пока нет").assertDoesNotExist()
        compose.onNodeWithText("Список «Моя волна» скрыт", substring = true).assertDoesNotExist()
        compose.onNode(hasText("Моя волна") and hasClickAction()).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { showList.value = true }
        compose.onNodeWithTag("wave-artwork-background").assertDoesNotExist()
        listOf("all", "active", "calm").forEach { mood ->
            compose.onNodeWithTag("wave-mood-$mood").performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText("Сейчас в волне").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Треков пока нет").performScrollTo().assertIsDisplayed()
    }

    @Test fun primaryScreensAndManualLoginAreSafeWithoutAccount() {
        compose.setContent {
            val vm = androidx.lifecycle.viewmodel.compose.viewModel<PlayerViewModel>(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        @Suppress("UNCHECKED_CAST")
                        return PlayerViewModel(ApplicationProvider.getApplicationContext<Application>(), autoStart = false)
                            .apply { updateSettings(state.value.settings.copy(showUncensoredTab = true)) } as T
                    }
                }
            )
            MusicTheme {
                AppScreen(vm.state.collectAsState().value, vm)
            }
        }
        // Navigation must remain usable without a token or a loaded catalog.
        screenshot("home")
        compose.onNodeWithTag("nav-SEARCH").performClick()
        compose.onNodeWithTag("screen-title").assertTextEquals("Поиск")
        screenshot("search")
        compose.onNode(hasSetTextAction()).performTextInput("unavailable song")
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNodeWithTag("nav-MY").performClick()
        compose.onNodeWithTag("screen-title").assertTextEquals("Медиатека")
        compose.onNodeWithTag("offline-chip").performClick()
        compose.onNodeWithText("Загрузок пока нет").assertIsDisplayed()
        compose.onNodeWithTag("nav-MY").performClick()
        compose.onNodeWithTag("offline-chip").assertIsDisplayed()
        compose.onNodeWithTag("nav-WAVE").performClick()
        compose.onNodeWithText("Войти в Яндекс ID").performClick()
        if (compose.onAllNodesWithText("Токен вручную").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Токен вручную").performClick()
        }
        compose.onNodeWithText("Войти").assertIsNotEnabled()
        compose.onNodeWithText("Отмена").performClick()
        compose.onNodeWithTag("nav-UNCENSORED").performClick()
        compose.onNodeWithTag("screen-title").assertTextEquals("Без купюр")
        compose.onNodeWithTag("nav-UNCENSORED").assertIsSelected()
        compose.onNodeWithTag("nav-WAVE").performClick()
        compose.onNodeWithTag("screen-title").assertTextEquals("Волна")
    }
    @Test fun unavailableTrackDoesNotCrashPlayerControls() {
        compose.setContent {
            val vm = androidx.lifecycle.viewmodel.compose.viewModel<PlayerViewModel>(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        @Suppress("UNCHECKED_CAST")
                        return PlayerViewModel(ApplicationProvider.getApplicationContext<Application>(), autoStart = false)
                            .apply { selectTab(ru.bezkupyur.app.ui.AppTab.UNCENSORED) } as T
                    }
                }
            )
            val state = vm.state.collectAsState().value
            MusicTheme {
                AppScreen(state.copy(uncensoredList = listOf(ru.bezkupyur.app.data.Track("1", "Недоступный трек", "Исполнитель"))), vm)
            }
        }
        compose.onNodeWithContentDescription("Действия с треком").performClick()
        // The action list can exceed the available height on small screens.
        compose.onNodeWithText("Добавить в очередь").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Играть следующим").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Текст песни").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Закрыть", useUnmergedTree = true).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Недоступный трек").performClick()
        compose.onNodeWithContentDescription("Пуск/Пауза").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Следующий").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Открыть плеер").performClick()
        compose.onNodeWithContentDescription("Пауза/Пуск").assertIsDisplayed().performClick()
        screenshot("player")
        compose.onNodeWithContentDescription("Закрыть плеер").performClick()
        compose.onNodeWithTag("nav-MY").assertIsDisplayed()
    }

    @Test fun fullCatalogCanScrollToLastTrackAboveMiniPlayer() {
        val tracks = (1..1800).map { ru.bezkupyur.app.data.Track("$it", "Запись ${it.toString().padStart(4, '0')}", "Исполнитель", 183000) }
        compose.setContent {
            val vm = androidx.lifecycle.viewmodel.compose.viewModel<PlayerViewModel>(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        @Suppress("UNCHECKED_CAST")
                        return PlayerViewModel(ApplicationProvider.getApplicationContext<Application>(), autoStart = false) as T
                    }
                })
            MusicTheme {
                AppScreen(ru.bezkupyur.app.ui.MainUiState(
                    activeTab = ru.bezkupyur.app.ui.AppTab.UNCENSORED,
                    uncensoredCount = 1800, uncensoredList = tracks, currentTrack = tracks.first(),
                    currentQueue = tracks, currentIndex = 0), vm)
            }
        }
        compose.onNode(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex)).performScrollToIndex(1799)
        val last = compose.onNodeWithText("Запись 1800").assertIsDisplayed().boundsOnUiThread()
        val player = compose.onNodeWithContentDescription("Открыть плеер").boundsOnUiThread()
        org.junit.Assert.assertTrue("Last track overlaps mini-player", last.bottom <= player.top)
        compose.onAllNodesWithText("3:03").onFirst().assertExists()
        screenshot("catalog-last-row")
    }

    private fun SemanticsNodeInteraction.boundsOnUiThread(): androidx.compose.ui.geometry.Rect {
        val node = fetchSemanticsNode()
        // Bounds may trigger layout; SnapshotStateObserver must stay on the UI thread.
        return compose.runOnIdle { node.boundsInRoot }
    }

    private fun screenshot(name: String) {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val folder = java.io.File(instrumentation.targetContext.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            java.io.File(folder, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

}
