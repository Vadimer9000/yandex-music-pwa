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

    @Test fun albumLoadingErrorAndEmptyStatesKeepPlaybackDisabled() {
        val state = mutableStateOf(MainUiState(activeTab = AppTab.SEARCH,
            selectedAlbum = SearchAlbum(AlbumRef(id = "album", title = "Альбом")), albumLoading = true))
        render { state.value }
        compose.onNodeWithTag("album-play").assertIsNotEnabled()
        compose.onNodeWithText("Треков пока нет").assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(albumLoading = false, albumError = "Ошибка альбома")
        }
        compose.onNodeWithText("Ошибка альбома", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Треков пока нет").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(albumError = null) }
        compose.onNodeWithText("Треков пока нет").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("album-play").assertIsNotEnabled()
    }

    @Test fun artistLastTrackRemainsAboveMiniPlayerAtNarrowWidth() {
        assertLastTrackAboveMiniPlayer(album = false)
    }

    @Test fun albumLastTrackRemainsAboveMiniPlayerAtNarrowWidth() {
        assertLastTrackAboveMiniPlayer(album = true)
    }

    @Test fun artistSectionsAndControlsRenderAtNarrowWidth() {
        val artist = SearchArtist(ArtistRef(id = "artist", name = "Исполнитель"),
            description = "Подробное описание исполнителя для проверки раскрытия текста.",
            genres = listOf("рок"), similarArtists = listOf(ArtistRef(id = "similar", name = "Похожий")))
        val popular = (1..7).map { Track("popular-$it", "Хит $it", "Исполнитель") }
        val tracks = listOf(Track("match", "Нужная песня", "Исполнитель"),
            Track("other", "Другая песня", "Исполнитель"), Track("known", "Знакомая песня", "Исполнитель"))
        val releases = listOf(
            SearchAlbum(AlbumRef(id = "album", title = "Последний альбом"), year = 2025, type = "album"),
            SearchAlbum(AlbumRef(id = "single", title = "Сингл"), year = 2024, type = "single"),
            SearchAlbum(AlbumRef(id = "compilation", title = "Сборник"), year = 2023, type = "compilation", isCompilation = true)
        )
        render { MainUiState(activeTab = AppTab.SEARCH, selectedArtist = artist,
            artistTracks = popular, artistAllTracks = tracks, artistAlbums = releases,
            artistListenCounts = mapOf("known" to 1L),
            artistSimilar = listOf(SearchArtist(ArtistRef(id = "similar", name = "Похожий")))) }

        compose.onNodeWithTag("artist-waveform").assertExists()
        compose.onNodeWithTag("artist-listen").assertExists()
        compose.onNodeWithTag("artist-wave").assertExists()
        compose.onNodeWithTag("artist-like").assertExists()
        compose.onNodeWithText("Новый релиз").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Топ-5").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Хит 5").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Хит 6").assertDoesNotExist()
        compose.onNodeWithText("Знакомые треки").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Читать полностью").performScrollTo().performClick()
        compose.onNodeWithText("Свернуть").assertExists()

        compose.onNodeWithTag("artist-full-tracks").performScrollTo()
        compose.onNodeWithTag("artist-track-sort").performClick()
        compose.onNodeWithText("По названию").performClick()
        compose.onNodeWithText("По названию").assertExists()
        compose.onNodeWithTag("artist-track-search").performTextInput("Нужная")
        compose.onNodeWithText("Нужная песня").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Другая песня").assertDoesNotExist()

        compose.onNodeWithTag("artist-releases").performScrollTo()
        compose.onNodeWithTag("artist-release-filter:2").performClick()
        compose.onNodeWithTag("artist-release-filter:2").assertIsSelected()
        compose.onNodeWithTag("album-card:single").performScrollTo()
        compose.onNodeWithTag("album-card:single").assertExists()
        compose.onNodeWithTag("album-card:compilation").assertDoesNotExist()
        compose.onNodeWithTag("artist-similar-artists").performScrollTo()
        compose.onNodeWithTag("artist-similar-artists").assertExists()
        compose.onNodeWithText("Похожий").assertIsDisplayed()
    }

    private fun assertLastTrackAboveMiniPlayer(album: Boolean) {
        val tracks = (1..30).map { Track("$it", "Трек $it", "Исполнитель") }
        render { MainUiState(activeTab = AppTab.SEARCH,
            selectedArtist = if (album) null else SearchArtist(ArtistRef(id = "artist", name = "Исполнитель")),
            selectedAlbum = if (album) SearchAlbum(AlbumRef(id = "album", title = "Альбом")) else null,
            artistTracks = if (album) emptyList() else tracks,
            albumTracks = if (album) tracks else emptyList(),
            currentTrack = tracks.first(), currentQueue = tracks, currentIndex = 0) }
        compose.onNodeWithTag(if (album) "album-screen" else "artist-screen")
            .performScrollToNode(hasText("Трек 30"))
        val last = compose.onNodeWithText("Трек 30").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val player = compose.onNodeWithContentDescription("Открыть плеер").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("Last track overlaps mini-player", last.bottom <= player.top)
        compose.onNodeWithTag("nav-SEARCH").assertIsDisplayed()
    }

}
