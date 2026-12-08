package ru.bezkupyur.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.bezkupyur.app.data.YandexMusicLink
import ru.bezkupyur.app.data.YandexTrackLink

class YandexTrackLinkTest {
    @Test fun parsesTrackAndAlbumLinksInSharedText() {
        assertEquals(YandexTrackLink("123"), YandexTrackLink.parse("https://music.yandex.ru/track/123?utm_source=share"))
        assertEquals(YandexTrackLink("123", "45"), YandexTrackLink.parse(
            "Послушай: (https://music.yandex.ru/album/45/track/123?utm_source=share)."))
        for (host in listOf("ru", "com", "kz", "by", "uz")) {
            assertEquals(YandexTrackLink("123"), YandexTrackLink.parse("http://music.yandex.$host/track/123/"))
        }
        assertEquals(YandexTrackLink("123"), YandexTrackLink.parse("HTTPS://MUSIC.YANDEX.RU/track/123#lyrics"))
    }

    @Test fun rejectsOtherHostsAndMalformedTrackPaths() {
        for (link in listOf(
            "https://music.yandex.ru.evil.com/track/123",
            "https://evil.com/music.yandex.ru/track/123",
            "https://music.yandex.ru@evil.com/track/123",
            "https://user@music.yandex.ru/track/123",
            "https://music.yandex.ru/track/123oops",
            "https://music.yandex.ru/track/123/other",
            "https://music.yandex.ru/album/45",
            "https://music.yandex.ru/track/",
            "https://music.yandex.ru/track/-1",
            "123"
        )) assertNull(link, YandexTrackLink.parse(link))
    }

    @Test fun parsesTrackAlbumAndArtistLinks() {
        assertEquals(YandexMusicLink.Track("59325581"), YandexMusicLink.parse("https://music.yandex.ru/track/59325581"))
        assertEquals(YandexMusicLink.Track("123", "45"), YandexMusicLink.parse("https://music.yandex.ru/album/45/track/123"))
        assertEquals(YandexMusicLink.Album("45"), YandexMusicLink.parse("https://music.yandex.ru/album/45?utm_source=share"))
        assertEquals(YandexMusicLink.Artist("678"), YandexMusicLink.parse("https://music.yandex.ru/artist/678"))
        assertEquals(YandexMusicLink.Artist("678"), YandexMusicLink.parse("https://music.yandex.ru/artist/678/tracks"))
        assertNull(YandexMusicLink.parse("https://evil.com/artist/678"))
    }
}
