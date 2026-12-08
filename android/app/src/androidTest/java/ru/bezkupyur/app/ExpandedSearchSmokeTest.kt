package ru.bezkupyur.app

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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
    @Volatile private var imeBottomPx = 0

    @After fun clearViewModel() { compose.runOnIdle { store.clear() } }

    private fun render(state: (MainUiState) -> MainUiState) {
        compose.setContent {
            val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
            SideEffect { imeBottomPx = imeBottom }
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

    @Test fun linkedTrackScrollsIntoViewOnSecondDiscAtNarrowWidth() {
        val tracks = (1..35).map { Track("$it", "Очень длинное название песни номер $it", "Исполнитель") }
        render { MainUiState(
            selectedAlbum = SearchAlbum(AlbumRef(id = "55", title = "Альбом")),
            albumTracks = tracks,
            albumVolumes = listOf(AlbumVolume(1, tracks.take(20)), AlbumVolume(2, tracks.drop(20))),
            linkedTrackId = "29", linkNavigationId = 1,
            currentTrack = tracks[28], currentQueue = listOf(tracks[28]), currentIndex = 0
        ) }
        compose.onNodeWithTag("album-track:28").assertIsDisplayed()
        val row = compose.onNodeWithTag("album-track:28").boundsOnUiThread()
        val player = compose.onNodeWithContentDescription("Открыть плеер").boundsOnUiThread()
        org.junit.Assert.assertTrue("Linked track overlaps mini-player", row.bottom <= player.top)
    }

    private fun selectSearchTab(index: Int) {
        compose.onNodeWithTag("search-tab-$index")
            .performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun submitAlbumSearch() {
        compose.onNodeWithTag("album-track-search").performImeAction()
        // Compose idleness does not wait for the platform IME animation. Let imePadding
        // restore the list viewport before scrolling to a result on API 35.
        compose.waitUntil(timeoutMillis = 5_000) { imeBottomPx == 0 }
        compose.waitForIdle()
    }

    private fun SemanticsNodeInteraction.boundsOnUiThread(): androidx.compose.ui.geometry.Rect {
        val node = fetchSemanticsNode()
        // Bounds may trigger layout; SnapshotStateObserver must stay on the UI thread.
        return compose.runOnIdle { node.boundsInRoot }
    }

    @Test fun clearSearchCancelsPendingQueryAndAllowsSearchingAgainAtNarrowWidth() {
        render { it.copy(activeTab = AppTab.SEARCH, settings = AppSettings(showUncensoredTab = true)) }
        compose.onNodeWithContentDescription("Очистить поиск").assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        compose.onNode(hasSetTextAction()).performTextInput("старый запрос")
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithContentDescription("Очистить поиск").assertIsDisplayed().performClick()
        compose.mainClock.autoAdvance = true
        compose.onNode(hasSetTextAction()).assert(SemanticsMatcher("Editable text is empty") { node ->
            node.config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text.isEmpty()
        })
        compose.onNodeWithContentDescription("Очистить поиск").assertDoesNotExist()
        compose.onNodeWithTag("search-tab-0").assertDoesNotExist()
        compose.onNodeWithText("Каталог «Без купюр»").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("новый запрос")
        compose.onNodeWithContentDescription("Очистить поиск").assertIsDisplayed()
        compose.onNodeWithTag("search-tab-0").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("   ")
        compose.onNodeWithContentDescription("Очистить поиск").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Очистить поиск").assertDoesNotExist()
    }

    @Test fun catalogLinksFollowVisibilitySettingAtNarrowWidth() {
        val state = mutableStateOf(MainUiState(activeTab = AppTab.WAVE))
        render { state.value }
        compose.onNodeWithTag("nav-UNCENSORED").assertDoesNotExist()
        compose.onNodeWithContentDescription("Открыть каталог").assertDoesNotExist()
        compose.onNodeWithText("Каталог", substring = false).assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(settings = AppSettings(showUncensoredTab = true))
        }
        compose.onNodeWithTag("nav-UNCENSORED").assertExists()
        compose.onNodeWithContentDescription("Открыть каталог").assertExists()
        compose.onNodeWithText("Каталог", substring = false).assertExists()
        compose.runOnIdle { state.value = state.value.copy(activeTab = AppTab.SEARCH) }
        compose.onNodeWithText("Каталог «Без купюр»").assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(settings = AppSettings(showUncensoredTab = false)) }
        compose.onNodeWithText("Каталог «Без купюр»").assertDoesNotExist()
        compose.onNodeWithText("Открыть", substring = false).assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(activeTab = AppTab.WAVE) }
        compose.onNodeWithContentDescription("Открыть каталог").assertDoesNotExist()
        compose.onNodeWithText("Каталог", substring = false).assertDoesNotExist()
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
        submitAlbumSearch()
        scroll(hasTestTag("album-track:1")).assertIsDisplayed()
        compose.onNode(hasTestTag("track-number") and hasAnyAncestor(hasTestTag("album-track:1")),
            useUnmergedTree = true).assertTextEquals("2")
        compose.onNodeWithTag("album-track:0").assertDoesNotExist()
        compose.onNodeWithTag("album-track:2").assertDoesNotExist()
        compose.onNodeWithText("Диск 2").assertDoesNotExist()
        scroll(hasTestTag("album-track-search")).performTextReplacement("нет совпадений")
        submitAlbumSearch()
        scroll(hasText("Треков не найдено")).assertIsDisplayed()
        scroll(hasTestTag("album-track-search")).performTextClearance()
        submitAlbumSearch()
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
        val cardPosition = scrollToArtistNode(hasTestTag("artist-open-tracks"))
            .boundsOnUiThread()
        compose.onNodeWithTag("artist-open-tracks").performClick()
        compose.onNodeWithTag("artist-tracks-screen").assertExists()
        compose.onNodeWithTag("artist-screen").assertDoesNotExist()
        fun scrollToTracksNode(matcher: SemanticsMatcher): SemanticsNodeInteraction {
            compose.onNodeWithTag("artist-tracks-screen").performScrollToNode(matcher)
            return compose.onNode(matcher).performScrollTo()
        }
        compose.onNodeWithText("Порядок каталога").assertExists()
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
        org.junit.Assert.assertEquals(cardPosition,
            compose.onNodeWithTag("artist-open-tracks").assertIsDisplayed().boundsOnUiThread())
        scrollToArtistNode(hasText("Свернуть")).assertIsDisplayed()
        scrollToArtistNode(hasTestTag("artist-open-tracks")).performClick()
        scrollToTracksNode(hasTestTag("artist-track-search")).assertTextContains("Нужная")
        compose.onNodeWithTag("artist-track-sort").assertTextContains("По названию")
        compose.onNodeWithContentDescription("Назад к артисту").performClick()
        scrollToArtistNode(hasTestTag("artist-release-filter:2")).performClick()
        // Filtering changes the lazy list size and can move the controls out of composition.
        scrollToArtistNode(hasTestTag("artist-release-filter:2")).assertIsSelected()
        scrollToArtistNode(hasTestTag("album-card:single")).assertIsDisplayed()
        compose.onNodeWithTag("album-card:compilation").assertDoesNotExist()
        scrollToArtistNode(hasText("Похожий")).assertIsDisplayed()
        compose.onNodeWithTag("artist-similar-artists").assertExists()
    }

    @Test fun artistTrackSortsUseSourceOrderTitleDurationAndListens() {
        val first = Track("1", "Яркая песня", "Исполнитель", durationMs = 200000)
        val second = Track("2", "Алая песня", "Исполнитель", durationMs = 100000)
        render { MainUiState(selectedArtist = SearchArtist(ArtistRef(id = "7", name = "Исполнитель")),
            artistTracks = listOf(first, second), artistAllTracks = listOf(second, first),
            artistSourceRanked = true, artistListenCounts = mapOf("2" to 5L)) }
        compose.onNodeWithTag("artist-screen").performScrollToNode(hasTestTag("artist-open-tracks"))
        compose.onNodeWithTag("artist-open-tracks").performClick()
        fun assertOrder(upper: String, lower: String) {
            compose.onNodeWithTag("artist-tracks-screen").performScrollToNode(hasText(lower))
            val upperBounds = compose.onNodeWithText(upper).assertIsDisplayed().boundsOnUiThread()
            val lowerBounds = compose.onNodeWithText(lower).assertIsDisplayed().boundsOnUiThread()
            org.junit.Assert.assertTrue("Incorrect track order", upperBounds.bottom <= lowerBounds.top)
        }
        assertOrder(second.title, first.title)
        listOf("По названию", "По длительности", "По прослушиваниям").forEach { label ->
            compose.onNodeWithTag("artist-tracks-screen").performScrollToNode(hasTestTag("artist-track-sort"))
            compose.onNodeWithTag("artist-track-sort").performClick()
            compose.onNodeWithText(label).performClick()
            assertOrder(second.title, first.title)
        }
    }

    @Test fun artistTracksPaginationKeepsSearchAndShowsRecoverableErrors() {
        val first = Track("1", "Первая песня", "Исполнитель")
        val next = Track("2", "Искомая песня", "Исполнитель")
        val state = mutableStateOf(MainUiState(selectedArtist = SearchArtist(ArtistRef(id = "7", name = "Исполнитель")),
            artistAllTracks = listOf(first), artistTracksHasMore = true))
        render { state.value }
        compose.onNodeWithTag("artist-screen").performScrollToNode(hasTestTag("artist-open-tracks"))
        compose.onNodeWithTag("artist-open-tracks").performClick()
        compose.onNodeWithText("Порядок каталога").assertExists()
        compose.onNodeWithTag("artist-track-search").performTextInput("Искомая")
        compose.onNodeWithTag("artist-track-search").performImeAction()
        fun scroll(matcher: SemanticsMatcher): SemanticsNodeInteraction {
            compose.onNodeWithTag("artist-tracks-screen").performScrollToNode(matcher)
            return compose.onNode(matcher).performScrollTo()
        }
        scroll(hasText("Треков не найдено")).assertIsDisplayed()
        scroll(hasText("Загрузить ещё")).assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(artistTracksLoading = true) }
        compose.onNodeWithText("Загрузить ещё").assertDoesNotExist()
        compose.onNodeWithText("Треков не найдено").assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(artistTracksLoading = false, artistTracksError = "Ошибка страницы")
        }
        scroll(hasText("Ошибка страницы", substring = true)).assertIsDisplayed()
        scroll(hasText("Повторить")).assertHasClickAction()
        compose.onNodeWithText("Загрузить ещё").assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(artistTracksError = null, artistAllTracks = listOf(first, next),
                artistTracksHasMore = false, artistTracksPage = 1)
        }
        scroll(hasText(next.title)).assertIsDisplayed()
        compose.onNodeWithText(first.title).assertDoesNotExist()
        scroll(hasTestTag("artist-track-search")).assertTextContains("Искомая")
        compose.onNodeWithContentDescription("Очистить поиск треков").performClick()
        scroll(hasText(first.title)).assertIsDisplayed()
        compose.onNodeWithText("Загрузить ещё").assertDoesNotExist()
    }

    @Test fun artistScreensDoNotShareSavedFiltersAcrossArtists() {
        val state = mutableStateOf(MainUiState(selectedArtist = SearchArtist(ArtistRef(id = "7", name = "Первый"))))
        render { state.value }
        fun openTracks() {
            compose.onNodeWithTag("artist-screen").performScrollToNode(hasTestTag("artist-open-tracks"))
            compose.onNodeWithTag("artist-open-tracks").performClick()
        }
        openTracks()
        compose.onNodeWithTag("artist-track-search").performTextInput("старый запрос")
        compose.onNodeWithTag("artist-track-search").performImeAction()
        compose.onNodeWithContentDescription("Назад к артисту").performClick()
        compose.onNodeWithTag("artist-screen").performScrollToNode(hasTestTag("artist-release-filter:2"))
        compose.onNodeWithTag("artist-release-filter:2").performClick()
        compose.runOnIdle {
            state.value = state.value.copy(selectedArtist = SearchArtist(ArtistRef(id = "8", name = "Второй")))
        }
        compose.onNodeWithTag("artist-screen").performScrollToNode(hasTestTag("artist-release-filter:0"))
        compose.onNodeWithTag("artist-release-filter:0").assertIsSelected()
        openTracks()
        compose.onNodeWithTag("artist-track-search").assertTextContains("Найти трек")
        compose.onNodeWithContentDescription("Очистить поиск треков").assertDoesNotExist()
    }

    private val playerArtists = listOf(ArtistRef(id = "7", name = "Исполнитель"),
        ArtistRef(id = "8", name = "Гость с очень длинным именем исполнителя"))
    private val playerAlbum = AlbumRef(id = "55", title = "Альбом с очень длинным названием релиза")

    private fun renderPlayer(artists: List<ArtistRef> = playerArtists, albums: List<AlbumRef> = listOf(playerAlbum),
        selectedArtist: SearchArtist? = null) {
        val track = Track("playing", "Текущий трек", artists.joinToString { it.name }.ifBlank { "Неизвестный" },
            artistRefs = artists, albumRefs = albums)
        render { live -> live.copy(currentTrack = track, currentQueue = listOf(track), currentIndex = 0,
            isPlaying = true, selectedArtist = live.selectedArtist ?: selectedArtist) }
    }

    private fun openPlayer() {
        compose.onNodeWithContentDescription("Открыть плеер").performClick()
        compose.onNodeWithTag("full-player").assertExists()
    }

    private fun assertPlayerNavigationClosed() {
        compose.onNodeWithTag("full-player").assertDoesNotExist()
        compose.onNodeWithText("Выберите исполнителя").assertDoesNotExist()
        compose.onNodeWithText("Перейти к альбому").assertDoesNotExist()
        compose.onNodeWithContentDescription("Открыть плеер").assertIsDisplayed()
    }

    @Test fun playerSingleArtistCaptionClosesSettingsAndOpensArtist() {
        renderPlayer(artists = playerArtists.take(1))
        compose.onNodeWithContentDescription("Настройки").performClick()
        openPlayer()
        compose.onNodeWithTag("player-artists").performScrollTo().performClick()
        assertPlayerNavigationClosed()
        compose.onNodeWithTag("screen-title").assertTextEquals("Артист")
        compose.onNodeWithTag("artist-screen").assertExists()
    }

    @Test fun playerArtistPickerCanBeCancelledAndSecondArtistOpensAtNarrowWidth() {
        renderPlayer()
        openPlayer()
        compose.onNodeWithTag("player-artists").performScrollTo().assertHasClickAction().performClick()
        compose.onNodeWithText("Выберите исполнителя").assertIsDisplayed()
        playerArtists.forEach { artist ->
            compose.onNodeWithTag("player-artist:${artist.source}:${artist.id}").performScrollTo()
                .assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp).assertTextEquals(artist.name)
        }
        compose.onNodeWithText("Отмена").performClick()
        compose.onNodeWithText("Выберите исполнителя").assertDoesNotExist()
        compose.onNodeWithTag("full-player").assertExists()
        compose.onNodeWithTag("artist-screen").assertDoesNotExist()
        compose.onNodeWithTag("player-artists").performScrollTo().performClick()
        compose.onNodeWithTag("player-artist:yandex:8").performScrollTo().performClick()
        assertPlayerNavigationClosed()
        compose.onNodeWithTag("artist-screen").assertExists()
        compose.onNodeWithText(playerArtists[1].name).assertExists()
    }

    @Test fun changingTrackDismissesArtistPicker() {
        val first = Track("first", "Первый трек", playerArtists.joinToString { it.name }, artistRefs = playerArtists)
        val current = mutableStateOf(first)
        render { it.copy(currentTrack = current.value, currentQueue = listOf(first, current.value), currentIndex = 0) }
        openPlayer()
        compose.onNodeWithTag("player-artists").performScrollTo().performClick()
        compose.onNodeWithText("Выберите исполнителя").assertIsDisplayed()
        compose.runOnIdle {
            current.value = Track("second", "Второй трек", "Без ссылок")
        }
        compose.onNodeWithText("Выберите исполнителя").assertDoesNotExist()
        compose.onNodeWithTag("player-artists").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("full-player").assertExists()
    }

    @Test fun playerArtistSelectionReturnsToSearchAndKeepsMiniPlayerAtNarrowWidth() {
        val track = Track("playing", "Текущий трек", playerArtists.joinToString { it.name },
            artistRefs = playerArtists, albumRefs = listOf(playerAlbum))
        render { live -> live.copy(activeTab = AppTab.SEARCH, searchQuery = "сохранённый запрос",
            currentTrack = track, currentQueue = listOf(track), currentIndex = 0) }
        openPlayer()
        compose.onNodeWithTag("player-artists").performScrollTo().performClick()
        compose.onNodeWithTag("player-artist:yandex:8").performScrollTo().performClick()
        assertPlayerNavigationClosed()
        compose.onNodeWithTag("artist-screen").assertExists()
        compose.onNodeWithText(playerArtists[1].name).assertIsDisplayed()
        compose.onNodeWithContentDescription("Назад к результатам поиска").performClick()
        compose.onNodeWithTag("artist-screen").assertDoesNotExist()
        compose.onNodeWithTag("screen-title").assertTextEquals("Поиск")
        compose.onNode(hasSetTextAction()).assertTextContains("сохранённый запрос")
        compose.onNodeWithContentDescription("Открыть плеер").assertIsDisplayed()
        openPlayer()
        compose.onNodeWithText("Выберите исполнителя").assertDoesNotExist()
        compose.onNodeWithTag("player-artists").assertExists()
    }

    @Test fun playerAlbumCaptionClosesSettingsAndOpensAlbum() {
        renderPlayer()
        compose.onNodeWithContentDescription("Настройки").performClick()
        openPlayer()
        compose.onNodeWithTag("player-album").performScrollTo().performClick()
        assertPlayerNavigationClosed()
        compose.onNodeWithTag("screen-title").assertTextEquals("Альбом")
        compose.onNodeWithTag("album-screen").assertExists()
        compose.onNodeWithText(playerAlbum.title).assertExists()
    }

    @Test fun playerMenuArtistClosesBothOverlaysAndResetsAllTracksPage() {
        renderPlayer(selectedArtist = SearchArtist(playerArtists[1]))
        compose.onNodeWithTag("artist-screen").performScrollToNode(hasTestTag("artist-open-tracks"))
        compose.onNodeWithTag("artist-open-tracks").performClick()
        openPlayer()
        compose.onNodeWithContentDescription("Действия с треком").performScrollTo().performClick()
        compose.onNodeWithText("Исполнитель: ${playerArtists[1].name}").performScrollTo().performClick()
        assertPlayerNavigationClosed()
        compose.onNodeWithTag("artist-tracks-screen").assertDoesNotExist()
        compose.onNodeWithTag("artist-screen").assertExists()
        // Reopening must not restore the action sheet.
        openPlayer()
        compose.onNodeWithText("Исполнитель: ${playerArtists[1].name}").assertDoesNotExist()
        compose.onNodeWithText("Выберите исполнителя").assertDoesNotExist()
    }

    @Test fun playerMenuAlbumClosesBothOverlays() {
        renderPlayer()
        openPlayer()
        compose.onNodeWithContentDescription("Действия с треком").performScrollTo().performClick()
        compose.onNodeWithText("Перейти к альбому").performScrollTo().performClick()
        assertPlayerNavigationClosed()
        compose.onNodeWithTag("album-screen").assertExists()
    }

    @Test fun duplicateAndMissingArtistIdsStillOpenTheOnlyValidArtist() {
        renderPlayer(artists = listOf(
            ArtistRef(id = "", name = "Без ID"),
            ArtistRef(id = "null", name = "Без ID"),
            playerArtists.first(), playerArtists.first()))
        openPlayer()
        compose.onNodeWithTag("player-artists").performScrollTo().performClick()
        assertPlayerNavigationClosed()
        compose.onNodeWithTag("artist-screen").assertExists()
        compose.onNodeWithText(playerArtists.first().name).assertExists()
    }

    @Test fun unsupportedArtistIdsKeepBothPlayerNavigationActionsDisabled() {
        renderPlayer(artists = listOf(
            ArtistRef(id = "null", name = "Без ID"),
            ArtistRef(source = "other", id = "7", name = "Другой источник")))
        openPlayer()
        compose.onNodeWithTag("player-artists").assertIsNotEnabled()
        compose.onNodeWithTag("player-artist:yandex:7").assertDoesNotExist()
        compose.onNodeWithContentDescription("Действия с треком").performScrollTo().performClick()
        compose.onNodeWithText("Перейти к исполнителю").assertIsNotEnabled()
    }

    @Test fun playerWithoutReferencesKeepsNavigationDisabled() {
        renderPlayer(artists = emptyList(), albums = emptyList())
        openPlayer()
        compose.onNodeWithTag("player-artists").assertIsNotEnabled()
        compose.onNodeWithTag("player-artist:yandex:7").assertDoesNotExist()
        compose.onNodeWithTag("player-album").assertDoesNotExist()
        compose.onNodeWithContentDescription("Действия с треком").performScrollTo().performClick()
        compose.onNodeWithText("Перейти к исполнителю").assertIsNotEnabled()
        compose.onNodeWithText("Перейти к альбому").assertIsNotEnabled()
        compose.onNodeWithText("Закрыть", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithTag("full-player").assertExists()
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
        val last = compose.onNodeWithText("Трек 30").assertIsDisplayed().boundsOnUiThread()
        val player = compose.onNodeWithContentDescription("Открыть плеер").assertIsDisplayed()
            .boundsOnUiThread()
        org.junit.Assert.assertTrue("Last track overlaps mini-player", last.bottom <= player.top)
        compose.onNodeWithTag("nav-SEARCH").assertIsDisplayed()
    }

}
