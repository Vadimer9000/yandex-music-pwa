package ru.bezkupyur.app

import android.app.Application
import android.os.Looper
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModelStore
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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
import ru.bezkupyur.app.data.AlbumRef
import ru.bezkupyur.app.data.ArtistRef
import ru.bezkupyur.app.data.AppSettings
import ru.bezkupyur.app.data.AuthStore
import ru.bezkupyur.app.data.SettingsStore
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.sortArtistCatalog
import ru.bezkupyur.app.data.SearchArtist
import ru.bezkupyur.app.data.SearchAlbum
import ru.bezkupyur.app.player.PlayNextOrder
import ru.bezkupyur.app.player.WAVE_QUEUE
import ru.bezkupyur.app.player.toMediaItem
import ru.bezkupyur.app.ui.PlayerViewModel

@OptIn(UnstableApi::class)
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PlaybackQueueTest {
    private lateinit var player: ExoPlayer
    private lateinit var vm: PlayerViewModel
    private val models = ViewModelStore()

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val app: Application = RuntimeEnvironment.getApplication()
        SettingsStore(app).settings = AppSettings()
        AuthStore(app).clear()
        player = ExoPlayer.Builder(app).build()
        player.addListener(PlayNextOrder(player))
        vm = PlayerViewModel(app, autoStart = false)
        models.put("queue", vm)
        vm.attachPlayer(player)
    }

    @After fun tearDown() {
        models.clear()
        player.release()
        Dispatchers.resetMain()
    }

    private fun track(id: String) = Track(id, "Track $id", "Artist", durationMs = 60_000)

    private fun queue(vararg ids: String, index: Int = 0, wave: Boolean = false) {
        player.setMediaItems(ids.map { track(it).toMediaItem(wave) }, index, 12_000)
        settle()
    }

    private fun settle() { shadowOf(Looper.getMainLooper()).idle() }
    private fun ids() = vm.state.value.currentQueue.map { it.id }

    @Test fun sortedArtistSelectionKeepsDisplayedOrderInQueue() {
        val tracks = listOf(track("a"), track("b"), track("c")).map {
            it.copy(uncensoredUrls = listOf("https://example.invalid/${it.id}.mp3"))
        }
        val displayed = sortArtistCatalog(tracks, "", 3, mapOf("c" to 3L, "b" to 1L))
        vm.playQueue(displayed, 1)
        settle()
        assertEquals(listOf("c", "b", "a"), ids())
        assertEquals("b", vm.state.value.currentTrack?.id)
    }

    @Test fun ordinaryPlaybackDoesNotStartAutomaticDownload() {
        vm.updateSettings(AppSettings(autoDownload = true))
        // A source allows queue playback without an account. Auto-download would
        // attempt source resolution and report a save error for this unliked track.
        val track = track("ordinary").copy(uncensoredUrls = listOf("https://example.invalid/audio.mp3"))
        vm.playQueue(listOf(track), 0)
        assertEquals("ordinary", vm.state.value.currentTrack?.id)
        assertTrue(vm.state.value.downloadingIds.isEmpty())
        assertFalse(vm.state.value.statusMessage.orEmpty().contains("Не удалось сохранить трек"))
    }

    private fun assertSynchronized() {
        val state = vm.state.value
        assertEquals((0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }, ids())
        assertEquals(if (player.mediaItemCount == 0) -1 else player.currentMediaItemIndex, state.currentIndex)
        assertEquals(player.currentMediaItem?.mediaId, state.currentTrack?.id)
        assertEquals(player.shuffleModeEnabled, state.shuffleEnabled)
        assertEquals(player.repeatMode, state.repeatMode)
        assertEquals(player.hasNextMediaItem(), state.hasNextTrack)
        assertEquals(player.hasPreviousMediaItem(), state.hasPreviousTrack)
        assertEquals(player.currentPosition, vm.progress.value.positionMs)
    }

    @Test fun trackReferencesSurviveControllerSynchronizationAndTransitions() {
        val artists = listOf(ArtistRef(id = "7", name = "Artist"), ArtistRef(id = "8", name = "Guest"))
        val albums = listOf(AlbumRef(id = "55", title = "Record"))
        val original = track("a").copy(artistRefs = artists, albumRefs = albums,
            originalYandexTrackId = "99", rotorBatchId = "batch")
        player.setMediaItems(listOf(original.toMediaItem(true), track("b").toMediaItem()), 0, 12_000)
        settle()
        assertEquals(artists, vm.state.value.currentTrack?.artistRefs)
        assertEquals(albums, vm.state.value.currentTrack?.albumRefs)
        vm.playNext()
        settle()
        assertTrue(vm.state.value.currentTrack!!.artistRefs.isEmpty())
        vm.selectQueueItem(0)
        settle()
        assertEquals(artists, vm.state.value.currentTrack?.artistRefs)
        assertEquals("99", vm.state.value.currentTrack?.originalYandexTrackId)
        assertEquals("batch", vm.state.value.currentTrack?.rotorBatchId)
        assertSynchronized()
    }

    @Test fun entityNavigationPreservesQueuePositionAndPlaybackIntent() {
        queue("a", "b", "a", index = 1)
        val artist = SearchArtist(ArtistRef(id = "7", name = "Artist"))
        val album = SearchAlbum(AlbumRef(id = "55", title = "Album"))
        listOf(true, false).forEach { playing ->
            player.playWhenReady = playing
            settle()
            listOf<() -> Unit>({ vm.openArtist(artist) }, { vm.openAlbum(album) },
                { vm.closeAlbum() }, { vm.closeArtist() }).forEach { navigate ->
                navigate()
                settle()
                assertEquals(listOf("a", "b", "a"), ids())
                assertEquals(1, player.currentMediaItemIndex)
                assertEquals(12_000L, player.currentPosition)
                assertEquals(playing, player.playWhenReady)
                assertSynchronized()
            }
        }
    }

    @Test fun switchingArtistFromAlbumClearsPreviousEntityAndKeepsSearchAndPlayback() {
        queue("a", "b", "a", index = 1)
        vm.search("сохранённый запрос") // No account: no network request.
        val first = SearchArtist(ArtistRef(id = "7", name = "First"))
        val second = SearchArtist(ArtistRef(id = "8", name = "Second"))
        vm.openArtist(first)
        vm.openAlbum(SearchAlbum(AlbumRef(id = "55", title = "Album")))
        vm.openArtist(second)
        settle()
        val state = vm.state.value
        assertEquals(second, state.selectedArtist)
        assertNull(state.selectedAlbum)
        assertNull(state.albumError)
        assertTrue(state.albumTracks.isEmpty())
        assertTrue(state.albumVolumes.isEmpty())
        assertTrue(state.artistAllTracks.isEmpty())
        assertEquals(-1, state.artistTracksPage)
        assertFalse(state.artistTracksHasMore)
        assertFalse(state.artistSourceRanked)
        assertEquals("сохранённый запрос", state.searchQuery)
        assertEquals(listOf("a", "b", "a"), ids())
        assertEquals(1, player.currentMediaItemIndex)
        assertEquals(12_000L, player.currentPosition)
        vm.closeArtist()
        assertNull(vm.state.value.selectedArtist)
        assertEquals("сохранённый запрос", vm.state.value.searchQuery)
        assertSynchronized()
    }

    @Test fun enqueueIntoEmptyQueueStartsSingleTrack() {
        vm.enqueue(track("first").copy(uncensoredUrls = listOf("https://unused.invalid/audio.mp3")))
        assertEquals(listOf("first"), ids())
        assertEquals(0, vm.state.value.currentIndex)
        assertEquals("first", vm.state.value.currentTrack?.id)
        assertTrue(player.playWhenReady)
        assertSynchronized()
    }

    @Test fun insertionAndAppendPreservePositionAndDuplicateOccurrences() {
        queue("a", "b", "a", index = 1)
        vm.enqueue(track("a"), playNext = true)
        vm.enqueue(track("z"))
        assertEquals(listOf("a", "b", "a", "a", "z"), ids())
        assertEquals(1, vm.state.value.currentIndex)
        assertEquals(12_000L, vm.progress.value.positionMs)
        vm.playNext()
        assertEquals(2, vm.state.value.currentIndex)
        assertSynchronized()
    }

    @Test fun movingAndRemovingUseOccurrenceIndicesAndKeepCurrentPosition() {
        queue("a", "b", "a", "c", index = 2)
        vm.moveQueueItem(2, 0)
        assertEquals(listOf("a", "a", "b", "c"), ids())
        assertEquals(0, vm.state.value.currentIndex)
        vm.removeQueueItem(1)
        assertEquals(listOf("a", "b", "c"), ids())
        assertEquals(12_000L, vm.progress.value.positionMs)
        vm.moveQueueItem(2, 0)
        assertEquals(1, vm.state.value.currentIndex)
        vm.removeQueueItem(0)
        assertEquals(0, vm.state.value.currentIndex)
        assertEquals(12_000L, vm.progress.value.positionMs)
        assertSynchronized()
    }

    @Test fun removingCurrentChoosesSuccessorThenPredecessorThenClears() {
        queue("a", "b", "c", index = 1)
        vm.removeQueueItem(1)
        assertEquals("c", vm.state.value.currentTrack?.id)
        assertEquals(0L, vm.progress.value.positionMs)
        vm.removeQueueItem(1)
        assertEquals("a", vm.state.value.currentTrack?.id)
        vm.removeQueueItem(0)
        assertNull(vm.state.value.currentTrack)
        assertEquals(-1, vm.state.value.currentIndex)
        assertFalse(vm.state.value.isPlaying)
        assertFalse(vm.state.value.isLoadingTrack)
        assertSynchronized()
    }

    @Test fun invalidIndicesAndEmptyTransportAreNoOps() {
        vm.playQueue(emptyList(), 0)
        vm.selectQueueItem(-1)
        vm.removeQueueItem(0)
        vm.moveQueueItem(0, 1)
        vm.playNext()
        vm.swipePreviousTrack()
        assertTrue(ids().isEmpty())
        queue("a", "b")
        vm.selectQueueItem(2)
        vm.removeQueueItem(-1)
        vm.removeQueueItem(2)
        vm.moveQueueItem(0, 2)
        vm.moveQueueItem(0, 0)
        assertEquals(listOf("a", "b"), ids())
        assertEquals(12_000L, vm.progress.value.positionMs)
        assertSynchronized()
    }

    @Test fun previousButtonRestartsWhileSwipeSelectsPreviousOccurrence() {
        queue("a", "b", "c", index = 1)
        vm.playPrevious()
        assertEquals("b", vm.state.value.currentTrack?.id)
        assertEquals(0L, vm.progress.value.positionMs)
        vm.swipePreviousTrack()
        assertEquals("a", vm.state.value.currentTrack?.id)
        assertSynchronized()
    }

    @Test fun repeatCycleAndExternalModeChangesUpdateNavigation() {
        queue("a", "b", index = 1)
        assertFalse(vm.state.value.hasNextTrack)
        vm.cycleRepeat()
        assertEquals(Player.REPEAT_MODE_ALL, vm.state.value.repeatMode)
        assertTrue(vm.state.value.hasNextTrack)
        vm.playNext()
        assertEquals(0, vm.state.value.currentIndex)
        vm.cycleRepeat()
        assertEquals(Player.REPEAT_MODE_ONE, vm.state.value.repeatMode)
        vm.playNext() // Manual next ignores repeat-one, as Media3 specifies.
        assertEquals(1, vm.state.value.currentIndex)
        vm.cycleRepeat()
        assertEquals(Player.REPEAT_MODE_OFF, vm.state.value.repeatMode)
        player.repeatMode = Player.REPEAT_MODE_ALL
        player.shuffleModeEnabled = true
        settle()
        assertSynchronized()
        assertTrue(vm.state.value.shuffleEnabled)
    }

    @Test fun playNextHasPriorityWithShuffleWithoutRestartingCurrent() {
        queue("a", "b", "c", index = 1)
        player.setShuffleOrder(DefaultShuffleOrder(intArrayOf(2, 1, 0), 7L))
        vm.toggleShuffle()
        vm.enqueue(track("x"), playNext = true)
        vm.enqueue(track("y"), playNext = true)
        assertTrue(player.shuffleModeEnabled)
        assertEquals("b", player.currentMediaItem?.mediaId)
        assertEquals(12_000L, player.currentPosition)
        vm.playNext()
        assertEquals("y", player.currentMediaItem?.mediaId)
        vm.playNext()
        assertEquals("x", player.currentMediaItem?.mediaId)
        vm.toggleShuffle()
        assertFalse(vm.state.value.shuffleEnabled)
        assertEquals(listOf("a", "b", "y", "x", "c"), ids())
        assertSynchronized()
    }

    @Test fun selectingOccurrenceSeeksWithoutReplacingTimelineOrModes() {
        queue("a", "b", "a")
        vm.toggleShuffle()
        vm.cycleRepeat()
        val timeline = player.currentTimeline
        vm.selectQueueItem(2)
        assertEquals(timeline, player.currentTimeline)
        assertEquals(2, vm.state.value.currentIndex)
        assertEquals("a", vm.state.value.currentTrack?.id)
        assertTrue(vm.state.value.shuffleEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, vm.state.value.repeatMode)
        assertSynchronized()
    }

    @Test fun shuffledNavigationUsesPlaybackOrderAtPhysicalQueueEdges() {
        queue("a", "b", "c", index = 2)
        player.setShuffleOrder(DefaultShuffleOrder(intArrayOf(2, 0, 1), 7L))
        vm.toggleShuffle()
        assertTrue(vm.state.value.hasNextTrack)
        assertFalse(vm.state.value.hasPreviousTrack)
        vm.playNext()
        assertEquals(0, vm.state.value.currentIndex)
        assertTrue(vm.state.value.hasPreviousTrack)
        vm.swipePreviousTrack()
        assertEquals(2, vm.state.value.currentIndex)
        assertSynchronized()
    }

    @Test fun singleItemRepeatWrapsOnlyForRepeatAll() {
        queue("a")
        vm.playNext()
        assertEquals(12_000L, vm.progress.value.positionMs)
        vm.cycleRepeat()
        assertTrue(vm.state.value.hasNextTrack)
        vm.playNext()
        assertEquals(0L, vm.progress.value.positionMs)
        vm.cycleRepeat()
        assertFalse(vm.state.value.hasNextTrack)
        assertSynchronized()
    }

    @Test fun offlineRejectsUnsavedInsertionsIncludingEmptyQueue() {
        vm.updateSettings(AppSettings(offlineMode = true))
        vm.enqueue(track("missing"))
        assertTrue(ids().isEmpty())
        assertTrue(vm.state.value.statusMessage!!.contains("сохранённые"))
        queue("a", "b")
        vm.enqueue(track("missing"), playNext = true)
        assertEquals(listOf("a", "b"), ids())
        assertSynchronized()
    }

    @Test fun manualInsertionInWaveDoesNotBecomeRadioFeedbackTrack() {
        queue("a", "b", wave = true)
        vm.enqueue(track("manual"), playNext = true)
        assertTrue(vm.state.value.isWaveQueue)
        assertFalse(player.getMediaItemAt(1).mediaMetadata.extras!!.getBoolean(WAVE_QUEUE))
        vm.playNext()
        assertFalse(vm.state.value.isWaveQueue)
        vm.playNext()
        assertTrue(vm.state.value.isWaveQueue)
        assertSynchronized()
    }
}
