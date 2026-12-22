package ru.bezkupyur.app.ui

/** Single lyric line. [timeMs] is null when the source text has no timestamps. */
data class LyricLine(
    val timeMs: Long?,
    val text: String
)

data class ParsedLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean
)

private val LRC_TAG_REGEX = Regex("\\[([^\\[\\]]+)]")
private val LRC_TIMESTAMP_REGEX = Regex("^(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?$")
private val LRC_OFFSET_REGEX = Regex("^offset\\s*:\\s*([+-]?\\d+)$", RegexOption.IGNORE_CASE)
private val LRC_META_REGEX = Regex("^[a-zA-Z]{2,}\\s*:.*$")

/** Parses LRC or plain lyrics text into lines suitable for synced or static display. */
fun parseLyrics(raw: String, format: String? = null): ParsedLyrics {
    if (raw.isBlank()) return ParsedLyrics(emptyList(), isSynced = false)

    var offsetMs = 0L
    val synced = mutableListOf<LyricLine>()
    val plain = mutableListOf<String>()

    for (rawLine in raw.lineSequence()) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue

        val tags = mutableListOf<String>()
        var cursor = 0
        while (cursor < line.length && line[cursor] == '[') {
            val match = LRC_TAG_REGEX.matchAt(line, cursor) ?: break
            tags += match.groupValues[1].trim()
            cursor = match.range.last + 1
        }

        if (tags.isEmpty()) {
            val cleaned = line.replace(Regex("\\[(?:\\d{1,2}:)?\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?]"), "").trim()
            if (cleaned.isNotEmpty()) plain += cleaned
            continue
        }

        val timestamps = mutableListOf<Long>()
        var onlyMetadata = true
        for (tag in tags) {
            val offsetMatch = LRC_OFFSET_REGEX.matchEntire(tag)
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }
            val ts = parseLrcTimestampMs(tag)
            if (ts != null) {
                timestamps += ts
                onlyMetadata = false
            } else if (!LRC_META_REGEX.matches(tag)) {
                onlyMetadata = false
            }
        }

        val text = line.substring(cursor).trim()
        if (timestamps.isNotEmpty()) {
            if (text.isNotEmpty()) {
                for (ts in timestamps) {
                    synced += LyricLine(ts, text)
                }
            }
        } else if (!onlyMetadata && text.isNotEmpty()) {
            plain += text
        }
    }

    val allowSynced = format == null || format.equals("LRC", ignoreCase = true)
    if (allowSynced && synced.isNotEmpty()) {
        val adjusted = synced
            .map { line ->
                val adjustedTime = ((line.timeMs ?: 0L) - offsetMs).coerceAtLeast(0L)
                line.copy(timeMs = adjustedTime)
            }
            .sortedBy { it.timeMs ?: 0L }
        return ParsedLyrics(adjusted, isSynced = true)
    }

    val fallback = if (synced.isNotEmpty()) {
        synced.map { it.text }
    } else {
        plain
    }
    return ParsedLyrics(fallback.map { LyricLine(null, it) }, isSynced = false)
}

private fun parseLrcTimestampMs(tag: String): Long? {
    val match = LRC_TIMESTAMP_REGEX.matchEntire(tag) ?: return null
    val hours = match.groupValues[1].toLongOrNull() ?: 0L
    val minutes = match.groupValues[2].toLongOrNull() ?: return null
    val seconds = match.groupValues[3].toLongOrNull() ?: return null
    val fracRaw = match.groupValues[4]
    val millis = when (fracRaw.length) {
        0 -> 0L
        1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
        2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
        else -> fracRaw.take(3).toLongOrNull() ?: 0L
    }
    return hours * 3_600_000L + minutes * 60_000L + seconds * 1_000L + millis
}

/**
 * Returns the index of the active lyric line for [positionMs], or -1 if the lyrics are not
 * synced or playback is before the first timestamp.
 */
fun findActiveLyricIndex(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var active = -1
    for (i in lines.indices) {
        val ts = lines[i].timeMs ?: return -1
        if (ts <= positionMs) active = i else break
    }
    return active
}

fun formatPlainLyrics(raw: String): String =
    parseLyrics(raw).lines.joinToString("\n") { it.text }
