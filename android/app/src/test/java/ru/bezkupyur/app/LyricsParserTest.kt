package ru.bezkupyur.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.bezkupyur.app.ui.LyricLine
import ru.bezkupyur.app.ui.findActiveLyricIndex
import ru.bezkupyur.app.ui.formatPlainLyrics
import ru.bezkupyur.app.ui.parseLyrics

class LyricsParserTest {
    @Test fun parsesStandardAndMultiTagLrcSortedByTime() {
        val raw = """
            [ar:Artist]
            [ti:Song]
            [al:Album]
            [00:10.50][00:40.250]Припев
            [00:05.2]Куплет
            [00:08]Без долей
            [00:12.00]
            [01:02:03.04]Часовая метка
        """.trimIndent()

        val parsed = parseLyrics(raw, format = "LRC")
        assertTrue(parsed.isSynced)
        assertEquals(
            listOf(
                LyricLine(5_200L, "Куплет"),
                LyricLine(8_000L, "Без долей"),
                LyricLine(10_500L, "Припев"),
                LyricLine(40_250L, "Припев"),
                LyricLine(3_723_040L, "Часовая метка")
            ),
            parsed.lines
        )
    }

    @Test fun appliesLrcOffsetAndClampsAtZero() {
        val raw = """
            [offset:500]
            [00:00.20]Ранний старт
            [00:02.00]Вторая строка
        """.trimIndent()

        val parsed = parseLyrics(raw, format = "LRC")
        assertTrue(parsed.isSynced)
        assertEquals(
            listOf(
                LyricLine(0L, "Ранний старт"),
                LyricLine(1_500L, "Вторая строка")
            ),
            parsed.lines
        )
    }

    @Test fun fallsBackToPlainLinesForTextFormatAndUntaggedLyrics() {
        val plain = parseLyrics("Первая строка\n\nВторая строка", format = "TEXT")
        assertFalse(plain.isSynced)
        assertEquals(listOf(LyricLine(null, "Первая строка"), LyricLine(null, "Вторая строка")), plain.lines)

        val forcedText = parseLyrics("[00:01.00]Раз\n[00:02.00]Два", format = "TEXT")
        assertFalse(forcedText.isSynced)
        assertEquals(listOf(LyricLine(null, "Раз"), LyricLine(null, "Два")), forcedText.lines)

        assertEquals("Первая\nВторая", formatPlainLyrics("[00:01.00]Первая\n[00:02.00]Вторая"))
    }

    @Test fun findsActiveLyricIndexAtBoundariesAndForUnsyncedText() {
        val lines = listOf(
            LyricLine(1_000L, "A"),
            LyricLine(5_000L, "B"),
            LyricLine(9_000L, "C")
        )
        assertEquals(-1, findActiveLyricIndex(lines, 999L))
        assertEquals(0, findActiveLyricIndex(lines, 1_000L))
        assertEquals(0, findActiveLyricIndex(lines, 4_999L))
        assertEquals(1, findActiveLyricIndex(lines, 5_000L))
        assertEquals(2, findActiveLyricIndex(lines, 20_000L))
        assertEquals(-1, findActiveLyricIndex(emptyList(), 5_000L))
        assertEquals(-1, findActiveLyricIndex(listOf(LyricLine(null, "Plain")), 5_000L))
    }
}
