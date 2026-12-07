package ru.bezkupyur.app.data

import java.net.URI
import java.util.Locale

data class YandexTrackLink(val trackId: String, val albumId: String? = null) {
    companion object {
        private val hosts = setOf("music.yandex.ru", "music.yandex.com", "music.yandex.kz",
            "music.yandex.by", "music.yandex.uz")
        private val urls = Regex("""https?://[^\s<>"\\]+""", RegexOption.IGNORE_CASE)
        private val path = Regex("""/(?:album/([0-9]+)/)?track/([0-9]+)/?""")

        fun parse(text: String): YandexTrackLink? = urls.findAll(text).firstNotNullOfOrNull { match ->
            val uri = runCatching { URI(match.value.trimEnd('.', ',', ';', '!', ')', ']')) }.getOrNull()
                ?: return@firstNotNullOfOrNull null
            if (uri.host?.lowercase(Locale.ROOT) !in hosts || uri.userInfo != null ||
                (uri.port != -1 && uri.port != 443 && uri.port != 80)) return@firstNotNullOfOrNull null
            val parts = path.matchEntire(uri.rawPath.orEmpty()) ?: return@firstNotNullOfOrNull null
            YandexTrackLink(parts.groupValues[2], parts.groupValues[1].ifEmpty { null })
        }
    }
}
