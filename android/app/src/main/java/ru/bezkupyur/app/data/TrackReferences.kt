package ru.bezkupyur.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Only supported, concrete IDs may be used for artist navigation; names are not IDs. */
internal fun ArtistRef.canOpenArtist(): Boolean =
    source == "yandex" && id.isNotBlank() && id.all { it in '0'..'9' }

internal fun Track.navigationArtists(): List<ArtistRef> = artistRefs
    .filter { it.canOpenArtist() }
    .distinctBy { it.source to it.id }

/** Only merge metadata for the same recording, never infer IDs from display names. */
internal fun Track.withReferencesFrom(other: Track): Track {
    if ((originalYandexTrackId ?: id) != (other.originalYandexTrackId ?: other.id)) return this
    return copy(
        artistRefs = (artistRefs + other.artistRefs).distinctBy { it.source to it.id },
        albumRefs = albumRefs.ifEmpty { other.albumRefs }
    )
}

internal fun Track.referencesJson(): JSONObject = JSONObject().apply {
    put("artistRefs", JSONArray().apply {
        artistRefs.forEach { put(JSONObject().put("source", it.source).put("id", it.id).put("name", it.name)) }
    })
    put("albumRefs", JSONArray().apply {
        albumRefs.forEach { put(JSONObject().put("source", it.source).put("id", it.id).put("title", it.title)) }
    })
}

internal fun Track.withReferencesJson(json: JSONObject): Track = copy(
    artistRefs = json.optJSONArray("artistRefs").objects().mapNotNull {
        val id = it.referenceId() ?: return@mapNotNull null
        ArtistRef(source = it.optString("source", "yandex"), id = id, name = it.optString("name"))
    },
    albumRefs = json.optJSONArray("albumRefs").objects().mapNotNull {
        val id = it.referenceId() ?: return@mapNotNull null
        AlbumRef(source = it.optString("source", "yandex"), id = id, title = it.optString("title"))
    }
)

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else
    (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONObject.referenceId(): String? = optString("id").takeIf { it.isNotBlank() && it != "null" }
