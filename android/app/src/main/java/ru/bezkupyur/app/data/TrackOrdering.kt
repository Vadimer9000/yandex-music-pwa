package ru.bezkupyur.app.data

import java.util.Locale

/** Local matches join only the final server page, so they cannot displace later results. */
fun mergeSearchTracks(
    previous: List<Track>,
    page: List<Track>,
    local: List<Track>,
    hasNextPage: Boolean
): List<Track> = (previous + page + if (hasNextPage) emptyList() else local)
    .distinctBy { it.originalYandexTrackId ?: it.id }

/** The full catalog never borrows the asynchronously loaded popular prefix. */
fun sortArtistCatalog(
    tracks: List<Track>,
    query: String,
    mode: Int,
    listenCounts: Map<String, Long>
): List<Track> {
    val matching = tracks.distinctBy { it.originalYandexTrackId ?: it.id }.filter {
        query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) ||
            it.artists.contains(query.trim(), ignoreCase = true)
    }
    return when (mode) {
        1 -> matching.sortedWith(compareBy<Track> { it.title.lowercase(Locale.ROOT) }
            .thenBy { it.artists.lowercase(Locale.ROOT) })
        2 -> matching.sortedBy { it.durationMs }
        3 -> matching.sortedByDescending { listenCounts[it.originalYandexTrackId ?: it.id] ?: 0L }
        else -> matching
    }
}
