package ru.bezkupyur.app

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.mergeSearchTracks
import ru.bezkupyur.app.data.sortArtistCatalog

class TrackOrderingTest {
    private val a = Track("a", "Alpha", "Artist", durationMs = 300L)
    private val b = Track("b", "Beta", "Artist", durationMs = 100L)
    private val c = Track("c", "Gamma", "Artist", durationMs = 100L)
    private val d = Track("d", "Delta", "Artist")

    @Test fun localMatchesCannotDisplaceLaterServerPages() {
        val local = listOf(d.copy(id = "replacement", originalYandexTrackId = "d"), a)
        val first = mergeSearchTracks(emptyList(), listOf(a, b), local, true)
        assertEquals(listOf(a, b), first)
        assertEquals(listOf(a, b, c, d), mergeSearchTracks(first, listOf(c, d), local, false))
    }

    @Test fun localOnlyResultsJoinAfterServerResultsAndCanonicalDuplicatesKeepFirst() {
        val replacement = a.copy(id = "replacement", originalYandexTrackId = "a")
        assertEquals(listOf(a, b, d), mergeSearchTracks(listOf(a), listOf(replacement, b), listOf(d), false))
        assertEquals(listOf(d), mergeSearchTracks(emptyList(), emptyList(), listOf(d), false))
    }

    @Test fun catalogOrderAndStableTiesSurviveFilteringAndPagination() {
        val tracks = listOf(c, a, b)
        assertEquals(tracks, sortArtistCatalog(tracks, " Artist ", 0, mapOf("b" to 99L)))
        assertEquals(tracks + d, sortArtistCatalog(tracks + d, "", 0, emptyMap()))
        assertEquals(listOf(c, b, a), sortArtistCatalog(tracks, "", 2, emptyMap()))
        assertEquals(listOf(b, c, a), sortArtistCatalog(tracks, "", 3, mapOf("b" to 1L)))
        assertEquals(listOf(a, b, c), sortArtistCatalog(tracks, "", 1, emptyMap()))
    }
}
