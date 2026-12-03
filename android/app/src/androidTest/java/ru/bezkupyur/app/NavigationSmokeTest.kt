package ru.bezkupyur.app

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.bezkupyur.app.ui.AppScreen
import ru.bezkupyur.app.ui.PlayerViewModel

@RunWith(AndroidJUnit4::class)
class NavigationSmokeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun primaryScreensAndManualLoginAreSafeWithoutAccount() {
        compose.setContent {
            val vm = androidx.lifecycle.viewmodel.compose.viewModel<PlayerViewModel>(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        @Suppress("UNCHECKED_CAST")
                        return PlayerViewModel(ApplicationProvider.getApplicationContext<Application>(), autoStart = false) as T
                    }
                }
            )
            MaterialTheme(colorScheme = darkColorScheme()) {
                AppScreen(vm.state.collectAsState().value, vm)
            }
        }
        // Navigation must remain usable without a token or a loaded catalog.
        screenshot("home")
        compose.onNodeWithText("Поиск", useUnmergedTree = true).performClick()
        screenshot("search")
        compose.onNode(hasSetTextAction()).performTextInput("unavailable song")
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNodeWithText("Офлайн", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Нет сохранённых треков").assertIsDisplayed()
        compose.onNodeWithText("Моё", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Ваша коллекция").assertIsDisplayed()
        compose.onNodeWithText("Волна", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Войти через Яндекс ID").performClick()
        if (compose.onAllNodesWithText("Токен вручную").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Токен вручную").performClick()
        }
        compose.onNodeWithText("Войти", useUnmergedTree = true).assertIsNotEnabled()
        compose.onNodeWithText("Отмена").performClick()
        compose.onAllNodesWithText("Без купюр", useUnmergedTree = true).assertCountEquals(2)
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
            MaterialTheme(colorScheme = darkColorScheme()) {
                AppScreen(state.copy(uncensoredList = listOf(ru.bezkupyur.app.data.Track("1", "Недоступный трек", "Исполнитель"))), vm)
            }
        }
        compose.onNodeWithText("Недоступный трек").performClick()
        compose.onNodeWithContentDescription("Пуск/Пауза").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Следующий").performClick()
        compose.onNodeWithContentDescription("Открыть плеер").performClick()
        compose.onNodeWithContentDescription("Пауза/Пуск").assertIsDisplayed().performClick()
        screenshot("player")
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
