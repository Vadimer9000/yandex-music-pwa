package ru.bezkupyur.app.data

import java.net.URI
import java.util.Locale

data class YandexTrackLink(val trackId: String, val albumId: String? = null) {
    companion object {
        private val hosts = setOf(
            "music.yandex.ru", "music.yandex.com", "music.yandex.kz",
            "music.yandex.by", "music.yandex.uz"
        )
        private val urls = Regex("""https?://[^\s<>"\\]+""", RegexOption.IGNORE_CASE)
        private val path = Regex("""/(?:album/([0-9]+)/)?track/([0-9]+)/?""")

        fun parse(text: String): YandexTrackLink? = urls.findAll(text).firstNotNullOfOrNull { match ->
            val uri = parseAllowedUri(match.value) ?: return@firstNotNullOfOrNull null
            val parts = path.matchEntire(uri.rawPath.orEmpty()) ?: return@firstNotNullOfOrNull null
            YandexTrackLink(parts.groupValues[2], parts.groupValues[1].ifEmpty { null })
        }

        internal fun parseAllowedUri(rawUrl: String): URI? {
            val uri = runCatching { URI(rawUrl.trimEnd('.', ',', ';', '!', ')', ']')) }.getOrNull()
                ?: return null
            if (uri.host?.lowercase(Locale.ROOT) !in hosts || uri.userInfo != null ||
                (uri.port != -1 && uri.port != 443 && uri.port != 80)
            ) return null
            return uri
        }

        internal fun allUrls(text: String): Sequence<URI> =
            urls.findAll(text).mapNotNull { parseAllowedUri(it.value) }
    }
}

sealed interface YandexMusicLink {
    data class Track(val trackId: String, val albumId: String? = null) : YandexMusicLink
    data class Album(val albumId: String) : YandexMusicLink
    data class Artist(val artistId: String) : YandexMusicLink

    companion object {
        private val trackPath = Regex("""/(?:album/([0-9]+)/)?track/([0-9]+)/?""")
        private val albumPath = Regex("""/album/([0-9]+)/?""")
        private val artistPath = Regex("""/artist/([0-9]+)(?:/(?:tracks|albums|similar|info))?/?""")

        fun parse(text: String): YandexMusicLink? = YandexTrackLink.allUrls(text).firstNotNullOfOrNull { uri ->
            val path = uri.rawPath.orEmpty()
            trackPath.matchEntire(path)?.let {
                return@firstNotNullOfOrNull Track(it.groupValues[2], it.groupValues[1].ifEmpty { null })
            }
            albumPath.matchEntire(path)?.let {
                return@firstNotNullOfOrNull Album(it.groupValues[1])
            }
            artistPath.matchEntire(path)?.let {
                return@firstNotNullOfOrNull Artist(it.groupValues[1])
            }
            null
        }
    }
}
