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
    val catalogAddedAtMs: Long = 0L
)

data class PlaylistItem(
    val uid: String,
    val kind: String,
    val title: String,
    val trackCount: Int,
    val coverUrl: String? = null
)

data class AccountInfo(
    val uid: String,
    val login: String,
    val displayName: String,
    val hasPlus: Boolean
)
