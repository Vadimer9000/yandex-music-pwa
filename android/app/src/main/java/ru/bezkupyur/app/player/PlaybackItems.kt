package ru.bezkupyur.app.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.ThumbRating
import org.json.JSONObject
import ru.bezkupyur.app.data.Track
import ru.bezkupyur.app.data.referencesJson
import ru.bezkupyur.app.data.withReferencesJson

internal const val WAVE_QUEUE = "wave_queue"
internal const val PLAYBACK_SOURCE = "playback_source"
private const val AUDIO_URLS = "audio_urls"

internal fun Track.toMediaItem(wave: Boolean = false, source: String? = null): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(Uri.Builder().scheme("bezkupyur").authority("track").appendPath(id).build())
    .setMediaMetadata(MediaMetadata.Builder()
        .setTitle(title).setArtist(artists)
        .setUserRating(ThumbRating(isLiked))
        .setAlbumTitle(if (isUncensored) "Без купюр" else "Яндекс Музыка")
        .apply { coverUrl?.let { setArtworkUri(Uri.parse(it)) } }
        .setExtras(Bundle().apply {
            putBoolean(WAVE_QUEUE, wave)
            if (!source.isNullOrBlank()) putString(PLAYBACK_SOURCE, source)
            putString("track_references", referencesJson().toString())
            putString("original_yandex_id", originalYandexTrackId)
            putString("rotor_batch_id", rotorBatchId)
            putBoolean("uncensored", isUncensored)
            putLong("duration_ms", durationMs)
            putLong("catalog_added_at_ms", catalogAddedAtMs)
            putStringArrayList(AUDIO_URLS, ArrayList(uncensoredUrls))
        }).build())
    .build()

internal fun MediaItem.toTrack(): Track = Track(
    id = mediaId,
    isLiked = (mediaMetadata.userRating as? ThumbRating)?.isThumbsUp == true,
    originalYandexTrackId = mediaMetadata.extras?.getString("original_yandex_id"),
    rotorBatchId = mediaMetadata.extras?.getString("rotor_batch_id"),
    title = mediaMetadata.title?.toString().orEmpty(),
    artists = mediaMetadata.artist?.toString().orEmpty(),
    durationMs = mediaMetadata.extras?.getLong("duration_ms") ?: 0L,
    coverUrl = mediaMetadata.artworkUri?.toString(),
    isUncensored = mediaMetadata.extras?.getBoolean("uncensored") == true,
    uncensoredUrls = mediaMetadata.extras?.getStringArrayList(AUDIO_URLS)?.toList().orEmpty(),
    catalogAddedAtMs = mediaMetadata.extras?.getLong("catalog_added_at_ms") ?: 0L
).withReferencesJson(runCatching {
    JSONObject(mediaMetadata.extras?.getString("track_references") ?: "{}")
}.getOrDefault(JSONObject()))
