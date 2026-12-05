package ru.bezkupyur.app

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.collectAsState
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

    private fun render(state: (MainUiState) -> MainUiState) {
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
            MusicTheme { Box(Modifier.requiredWidth(320.dp)) { AppScreen(state(vm.state.collectAsState().value), vm) } }
        }
    }

    private fun selectSearchTab(index: Int) {
        compose.onNodeWithTag("search-tab-$index")
            .performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test fun missingTrackIdsShowDisabledNavigationAtNarrowWidth() {
        val track = Track("legacy", "Сохранённый трек", "Неизвестный исполнитель")
        render { MainUiState(activeTab = AppTab.SEARCH, searchQuery = "query", searchResults = listOf(track)) }
        compose.onNodeWithContentDescription("Действия с треком").performClick()
        compose.onNodeWithText("Перейти к исполнителю").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("Перейти к альбому").assertIsDisplayed().assertIsNotEnabled()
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
        compose.onNodeWithTag("album-like").assertIsNotEnabled()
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

    @Test fun albumArtistLinkNavigatesWithRealViewModelWithoutAccount() {
        val artist = ArtistRef(id = "7", name = "Исполнитель альбома")
        val album = SearchAlbum(AlbumRef(id = "55", title = "Релиз"), artists = listOf(artist))
        render { live ->
            if (live.selectedAlbum != null || live.selectedArtist != null) live
            else live.copy(activeTab = AppTab.SEARCH, searchQuery = "Релиз", searchAlbums = listOf(album))
        }
        selectSearchTab(3)
        compose.onNodeWithTag("album-card:55").performClick()
        compose.onNodeWithTag("album-screen").assertExists()
        compose.onNodeWithTag("album-artist:7").performClick()
        compose.onNodeWithTag("artist-screen").assertExists()
        compose.onNodeWithTag("album-screen").assertDoesNotExist()
        compose.onNodeWithContentDescription("Назад к результатам поиска").performClick()
        compose.onNodeWithTag("screen-title").assertTextEquals("Поиск")
        selectSearchTab(3)
        compose.onNodeWithTag("album-card:55").assertExists()
    }

    @Test fun albumVolumesSearchAndSharedTrackMenuKeepOriginalPositions() {
        val artist = ArtistRef(id = "7", name = "Очень длинное имя исполнителя альбома")
        val album = SearchAlbum(AlbumRef(id = "55", title = "Очень длинное название многодискового альбома"),
            artists = listOf(artist), year = 2025, isLiked = true)
        val repeated = Track("1", "Повторяющаяся запись", artist.name, 183000,
            artistRefs = listOf(artist), albumRefs = listOf(album.ref))
        val target = Track("2", "Нужная песня", artist.name, 183000)
        val tracks = listOf(repeated, target, repeated)
        render { MainUiState(selectedAlbum = album, albumTracks = tracks,
            albumVolumes = listOf(AlbumVolume(1, tracks.take(2)), AlbumVolume(2, tracks.takeLast(1))),
            currentTrack = repeated, currentQueue = tracks, currentIndex = 2) }

        fun scroll(matcher: SemanticsMatcher): SemanticsNodeInteraction {
            compose.onNodeWithTag("album-screen").performScrollToNode(matcher)
            return compose.onNode(matcher).performScrollTo()
        }
        compose.onNodeWithTag("album-year").assertTextEquals("2025")
        compose.onNodeWithTag("album-artist:7").assertExists()
        compose.onNodeWithTag("album-like").assertContentDescriptionEquals("Убрать из любимых альбомов")
        compose.onNodeWithTag("album-share").assertHasClickAction()
        scroll(hasText("Диск 1")).assertIsDisplayed()
        scroll(hasTestTag("album-track:0")).assertIsNotSelected()
        scroll(hasTestTag("album-track:1")).assertIsNotSelected()
        compose.onNode(hasTestTag("track-number") and hasAnyAncestor(hasTestTag("album-track:1")),
            useUnmergedTree = true).assertTextEquals("2")
        scroll(hasText("Диск 2")).assertIsDisplayed()
        scroll(hasTestTag("album-track:2")).assertIsSelected()
        compose.onNode(hasTestTag("track-number") and hasAnyAncestor(hasTestTag("album-track:2")),
            useUnmergedTree = true).assertTextEquals("1")
        compose.onNode(hasContentDescription("Действия с треком") and hasAnyAncestor(hasTestTag("album-track:2")))
            .performClick()
        compose.onNodeWithText("Перейти к исполнителю").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Перейти к альбому").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Играть следующим").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Закрыть", useUnmergedTree = true).performScrollTo().performClick()

        scroll(hasTestTag("album-track-search")).performTextInput("Нужная")
        scroll(hasTestTag("album-track:1")).assertIsDisplayed()
        compose.onNode(hasTestTag("track-number") and hasAnyAncestor(hasTestTag("album-track:1")),
            useUnmergedTree = true).assertTextEquals("2")
        compose.onNodeWithTag("album-track:0").assertDoesNotExist()
        compose.onNodeWithTag("album-track:2").assertDoesNotExist()
        compose.onNodeWithText("Диск 2").assertDoesNotExist()
        scroll(hasTestTag("album-track-search")).performTextReplacement("нет совпадений")
        scroll(hasText("Треков не найдено")).assertIsDisplayed()
        scroll(hasTestTag("album-track-search")).performTextClearance()
        scroll(hasTestTag("album-track:2")).assertIsSelected()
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
            artistTracks = popular, artistAllTracks = tracks, artistAlbums = releases, artistSourceRanked = true,
            artistListenCounts = mapOf("known" to 1L),
            artistSimilar = listOf(SearchArtist(ArtistRef(id = "similar", name = "Похожий")))) }

        fun scrollToArtistNode(matcher: SemanticsMatcher): SemanticsNodeInteraction {
            compose.onNodeWithTag("artist-screen").performScrollToNode(matcher)
            return compose.onNode(matcher).performScrollTo()
        }

        compose.onNodeWithTag("artist-waveform").assertExists()
        compose.onNodeWithTag("artist-listen").assertExists()
        compose.onNodeWithTag("artist-wave").assertExists()
        compose.onNodeWithTag("artist-like").assertExists()
        scrollToArtistNode(hasText("Новый релиз")).assertIsDisplayed()
        scrollToArtistNode(hasText("Популярные")).assertIsDisplayed()
        scrollToArtistNode(hasText("Хит 5")).assertIsDisplayed()
        compose.onNodeWithText("Хит 6").assertDoesNotExist()
        scrollToArtistNode(hasText("Знакомое вам")).assertIsDisplayed()
        scrollToArtistNode(hasText("Читать полностью")).performClick()
        compose.onNodeWithText("Свернуть").assertExists()

        compose.onNodeWithTag("artist-full-tracks").assertDoesNotExist()
        scrollToArtistNode(hasTestTag("artist-open-tracks")).performClick()
        compose.onNodeWithTag("artist-tracks-screen").assertExists()
        compose.onNodeWithTag("artist-screen").assertDoesNotExist()
        fun scrollToTracksNode(matcher: SemanticsMatcher): SemanticsNodeInteraction {
            compose.onNodeWithTag("artist-tracks-screen").performScrollToNode(matcher)
            return compose.onNode(matcher).performScrollTo()
        }
        compose.onNodeWithText("По популярности").assertExists()
        scrollToTracksNode(hasTestTag("artist-track-sort")).performClick()
        compose.onNodeWithText("По названию").performClick()
        compose.onNodeWithText("По названию").assertExists()
        val trackSearch = scrollToTracksNode(hasTestTag("artist-track-search"))
        trackSearch.performTextInput("Нужная")
        trackSearch.performImeAction()
        scrollToTracksNode(hasText("Нужная песня")).assertIsDisplayed()
        compose.onNodeWithText("Другая песня").assertDoesNotExist()

        compose.onNodeWithContentDescription("Назад к артисту").performClick()
        compose.onNodeWithTag("artist-tracks-screen").assertDoesNotExist()
        scrollToArtistNode(hasTestTag("artist-release-filter:2")).performClick()
        // Filtering changes the lazy list size and can move the controls out of composition.
        scrollToArtistNode(hasTestTag("artist-release-filter:2")).assertIsSelected()
        scrollToArtistNode(hasTestTag("album-card:single")).assertIsDisplayed()
        compose.onNodeWithTag("album-card:compilation").assertDoesNotExist()
        scrollToArtistNode(hasText("Похожий")).assertIsDisplayed()
        compose.onNodeWithTag("artist-similar-artists").assertExists()
    }

    private fun assertLastTrackAboveMiniPlayer(album: Boolean) {
        val tracks = (1..30).map { Track("$it", "Трек $it", "Исполнитель") }
        render { MainUiState(activeTab = AppTab.SEARCH,
            selectedArtist = if (album) null else SearchArtist(ArtistRef(id = "artist", name = "Исполнитель")),
            selectedAlbum = if (album) SearchAlbum(AlbumRef(id = "album", title = "Альбом")) else null,
            artistTracks = if (album) emptyList() else tracks.take(5),
            artistAllTracks = if (album) emptyList() else tracks,
            albumTracks = if (album) tracks else emptyList(),
            albumVolumes = if (album) listOf(AlbumVolume(1, tracks.take(15)), AlbumVolume(2, tracks.drop(15))) else emptyList(),
            currentTrack = tracks.first(), currentQueue = tracks, currentIndex = 0) }
        if (!album) {
            compose.onNodeWithTag("artist-screen").performScrollToNode(hasTestTag("artist-open-tracks"))
            compose.onNodeWithTag("artist-open-tracks").performClick()
        }
        compose.onNodeWithTag(if (album) "album-screen" else "artist-tracks-screen")
            .performScrollToNode(hasText("Трек 30"))
        val last = compose.onNodeWithText("Трек 30").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val player = compose.onNodeWithContentDescription("Открыть плеер").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("Last track overlaps mini-player", last.bottom <= player.top)
        compose.onNodeWithTag("nav-SEARCH").assertIsDisplayed()
    }

}
