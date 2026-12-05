package ru.bezkupyur.app

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.bezkupyur.app.data.*
import ru.bezkupyur.app.ui.*

@RunWith(AndroidJUnit4::class)
class ExpandedSearchSmokeTest {
    @get:Rule val compose = createComposeRule()
    private val store = ViewModelStore()

    @After fun clearViewModel() { compose.runOnIdle { store.clear() } }

    private fun render(state: () -> MainUiState) {
        compose.setContent {
            val vm = androidx.lifecycle.viewmodel.compose.viewModel<PlayerViewModel>(
                viewModelStoreOwner = object : androidx.lifecycle.ViewModelStoreOwner {
                    override val viewModelStore = store
                },
                factory = object : ViewModelProvider.Factory {
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        @Suppress("UNCHECKED_CAST")
                        return PlayerViewModel(ApplicationProvider.getApplicationContext<Application>(), autoStart = false) as T
                    }
                })
            MusicTheme { Box(Modifier.requiredWidth(320.dp)) { AppScreen(state(), vm) } }
        }
    }

    private fun selectSearchTab(index: Int) {
        compose.onNodeWithTag("search-tab-$index")
            .performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test fun unrelatedErrorAndLoadingDoNotHideEmptyArtistTab() {
        val state = mutableStateOf(MainUiState(activeTab = AppTab.SEARCH, searchQuery = "query",
            searchErrors = mapOf(SearchSection.TRACKS to "Ошибка треков")))
        render { state.value }
        selectSearchTab(2)
        compose.onNodeWithText("Ничего не найдено").assertIsDisplayed()
        compose.onNodeWithText("Ошибка треков", substring = true).assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(searchErrors = emptyMap(), isLoadingList = true,
                searchLoadingSections = setOf(SearchSection.ALBUMS))
        }
        compose.onNodeWithText("Ничего не найдено").assertIsDisplayed()
        compose.runOnIdle {
            state.value = state.value.copy(searchLoadingSections = setOf(SearchSection.ARTISTS))
        }
        compose.onNodeWithText("Ничего не найдено").assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(isLoadingList = false, searchLoadingSections = emptySet(),
                searchErrors = mapOf(SearchSection.ARTISTS to "Ошибка артистов"))
        }
        compose.onNodeWithText("Ошибка артистов", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Ничего не найдено").assertDoesNotExist()
    }

    @Test fun narrowSearchTabsKeepEntityCardsAndNavigationAccessible() {
        val artist = SearchArtist(ArtistRef(id = "artist", name = "Очень длинное имя исполнителя"))
        val album = SearchAlbum(AlbumRef(id = "album", title = "Очень длинное название альбома"))
        render { MainUiState(activeTab = AppTab.SEARCH, searchQuery = "query",
            searchArtists = listOf(artist), searchAlbums = listOf(album)) }
        selectSearchTab(2)
        compose.onNodeWithText(artist.ref.name).assertIsDisplayed()
        selectSearchTab(3)
        compose.onNodeWithTag("album-card:album").assertIsDisplayed()
        compose.onNodeWithText(artist.ref.name).assertDoesNotExist()
        compose.onNodeWithTag("nav-SEARCH").assertIsDisplayed()
    }
}
