package ru.bezkupyur.app
import org.junit.Assert.*
import org.junit.Test
import ru.bezkupyur.app.data.*
import okhttp3.HttpUrl.Companion.toHttpUrl
class WaveRotorTest {
    @Test fun tracksUrl() {
        val url = WaveRotor.tracksUrl("https://example.org", "track:12", "34:56").toHttpUrl()
        assertEquals("true", url.queryParameter("settings2"))
        assertEquals("34:56", url.queryParameter("queue"))
        assertEquals(listOf("rotor", "station", "track:12", "tracks"), url.pathSegments)
    }
    @Test fun feedbackJson() {
        assertEquals("{\"type\":\"skip\",\"timestamp\":42,\"trackId\":\"12\",\"totalPlayedSeconds\":3.5}", WaveRotor.feedback("skip", "12", 3.5, 42))
    }
    @Test fun settingsJson() {
        assertEquals("{\"diversity\":\"discover\",\"moodEnergy\":\"calm\",\"language\":\"russian\"}", WaveRotor.settingsJson(WaveSettings("discover", "calm", "russian")))
    }
    @Test fun replacementAndDeduplication() {
        val original = Track("12", "Song", "Artist", rotorBatchId = "batch")
        val replacement = WaveRotor.preserveOriginal(original, original.copy(id = "local"))
        assertEquals("12", replacement.originalYandexTrackId)
        assertEquals("batch", replacement.rotorBatchId)
        assertEquals(listOf(replacement), WaveRotor.append(listOf(replacement), listOf(original, replacement)))
        val next = original.copy(id = "13")
        assertEquals(listOf(replacement, next), WaveRotor.append(listOf(replacement), listOf(next, next)))
    }
}
