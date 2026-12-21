package ru.bezkupyur.app.data

import okhttp3.HttpUrl.Companion.toHttpUrl

data class WaveSettings(val diversity: String = "default", val moodEnergy: String = "all", val language: String = "any") {
    init {
        require(diversity in listOf("favorite", "discover", "popular", "default"))
        require(moodEnergy in listOf("active", "fun", "calm", "sad", "all"))
        require(language in listOf("russian", "not-russian", "without-words", "any"))
    }
    fun parameters() = mapOf("diversity" to diversity, "moodEnergy" to moodEnergy, "language" to language)
}
data class WaveStation(val id: String = "user:onyourwave", val title: String = "Моя волна", val batchId: String? = null, val settings: WaveSettings = WaveSettings())
data class WaveBatch(val batchId: String?, val tracks: List<Track>)
object WaveRotor {
    fun trackStation(trackId: String): String {
        require(trackId.isNotBlank())
        return "track:$trackId"
    }
    fun artistStation(artistId: String): String {
        require(artistId.isNotBlank() && artistId.all(Char::isDigit))
        return "artist:$artistId"
    }
    fun tracksUrl(base: String, station: String, queue: String? = null): String =
        base.toHttpUrl().newBuilder().addPathSegment("rotor").addPathSegment("station")
            .addPathSegment(station).addPathSegment("tracks").addQueryParameter("settings2", "true")
            .apply { queue?.let { addQueryParameter("queue", it) } }.build().toString()
    fun feedback(type: String, trackId: String? = null, seconds: Double = 0.0, timestamp: Long = System.currentTimeMillis() / 1000): String {
        require(type in listOf("radioStarted", "trackStarted", "trackFinished", "skip", "like", "dislike"))
        require(trackId == null || trackId.all { it.isDigit() || it == ':' })
        val safeSeconds = if (seconds.isFinite()) seconds.coerceAtLeast(0.0) else 0.0
        return "{\"type\":\"$type\",\"timestamp\":$timestamp" +
            (trackId?.let { ",\"trackId\":\"$it\"" } ?: "") +
            (if (type == "skip" || type == "trackFinished") ",\"totalPlayedSeconds\":$safeSeconds" else "") + "}"
    }
    fun settingsJson(settings: WaveSettings): String =
        "{\"diversity\":\"${settings.diversity}\",\"moodEnergy\":\"${settings.moodEnergy}\",\"language\":\"${settings.language}\"}"
    fun preserveOriginal(original: Track, replacement: Track) = replacement.copy(
        originalYandexTrackId = original.originalYandexTrackId ?: original.id, rotorBatchId = original.rotorBatchId,
        artistRefs = original.artistRefs.ifEmpty { replacement.artistRefs },
        albumRefs = original.albumRefs.ifEmpty { replacement.albumRefs })
    fun append(existing: List<Track>, incoming: List<Track>): List<Track> {
        val ids = existing.map { it.originalYandexTrackId ?: it.id }.toMutableSet()
        val playable = existing.map { it.id }.toMutableSet()
        return existing + incoming.filter {
            val originalId = it.originalYandexTrackId ?: it.id
            if (originalId in ids || it.id in playable) false else {
                ids.add(originalId)
                playable.add(it.id)
                true
            }
        }
    }
}
