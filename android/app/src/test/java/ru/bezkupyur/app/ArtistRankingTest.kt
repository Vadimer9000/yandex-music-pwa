package ru.bezkupyur.app

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.rankArtistTracks

class ArtistRankingTest {
    private val first = Track("1", "First", "Artist")
    private val second = Track("2", "Second", "Artist")

    @Test fun sourceRankingTakesPriorityOverLocalListens() {
        assertEquals(listOf(first, second), rankArtistTracks(listOf(first, second), true, mapOf("2" to 99L)))
    }

    @Test fun missingSourceRankingUsesListensAndStableTies() {
        val third = Track("3", "Third", "Artist")
        assertEquals(listOf(second, first, third),
            rankArtistTracks(listOf(first, second, third), false, mapOf("2" to 2L)))
    }

    @Test fun replacementsShareCanonicalIdAndDuplicatesAreRemoved() {
        val replacement = second.copy(id = "local", originalYandexTrackId = "2")
        assertEquals(listOf(replacement, first),
            rankArtistTracks(listOf(first, replacement, second), false, mapOf("2" to 5L)))
    }
}
