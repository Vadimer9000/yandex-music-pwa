package ru.bezkupyur.app

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Config
import ru.bezkupyur.app.ui.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "w480dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignSystemTest {
    @get:Rule val compose = createComposeRule()

    @Test fun screenHeadingsUseThemeForegroundAcrossRoutes() {
        val mode = mutableStateOf(ru.bezkupyur.app.data.ThemeMode.DARK)
        val screen = mutableStateOf(MainUiState())
        var expected = androidx.compose.ui.graphics.Color.Unspecified
        val models = androidx.lifecycle.ViewModelStore()
        lateinit var vm: PlayerViewModel
        compose.runOnIdle {
            vm = PlayerViewModel(org.robolectric.RuntimeEnvironment.getApplication(), autoStart = false)
            models.put("player", vm)
        }
        try {
            compose.setContent {
                MusicTheme(mode.value) {
                    expected = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
                    Box(Modifier.requiredWidth(320.dp)) { AppScreen(screen.value, vm) }
                }
            }
            val routes = AppTab.entries.map { MainUiState(activeTab = it) } + listOf(
                MainUiState(selectedArtist = ru.bezkupyur.app.data.SearchArtist(
                    ru.bezkupyur.app.data.ArtistRef(id = "artist", name = "Исполнитель"))),
                MainUiState(selectedAlbum = ru.bezkupyur.app.data.SearchAlbum(
                    ru.bezkupyur.app.data.AlbumRef(id = "album", title = "Альбом")))
            )
            for (theme in listOf(ru.bezkupyur.app.data.ThemeMode.DARK, ru.bezkupyur.app.data.ThemeMode.LIGHT)) {
                for (route in routes) {
                    compose.runOnIdle { mode.value = theme; screen.value = route }
                    val layouts = mutableListOf<TextLayoutResult>()
                    compose.onNodeWithTag("screen-title").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                    assertEquals("Heading foreground for $theme / ${route.activeTab}",
                        expected, layouts.single().layoutInput.style.color)
                }
            }
        } finally {
            compose.runOnIdle { models.clear() }
        }
    }

    @Test fun manualLoginRequiresNonBlankToken() {
        compose.setContent {
            MusicTheme { YandexAuthDialog(onToken = {}, onDismiss = {}) }
        }
        if (compose.onAllNodesWithText("Токен вручную").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Токен вручную").performClick()
        }
        compose.onNodeWithText("Войти").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("test-oauth-token")
        compose.onNodeWithText("Войти").assertIsEnabled()
    }

    @Test fun navigationLabelsFitNarrowWidthsAndLargeFonts() {
        var width by mutableStateOf(360)
        var scale by mutableFloatStateOf(1f)
        var selected by mutableStateOf(AppTab.WAVE)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                MusicTheme { Box(Modifier.requiredWidth(width.dp)) { PrimaryNavigation(selected) { selected = it } } }
            }
        }
        for (testWidth in listOf(320, 360, 480)) {
            for (testScale in listOf(1f, 1.3f, 2f)) {
                compose.runOnIdle { width = testWidth; scale = testScale }
                for (tab in listOf(AppTab.WAVE, AppTab.MY, AppTab.SEARCH, AppTab.UNCENSORED)) {
                    val results = mutableListOf<TextLayoutResult>()
                    compose.onNodeWithText(tab.title, useUnmergedTree = true)
                        .assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
                    assertTrue("Missing text layout", results.isNotEmpty())
                    val layout = results.single()
                    assertFalse("${tab.title}: overflow at ${testWidth}dp / $testScale; size=${layout.size}, " +
                        "width=${layout.didOverflowWidth}, height=${layout.didOverflowHeight}, " +
                        "intrinsic=${layout.multiParagraph.maxIntrinsicWidth}, textHeight=${layout.multiParagraph.height}, " +
                        "style=${layout.layoutInput.style}", layout.hasVisualOverflow)
                    assertEquals(1, results.single().lineCount)
                    compose.onNodeWithTag("nav-${tab.name}").performClick().assertIsSelected()
                    compose.runOnIdle { assertEquals(tab, selected) }
                }
            }
        }
        compose.runOnIdle { selected = AppTab.OFFLINE }
        compose.onNodeWithTag("nav-MY").assertIsSelected()
    }

    @Test fun catalogNavigationCanBeHiddenAndRestored() {
        var visible by mutableStateOf(true)
        var selected by mutableStateOf(AppTab.WAVE)
        compose.setContent {
            MusicTheme { PrimaryNavigation(selected, visible) { selected = it } }
        }
        compose.onNodeWithTag("nav-UNCENSORED").assertExists()
        compose.runOnIdle { visible = false }
        compose.onNodeWithTag("nav-UNCENSORED").assertDoesNotExist()
        for (tab in listOf(AppTab.WAVE, AppTab.MY, AppTab.SEARCH)) {
            compose.onNodeWithTag("nav-${tab.name}").performClick().assertIsSelected()
        }
        compose.runOnIdle { visible = true }
        compose.onNodeWithTag("nav-UNCENSORED").performClick().assertIsSelected()
    }

    @Test fun scrubberSeeksWithAccessibleActionAndRespectsDisabledState() {
        var position by mutableFloatStateOf(20f)
        var enabled by mutableStateOf(true)
        var committed = 0
        compose.setContent {
            MusicTheme {
                PlaybackScrubber(position, { position = it }, { committed++ }, enabled, 0f..100f)
            }
        }
        compose.onNodeWithContentDescription("Позиция воспроизведения")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(75f) }
        compose.runOnIdle {
            assertEquals(75f, position, 0.01f)
            assertEquals(1, committed)
            enabled = false
        }
        compose.onNodeWithContentDescription("Позиция воспроизведения").assertIsNotEnabled()
    }

    @Test fun dominantColorUsesActualCoverAndDoesNotRecycleSharedBitmap() {
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(192, 48, 64))
            assertEquals(Color.rgb(192, 48, 64), dominantArtworkColor(bitmap))
            assertFalse(bitmap.isRecycled)
            bitmap.eraseColor(Color.rgb(32, 96, 192))
            assertEquals(Color.rgb(32, 96, 192), dominantArtworkColor(bitmap))
        } finally { bitmap.recycle() }
    }

    @Test fun entireCatalogScrollsAboveMiniPlayerAndHidesUnknownDuration() {
        val tracks = (1..1672).map { index -> ru.bezkupyur.app.data.Track(
            "$index", "Запись ${index.toString().padStart(4, '0')}", "Исполнитель",
            durationMs = if (index == 1672) 0 else 183000, isUncensored = true)
        }
        val models = androidx.lifecycle.ViewModelStore()
        lateinit var vm: PlayerViewModel
        compose.runOnIdle {
            vm = PlayerViewModel(org.robolectric.RuntimeEnvironment.getApplication(), autoStart = false)
            models.put("player", vm)
        }
        try {
            compose.setContent {
                MusicTheme {
                    AppScreen(MainUiState(activeTab = AppTab.UNCENSORED,
                        settings = ru.bezkupyur.app.data.AppSettings(showUncensoredTab = true),
                        uncensoredCount = tracks.size, uncensoredList = tracks,
                        currentTrack = tracks.first(), currentQueue = tracks, currentIndex = 0), vm)
                }
            }
            compose.onNodeWithText("1672 трека · 0 баз").assertIsDisplayed()
            // Only the navigation and page title remain; catalog rows carry no redundant badge.
            compose.onAllNodesWithText("Без купюр", useUnmergedTree = true).assertCountEquals(2)
            compose.onNodeWithText("По исполнителю").performScrollTo().assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText("По исполнителю").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals(1, layouts.single().lineCount)
            assertFalse(layouts.single().hasVisualOverflow)
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
                .performScrollToIndex(1671)
            val last = compose.onNodeWithText("Запись 1672").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val player = compose.onNodeWithContentDescription("Открыть плеер").fetchSemanticsNode().boundsInRoot
            assertTrue("Last track overlaps mini-player", last.bottom <= player.top)
            compose.onNodeWithText("-").assertDoesNotExist()
            compose.onNodeWithText("—").assertDoesNotExist()
        } finally {
            compose.runOnIdle { models.clear() }
        }
    }

    @Test fun searchLoadingPlaceholderUsesOnlyTheResultsScrollContainer() {
        val models = androidx.lifecycle.ViewModelStore()
        lateinit var vm: PlayerViewModel
        compose.runOnIdle {
            vm = PlayerViewModel(org.robolectric.RuntimeEnvironment.getApplication(), autoStart = false)
            models.put("player", vm)
        }
        try {
            compose.setContent {
                MusicTheme {
                    AppScreen(MainUiState(activeTab = AppTab.SEARCH,
                        searchQuery = "unavailable song", isLoadingList = true), vm)
                }
            }
            compose.onNodeWithContentDescription("Загрузка треков").assertIsDisplayed()
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
                .assertCountEquals(1)
            compose.onNodeWithTag("nav-MY").assertIsDisplayed().performClick()
            compose.runOnIdle { assertEquals(AppTab.MY, vm.state.value.activeTab) }
        } finally {
            compose.runOnIdle { models.clear() }
        }
    }

    @Test fun dominantColorRejectsMarginsAndFallsBackForEmptyCover() {
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            for (x in 0..15) for (y in 0..15) bitmap.setPixel(x, y, Color.rgb(64, 144, 96))
            assertEquals(Color.rgb(64, 144, 96), dominantArtworkColor(bitmap))
            for (empty in listOf(Color.BLACK, Color.WHITE, Color.TRANSPARENT)) {
                bitmap.eraseColor(empty)
                assertEquals(0xFF41414D.toInt(), dominantArtworkColor(bitmap))
            }
        } finally { bitmap.recycle() }
    }
}
