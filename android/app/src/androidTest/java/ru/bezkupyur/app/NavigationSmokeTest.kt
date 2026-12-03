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
        compose.onNodeWithText("Поиск", useUnmergedTree = true).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("unavailable song")
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNodeWithText("Офлайн", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Нет сохранённых треков").assertIsDisplayed()
        compose.onNodeWithText("Моё", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Ваша коллекция").assertIsDisplayed()
        compose.onNodeWithText("Волна", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Войти через Яндекс ID").performClick()
        compose.onNodeWithText("Токен вручную").performClick()
        compose.onNodeWithText("Войти", useUnmergedTree = true).assertIsNotEnabled()
        compose.onNodeWithText("Отмена").performClick()
        compose.onNodeWithText("Без купюр", useUnmergedTree = true).assertExists()
    }
}
