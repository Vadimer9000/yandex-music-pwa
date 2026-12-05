package ru.bezkupyur.app.data

data class Track(
    val id: String,
    val title: String,
    val artists: String,
    val durationMs: Long = 0L,
    val coverUrl: String? = null,
    val isUncensored: Boolean = false,
    val uncensoredUrls: List<String> = emptyList(),
    val isLiked: Boolean = false,
    val isDownloaded: Boolean = false,
    val sourceTag: String = "",
    val originalYandexTrackId: String? = null,
    val rotorBatchId: String? = null,
    val catalogAddedAtMs: Long = 0L,
    val artistRefs: List<ArtistRef> = emptyList(),
    val albumRefs: List<AlbumRef> = emptyList()
)

enum class SearchSection { TRACKS, ARTISTS, ALBUMS }

data class ArtistRef(
    val source: String = "yandex",
    val id: String,
    val name: String
)

data class AlbumRef(
    val source: String = "yandex",
    val id: String,
    val title: String
)

data class SearchArtist(
    val ref: ArtistRef,
    val coverUrl: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val trackCount: Int? = null,
    val directAlbumCount: Int? = null,
    val compilationCount: Int? = null,
    val likesCount: Int? = null,
    val various: Boolean = false,
    val isLiked: Boolean = false,
    val similarArtists: List<ArtistRef> = emptyList()
)

data class ArtistOverview(
    val artist: SearchArtist,
    val popularTracks: List<Track>,
    val sourceRanked: Boolean
)

/** Source order is authoritative; local counts only rank an unranked catalog response. */
fun rankArtistTracks(tracks: List<Track>, sourceRanked: Boolean, plays: Map<String, Long>): List<Track> {
    val unique = tracks.distinctBy { it.originalYandexTrackId ?: it.id }
    return if (sourceRanked) unique else unique.sortedByDescending { plays[it.originalYandexTrackId ?: it.id] ?: 0L }
}

data class SearchAlbum(
    val ref: AlbumRef,
    val artists: List<ArtistRef> = emptyList(),
    val coverUrl: String? = null,
    val year: Int? = null,
    val type: String? = null,
    val releaseDate: String? = null,
    val genre: String? = null,
    val trackCount: Int? = null,
    val isCompilation: Boolean = false,
    val isLiked: Boolean = false
)

data class AlbumVolume(val number: Int, val tracks: List<Track>)

data class AlbumOverview(
    val album: SearchAlbum,
    val tracks: List<Track>,
    val volumes: List<AlbumVolume> = emptyList()
)

data class TrackLyrics(
    val trackId: String,
    val text: String,
    val format: String? = null
)

data class SearchPage<T>(
    val items: List<T>,
    val page: Int,
    val total: Int? = null,
    val hasNextPage: Boolean = false
)

data class CatalogSearchPage(
    val tracks: SearchPage<Track>? = null,
    val artists: SearchPage<SearchArtist>? = null,
    val albums: SearchPage<SearchAlbum>? = null
)

data class PlaylistItem(
    val uid: String,
    val kind: String,
    val title: String,
    val trackCount: Int,
    val coverUrl: String? = null,
    val revision: Long = 0L
)

data class AccountInfo(
    val uid: String,
    val login: String,
    val displayName: String,
    val hasPlus: Boolean
)
