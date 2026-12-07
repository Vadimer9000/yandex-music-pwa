package ru.bezkupyur.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.ui.LyricsDialog
import ru.bezkupyur.app.ui.MainUiState
import ru.bezkupyur.app.ui.MusicTheme

@RunWith(AndroidJUnit4::class)
class LyricsDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unavailableLyricsCanBeClosedWithoutRetrying() {
        val visible = mutableStateOf(true)
        var requests = 0
        compose.setContent {
            MusicTheme {
                Box(Modifier.requiredWidth(320.dp)) {
                    if (visible.value) {
                        LyricsDialog(
                            MainUiState(lyricsTrackId = "12", lyricsUnavailable = "Текст недоступен в офлайн-режиме"),
                            Track("12", "Трек", "Исполнитель"),
                            onRetry = { requests++ }, onDismiss = { visible.value = false }
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("Текст недоступен в офлайн-режиме").assertIsDisplayed()
        compose.onNodeWithText("Повторить").assertDoesNotExist()
        compose.onNodeWithText("Закрыть").performClick()
        compose.onNodeWithText("Текст трека").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test fun loadingErrorRetryMissingAndTextFitNarrowDialog() {
        val state = mutableStateOf(MainUiState(lyricsTrackId = "12", lyricsLoading = true))
        var requests = 0
        compose.setContent {
            MusicTheme {
                Box(Modifier.requiredWidth(320.dp)) {
                    LyricsDialog(state.value, Track("12", "Очень длинное название выбранного трека", "Исполнитель"),
                        onRetry = { requests++ }, onDismiss = {})
                }
            }
        }
        compose.onNodeWithText("Загружаем текст…").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(1, requests)
            state.value = state.value.copy(lyricsLoading = false, lyricsError = "Не удалось загрузить текст")
        }
        compose.onNodeWithText("Не удалось загрузить текст").assertIsDisplayed()
        compose.onNodeWithText("Повторить").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(2, requests)
            state.value = state.value.copy(lyricsError = null, lyricsUnavailable = "Текст для этой записи не найден")
        }
        compose.onNodeWithText("Текст для этой записи не найден").assertIsDisplayed()
        compose.runOnIdle {
            state.value = state.value.copy(lyricsUnavailable = null, lyricsText = "[00:01.00]Первая строка\n[00:02.00]Вторая строка")
        }
        compose.onNodeWithText("Первая строка\nВторая строка").assertIsDisplayed()
        compose.onNodeWithText("Закрыть").assertIsDisplayed()
    }

    @Test fun trackChangeReloadsLyricsAndHidesPreviousText() {
        val track = mutableStateOf(Track("12", "Первый трек", "Исполнитель"))
        var requests = 0
        compose.setContent {
            MusicTheme {
                LyricsDialog(MainUiState(lyricsTrackId = "12", lyricsText = "Старый текст"), track.value,
                    onRetry = { requests++ }, onDismiss = {})
            }
        }
        compose.onNodeWithText("Старый текст").assertIsDisplayed()
        compose.runOnIdle { track.value = Track("13", "Второй трек", "Исполнитель") }
        compose.onNodeWithText("Загружаем текст…").assertIsDisplayed()
        compose.onNodeWithText("Второй трек").assertTextEquals("Второй трек")
        compose.runOnIdle { assertEquals(2, requests) }
    }
}
