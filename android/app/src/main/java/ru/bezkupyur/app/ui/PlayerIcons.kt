package ru.bezkupyur.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Unified 24×24 player icon system inspired by Lucide / Phosphor Regular.
 * Consistent stroke weight (1.85f) with rounded caps and joins across all player controls.
 */
internal object PlayerIcons {
    private const val STROKE = 1.85f

    private fun stroked(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = "Player.$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        strokeWidth: Float = STROKE,
        block: PathBuilder.() -> Unit
    ) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }

    private fun ImageVector.Builder.filledPath(
        strokeWidth: Float = 0f,
        block: PathBuilder.() -> Unit
    ) {
        path(
            fill = SolidColor(Color.Black),
            stroke = if (strokeWidth > 0f) SolidColor(Color.Black) else null,
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }

    /** Downward chevron for collapsing the player screen. */
    val ChevronDown: ImageVector by lazy {
        stroked("ChevronDown") {
            strokePath(strokeWidth = 2f) {
                moveTo(6f, 9f)
                lineTo(12f, 15f)
                lineTo(18f, 9f)
            }
        }
    }

    /** Queue list icon: three clean horizontal lines with leading dots. */
    val QueueList: ImageVector by lazy {
        stroked("QueueList") {
            strokePath(strokeWidth = 2.4f) {
                moveTo(4.2f, 7f); lineTo(4.22f, 7f)
                moveTo(4.2f, 12f); lineTo(4.22f, 12f)
                moveTo(4.2f, 17f); lineTo(4.22f, 17f)
            }
            strokePath(strokeWidth = 1.9f) {
                moveTo(8.5f, 7f); lineTo(20f, 7f)
                moveTo(8.5f, 12f); lineTo(20f, 12f)
                moveTo(8.5f, 17f); lineTo(20f, 17f)
            }
        }
    }

    /** Outline heart icon (inactive like). */
    val HeartOutline: ImageVector by lazy {
        stroked("HeartOutline") {
            strokePath {
                moveTo(12f, 20.1f)
                curveTo(12f, 20.1f, 3.6f, 14.8f, 3.6f, 8.9f)
                curveTo(3.6f, 6.1f, 5.7f, 4f, 8.3f, 4f)
                curveTo(10f, 4f, 11.4f, 4.9f, 12f, 6.2f)
                curveTo(12.6f, 4.9f, 14f, 4f, 15.7f, 4f)
                curveTo(18.3f, 4f, 20.4f, 6.1f, 20.4f, 8.9f)
                curveTo(20.4f, 14.8f, 12f, 20.1f, 12f, 20.1f)
                close()
            }
        }
    }

    /** Filled heart icon (active like). */
    val HeartFilled: ImageVector by lazy {
        stroked("HeartFilled") {
            filledPath(strokeWidth = 1.1f) {
                moveTo(12f, 20.1f)
                curveTo(12f, 20.1f, 3.6f, 14.8f, 3.6f, 8.9f)
                curveTo(3.6f, 6.1f, 5.7f, 4f, 8.3f, 4f)
                curveTo(10f, 4f, 11.4f, 4.9f, 12f, 6.2f)
                curveTo(12.6f, 4.9f, 14f, 4f, 15.7f, 4f)
                curveTo(18.3f, 4f, 20.4f, 6.1f, 20.4f, 8.9f)
                curveTo(20.4f, 14.8f, 12f, 20.1f, 12f, 20.1f)
                close()
            }
        }
    }

    /** Crossed-out outline heart (dislike, paired with HeartOutline). */
    val HeartOffOutline: ImageVector by lazy {
        stroked("HeartOffOutline") {
            strokePath {
                // Bottom-left arc down to tip (below slash)
                moveTo(4.3f, 6.4f)
                curveTo(3.8f, 7.2f, 3.6f, 8f, 3.6f, 8.9f)
                curveTo(3.6f, 14.8f, 12f, 20.1f, 12f, 20.1f)
                curveTo(12f, 20.1f, 14.2f, 18.7f, 16.2f, 16.8f)
                // Top-right lobes (above slash)
                moveTo(19f, 13.7f)
                curveTo(19.9f, 12.2f, 20.4f, 10.6f, 20.4f, 8.9f)
                curveTo(20.4f, 6.1f, 18.3f, 4f, 15.7f, 4f)
                curveTo(14f, 4f, 12.6f, 4.9f, 12f, 6.2f)
                curveTo(11.4f, 4.9f, 10f, 4f, 8.3f, 4f)
                curveTo(8.1f, 4f, 7.8f, 4.02f, 7.5f, 4.08f)
            }
            strokePath {
                moveTo(3.5f, 3.5f)
                lineTo(20.5f, 20.5f)
            }
        }
    }

    /** Compact filled rounded triangle pointing left with vertical bar (previous track). */
    val SkipPreviousFilled: ImageVector by lazy {
        stroked("SkipPreviousFilled") {
            filledPath(strokeWidth = 1.6f) {
                moveTo(17.8f, 6.4f)
                lineTo(9.4f, 12f)
                lineTo(17.8f, 17.6f)
                close()
            }
            strokePath(strokeWidth = 2.4f) {
                moveTo(6.2f, 6.2f)
                lineTo(6.2f, 17.8f)
            }
        }
    }

    /** Compact filled rounded triangle pointing right with vertical bar (next track). */
    val SkipNextFilled: ImageVector by lazy {
        stroked("SkipNextFilled") {
            filledPath(strokeWidth = 1.6f) {
                moveTo(6.2f, 6.4f)
                lineTo(14.6f, 12f)
                lineTo(6.2f, 17.6f)
                close()
            }
            strokePath(strokeWidth = 2.4f) {
                moveTo(17.8f, 6.2f)
                lineTo(17.8f, 17.8f)
            }
        }
    }

    /** Rounded filled play triangle. */
    val PlayFilled: ImageVector by lazy {
        stroked("PlayFilled") {
            filledPath(strokeWidth = 2f) {
                moveTo(8f, 5.8f)
                lineTo(18.2f, 12f)
                lineTo(8f, 18.2f)
                close()
            }
        }
    }

    /** Rounded dual pause bars. */
    val PauseFilled: ImageVector by lazy {
        stroked("PauseFilled") {
            filledPath(strokeWidth = 1.4f) {
                // Left bar
                moveTo(7.4f, 5.6f)
                horizontalLineTo(9.4f)
                verticalLineTo(18.4f)
                horizontalLineTo(7.4f)
                close()
                // Right bar
                moveTo(14.6f, 5.6f)
                horizontalLineTo(16.6f)
                verticalLineTo(18.4f)
                horizontalLineTo(14.6f)
                close()
            }
        }
    }

    /** Lyrics icon: neat "T" alongside three lines of varying length. */
    val LyricsText: ImageVector by lazy {
        stroked("LyricsText") {
            strokePath(strokeWidth = 1.9f) {
                // Crisp "T"
                moveTo(3.5f, 6.5f); lineTo(10.5f, 6.5f)
                moveTo(7f, 6.5f); lineTo(7f, 17.5f)
                // Three horizontal lines of different lengths
                moveTo(13.5f, 7.5f); lineTo(20.5f, 7.5f)
                moveTo(13.5f, 12f); lineTo(19f, 12f)
                moveTo(13.5f, 16.5f); lineTo(17f, 16.5f)
            }
        }
    }

    /** Modern share icon: arrow pointing up out of a rounded tray. */
    val ShareUp: ImageVector by lazy {
        stroked("ShareUp") {
            strokePath {
                // Tray
                moveTo(4.5f, 12.5f)
                verticalLineTo(18f)
                curveTo(4.5f, 19.1f, 5.4f, 20f, 6.5f, 20f)
                horizontalLineTo(17.5f)
                curveTo(18.6f, 20f, 19.5f, 19.1f, 19.5f, 18f)
                verticalLineTo(12.5f)
                // Arrow up
                moveTo(12f, 14.5f)
                verticalLineTo(4.2f)
                moveTo(8f, 8.2f)
                lineTo(12f, 4.2f)
                lineTo(16f, 8.2f)
            }
        }
    }

    /** Three vertical rounded dots menu icon. */
    val MoreVertical: ImageVector by lazy {
        stroked("MoreVertical") {
            strokePath(strokeWidth = 2.6f) {
                moveTo(12f, 5.5f); lineTo(12.01f, 5.5f)
                moveTo(12f, 12f); lineTo(12.01f, 12f)
                moveTo(12f, 18.5f); lineTo(12.01f, 18.5f)
            }
        }
    }

    /** Diagonal arrows pointing outward (expand lyrics fullscreen). */
    val ExpandDiagonal: ImageVector by lazy {
        stroked("ExpandDiagonal") {
            strokePath {
                moveTo(14.5f, 4.5f); lineTo(19.5f, 4.5f); lineTo(19.5f, 9.5f)
                moveTo(19.5f, 4.5f); lineTo(13.8f, 10.2f)
                moveTo(9.5f, 19.5f); lineTo(4.5f, 19.5f); lineTo(4.5f, 14.5f)
                moveTo(4.5f, 19.5f); lineTo(10.2f, 13.8f)
            }
        }
    }

    /** Diagonal arrows pointing inward (collapse fullscreen lyrics). */
    val CollapseDiagonal: ImageVector by lazy {
        stroked("CollapseDiagonal") {
            strokePath {
                moveTo(19.5f, 9.5f); lineTo(14.5f, 9.5f); lineTo(14.5f, 4.5f)
                moveTo(20f, 4f); lineTo(14.5f, 9.5f)
                moveTo(4.5f, 14.5f); lineTo(9.5f, 14.5f); lineTo(9.5f, 19.5f)
                moveTo(4f, 20f); lineTo(9.5f, 14.5f)
            }
        }
    }

    /** Repeat loop icon. */
    val RepeatOutline: ImageVector by lazy {
        stroked("RepeatOutline") {
            strokePath {
                moveTo(17f, 3.8f); lineTo(20f, 6.8f); lineTo(17f, 9.8f)
                moveTo(4f, 11.2f)
                verticalLineTo(9.8f)
                curveTo(4f, 8.1f, 5.3f, 6.8f, 7f, 6.8f)
                horizontalLineTo(20f)
                moveTo(7f, 20.2f); lineTo(4f, 17.2f); lineTo(7f, 14.2f)
                moveTo(20f, 12.8f)
                verticalLineTo(14.2f)
                curveTo(20f, 15.9f, 18.7f, 17.2f, 17f, 17.2f)
                horizontalLineTo(4f)
            }
        }
    }

    /** Repeat-one loop icon. */
    val RepeatOneOutline: ImageVector by lazy {
        stroked("RepeatOneOutline") {
            strokePath {
                moveTo(17f, 3.8f); lineTo(20f, 6.8f); lineTo(17f, 9.8f)
                moveTo(4f, 11.2f)
                verticalLineTo(9.8f)
                curveTo(4f, 8.1f, 5.3f, 6.8f, 7f, 6.8f)
                horizontalLineTo(20f)
                moveTo(7f, 20.2f); lineTo(4f, 17.2f); lineTo(7f, 14.2f)
                moveTo(20f, 12.8f)
                verticalLineTo(14.2f)
                curveTo(20f, 15.9f, 18.7f, 17.2f, 17f, 17.2f)
                horizontalLineTo(4f)
            }
            strokePath(strokeWidth = 1.75f) {
                moveTo(11f, 10.6f); lineTo(12.3f, 9.6f); lineTo(12.3f, 14.4f)
            }
        }
    }

    /** Shuffle arrows icon. */
    val ShuffleOutline: ImageVector by lazy {
        stroked("ShuffleOutline") {
            strokePath {
                moveTo(17f, 4.2f); lineTo(20f, 7.2f); lineTo(17f, 10.2f)
                moveTo(4f, 17f)
                horizontalLineTo(7.4f)
                curveTo(9.4f, 17f, 10.7f, 15.4f, 12f, 12.1f)
                curveTo(13.3f, 8.8f, 14.6f, 7.2f, 16.6f, 7.2f)
                horizontalLineTo(20f)
                moveTo(17f, 19.8f); lineTo(20f, 16.8f); lineTo(17f, 13.8f)
                moveTo(4f, 7.2f)
                horizontalLineTo(7.4f)
                curveTo(8.5f, 7.2f, 9.4f, 7.7f, 10.2f, 8.6f)
                moveTo(13.8f, 15.4f)
                curveTo(14.6f, 16.3f, 15.5f, 16.8f, 16.6f, 16.8f)
                horizontalLineTo(20f)
            }
        }
    }

    /** Download tray with downward arrow. */
    val DownloadOutline: ImageVector by lazy {
        stroked("DownloadOutline") {
            strokePath {
                moveTo(12f, 4f); lineTo(12f, 14.2f)
                moveTo(8f, 10.5f); lineTo(12f, 14.5f); lineTo(16f, 10.5f)
                moveTo(4.5f, 15.5f)
                verticalLineTo(18f)
                curveTo(4.5f, 19.1f, 5.4f, 20f, 6.5f, 20f)
                horizontalLineTo(17.5f)
                curveTo(18.6f, 20f, 19.5f, 19.1f, 19.5f, 18f)
                verticalLineTo(15.5f)
            }
        }
    }

    /** Downloaded checkmark icon inside soft rounded tray. */
    val DownloadCheckOutline: ImageVector by lazy {
        stroked("DownloadCheckOutline") {
            strokePath {
                moveTo(7.5f, 10.2f); lineTo(10.8f, 13.5f); lineTo(16.8f, 6.8f)
                moveTo(4.5f, 15.5f)
                verticalLineTo(18f)
                curveTo(4.5f, 19.1f, 5.4f, 20f, 6.5f, 20f)
                horizontalLineTo(17.5f)
                curveTo(18.6f, 20f, 19.5f, 19.1f, 19.5f, 18f)
                verticalLineTo(15.5f)
            }
        }
    }

    /** Close (X) icon with rounded caps. */
    val CloseX: ImageVector by lazy {
        stroked("CloseX") {
            strokePath {
                moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
            }
        }
    }

    /** Target / locate current lyric line icon. */
    val TargetLine: ImageVector by lazy {
        stroked("TargetLine") {
            strokePath {
                moveTo(12f, 5.5f)
                curveTo(15.59f, 5.5f, 18.5f, 8.41f, 18.5f, 12f)
                curveTo(18.5f, 15.59f, 15.59f, 18.5f, 12f, 18.5f)
                curveTo(8.41f, 18.5f, 5.5f, 15.59f, 5.5f, 12f)
                curveTo(5.5f, 8.41f, 8.41f, 5.5f, 12f, 5.5f)
                close()
                moveTo(12f, 2.8f); lineTo(12f, 5.5f)
                moveTo(12f, 18.5f); lineTo(12f, 21.2f)
                moveTo(2.8f, 12f); lineTo(5.5f, 12f)
                moveTo(18.5f, 12f); lineTo(21.2f, 12f)
            }
            strokePath(strokeWidth = 2.6f) {
                moveTo(12f, 12f); lineTo(12.01f, 12f)
            }
        }
    }

    /** Drag handle icon: two clean horizontal rounded lines. */
    val DragBars: ImageVector by lazy {
        stroked("DragBars") {
            strokePath {
                moveTo(6f, 9.5f); lineTo(18f, 9.5f)
                moveTo(6f, 14.5f); lineTo(18f, 14.5f)
            }
        }
    }

    /** Small upward chevron for peek queue sheet hint. */
    val ChevronUp: ImageVector by lazy {
        stroked("ChevronUp") {
            strokePath(strokeWidth = 2f) {
                moveTo(7f, 14.5f)
                lineTo(12f, 9.5f)
                lineTo(17f, 14.5f)
            }
        }
    }

    /** Left arrow for back navigation. */
    val ArrowBack: ImageVector by lazy {
        stroked("ArrowBack") {
            strokePath(strokeWidth = 1.9f) {
                moveTo(19f, 12f); lineTo(5f, 12f)
                moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
            }
        }
    }

    /** Right chevron for list row disclosures. */
    val ChevronRight: ImageVector by lazy {
        stroked("ChevronRight") {
            strokePath(strokeWidth = 1.9f) {
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }
    }

    /** Elegant triple wave icon for "Волна" tab. */
    val WaveNav: ImageVector by lazy {
        stroked("WaveNav") {
            strokePath(strokeWidth = 1.8f) {
                moveTo(3f, 8f)
                curveTo(5.5f, 5.2f, 8.5f, 5.2f, 11f, 8f)
                curveTo(13.5f, 10.8f, 16.5f, 10.8f, 21f, 8f)
                moveTo(3f, 12.5f)
                curveTo(5.5f, 9.7f, 8.5f, 9.7f, 11f, 12.5f)
                curveTo(13.5f, 15.3f, 16.5f, 15.3f, 21f, 12.5f)
                moveTo(3f, 17f)
                curveTo(5.5f, 14.2f, 8.5f, 14.2f, 11f, 17f)
                curveTo(13.5f, 19.8f, 16.5f, 19.8f, 21f, 17f)
            }
        }
    }

    /** Soft rounded library card with music note for "Медиатека" tab. */
    val LibraryNav: ImageVector by lazy {
        stroked("LibraryNav") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(6.5f, 4.5f)
                horizontalLineTo(17.5f)
                curveTo(19.16f, 4.5f, 20.5f, 5.84f, 20.5f, 7.5f)
                verticalLineTo(16.5f)
                curveTo(20.5f, 18.16f, 19.16f, 19.5f, 17.5f, 19.5f)
                horizontalLineTo(6.5f)
                curveTo(4.84f, 19.5f, 3.5f, 18.16f, 3.5f, 16.5f)
                verticalLineTo(7.5f)
                curveTo(3.5f, 5.84f, 4.84f, 4.5f, 6.5f, 4.5f)
                close()
                // Clean eighth note inside
                moveTo(11f, 14.2f)
                verticalLineTo(8.8f)
                lineTo(15.2f, 7.8f)
                verticalLineTo(13.1f)
            }
            strokePath(strokeWidth = 1.75f) {
                moveTo(9.4f, 15.6f)
                curveTo(10.3f, 15.6f, 11f, 14.9f, 11f, 14.1f)
                curveTo(11f, 13.3f, 10.3f, 12.8f, 9.4f, 12.8f)
                curveTo(8.5f, 12.8f, 7.8f, 13.4f, 7.8f, 14.2f)
                curveTo(7.8f, 15f, 8.5f, 15.6f, 9.4f, 15.6f)
                close()
                moveTo(13.6f, 14.5f)
                curveTo(14.5f, 14.5f, 15.2f, 13.8f, 15.2f, 13f)
                curveTo(15.2f, 12.2f, 14.5f, 11.7f, 13.6f, 11.7f)
                curveTo(12.7f, 11.7f, 12f, 12.3f, 12f, 13.1f)
                curveTo(12f, 13.9f, 12.7f, 14.5f, 13.6f, 14.5f)
                close()
            }
        }
    }

    /** Thin rounded magnifying glass icon for search. */
    val SearchNav: ImageVector by lazy {
        stroked("SearchNav") {
            strokePath(strokeWidth = 1.85f) {
                moveTo(11f, 4.5f)
                curveTo(14.59f, 4.5f, 17.5f, 7.41f, 17.5f, 11f)
                curveTo(17.5f, 14.59f, 14.59f, 17.5f, 11f, 17.5f)
                curveTo(7.41f, 17.5f, 4.5f, 14.59f, 4.5f, 11f)
                curveTo(4.5f, 7.41f, 7.41f, 4.5f, 11f, 4.5f)
                close()
                moveTo(15.8f, 15.8f)
                lineTo(19.8f, 19.8f)
            }
        }
    }

    /** Clean rounded shield outline for "Без купюр" tab. */
    val ShieldNav: ImageVector by lazy {
        stroked("ShieldNav") {
            strokePath(strokeWidth = 1.8f) {
                moveTo(12f, 3.5f)
                lineTo(19f, 6.2f)
                verticalLineTo(11.4f)
                curveTo(19f, 15.6f, 16.05f, 19.1f, 12f, 20.5f)
                curveTo(7.95f, 19.1f, 5f, 15.6f, 5f, 11.4f)
                verticalLineTo(6.2f)
                close()
            }
        }
    }

    /** Minimal outline settings gear. */
    val SettingsGear: ImageVector by lazy {
        stroked("SettingsGear") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(12f, 8.8f)
                curveTo(13.77f, 8.8f, 15.2f, 10.23f, 15.2f, 12f)
                curveTo(15.2f, 13.77f, 13.77f, 15.2f, 12f, 15.2f)
                curveTo(10.23f, 15.2f, 8.8f, 13.77f, 8.8f, 12f)
                curveTo(8.8f, 10.23f, 10.23f, 8.8f, 12f, 8.8f)
                close()
                moveTo(12f, 3.4f); lineTo(12f, 5.4f)
                moveTo(12f, 18.6f); lineTo(12f, 20.6f)
                moveTo(3.4f, 12f); lineTo(5.4f, 12f)
                moveTo(18.6f, 12f); lineTo(20.6f, 12f)
                moveTo(5.9f, 5.9f); lineTo(7.35f, 7.35f)
                moveTo(16.65f, 16.65f); lineTo(18.1f, 18.1f)
                moveTo(18.1f, 5.9f); lineTo(16.65f, 7.35f)
                moveTo(7.35f, 16.65f); lineTo(5.9f, 18.1f)
            }
            strokePath(strokeWidth = 1.75f) {
                moveTo(12f, 5.4f)
                curveTo(15.65f, 5.4f, 18.6f, 8.35f, 18.6f, 12f)
                curveTo(18.6f, 15.65f, 15.65f, 18.6f, 12f, 18.6f)
                curveTo(8.35f, 18.6f, 5.4f, 15.65f, 5.4f, 12f)
                curveTo(5.4f, 8.35f, 8.35f, 5.4f, 12f, 5.4f)
                close()
            }
        }
    }

    /** Clean outline trash bin for deleting tracks or clearing cache. */
    val TrashOutline: ImageVector by lazy {
        stroked("TrashOutline") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(4.5f, 6.8f); lineTo(19.5f, 6.8f)
                moveTo(9f, 6.8f)
                verticalLineTo(5.2f)
                curveTo(9f, 4.4f, 9.6f, 3.8f, 10.4f, 3.8f)
                horizontalLineTo(13.6f)
                curveTo(14.4f, 3.8f, 15f, 4.4f, 15f, 5.2f)
                verticalLineTo(6.8f)
                moveTo(6.6f, 6.8f)
                lineTo(7.4f, 18.2f)
                curveTo(7.48f, 19.3f, 8.4f, 20.1f, 9.5f, 20.1f)
                horizontalLineTo(14.5f)
                curveTo(15.6f, 20.1f, 16.52f, 19.3f, 16.6f, 18.2f)
                lineTo(17.4f, 6.8f)
                moveTo(10.2f, 10.6f); lineTo(10.2f, 16.2f)
                moveTo(13.8f, 10.6f); lineTo(13.8f, 16.2f)
            }
        }
    }

    /** Clean outline circular refresh icon. */
    val RefreshOutline: ImageVector by lazy {
        stroked("RefreshOutline") {
            strokePath(strokeWidth = 1.85f) {
                moveTo(19.2f, 10.8f)
                curveTo(18.6f, 6.9f, 15.3f, 4.1f, 11.4f, 4.3f)
                curveTo(7.9f, 4.5f, 5f, 7.2f, 4.6f, 10.7f)
                moveTo(4.8f, 13.4f)
                curveTo(5.4f, 17.2f, 8.7f, 20f, 12.6f, 19.7f)
                curveTo(16.1f, 19.5f, 19f, 16.8f, 19.4f, 13.3f)
                moveTo(16.2f, 10.8f); lineTo(19.4f, 10.8f); lineTo(19.4f, 7.6f)
                moveTo(7.8f, 13.2f); lineTo(4.6f, 13.2f); lineTo(4.6f, 16.4f)
            }
        }
    }

    /** Stacked offline storage icon. */
    val StorageOutline: ImageVector by lazy {
        stroked("StorageOutline") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(5f, 7.5f)
                curveTo(5f, 5.5f, 8.1f, 4f, 12f, 4f)
                curveTo(15.9f, 4f, 19f, 5.5f, 19f, 7.5f)
                curveTo(19f, 9.5f, 15.9f, 11f, 12f, 11f)
                curveTo(8.1f, 11f, 5f, 9.5f, 5f, 7.5f)
                close()
                moveTo(5f, 7.5f); verticalLineTo(16.5f)
                curveTo(5f, 18.5f, 8.1f, 20f, 12f, 20f)
                curveTo(15.9f, 20f, 19f, 18.5f, 19f, 16.5f)
                verticalLineTo(7.5f)
                moveTo(5f, 12f)
                curveTo(5f, 14f, 8.1f, 15.5f, 12f, 15.5f)
                curveTo(15.9f, 15.5f, 19f, 14f, 19f, 12f)
            }
        }
    }

    /** Circular check icon for offline / downloaded status. */
    val OfflineCheck: ImageVector by lazy {
        stroked("OfflineCheck") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(12f, 4f)
                curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
                curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
                curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
                curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
                close()
                moveTo(8.6f, 12.1f); lineTo(10.9f, 14.4f); lineTo(15.6f, 9.6f)
            }
        }
    }

    /** Delicate vertical sound-wave bars icon for "Моя волна" CTA and artist wave. */
    val WavePulse: ImageVector by lazy {
        stroked("WavePulse") {
            strokePath(strokeWidth = 1.9f) {
                moveTo(4.5f, 10.2f); lineTo(4.5f, 13.8f)
                moveTo(8.2f, 7.2f); lineTo(8.2f, 16.8f)
                moveTo(12f, 4.5f); lineTo(12f, 19.5f)
                moveTo(15.8f, 7.2f); lineTo(15.8f, 16.8f)
                moveTo(19.5f, 10.2f); lineTo(19.5f, 13.8f)
            }
        }
    }

    /** Clean outline person / user icon. */
    val UserCircle: ImageVector by lazy {
        stroked("UserCircle") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(12f, 3.8f)
                curveTo(16.53f, 3.8f, 20.2f, 7.47f, 20.2f, 12f)
                curveTo(20.2f, 16.53f, 16.53f, 20.2f, 12f, 20.2f)
                curveTo(7.47f, 20.2f, 3.8f, 16.53f, 3.8f, 12f)
                curveTo(3.8f, 7.47f, 7.47f, 3.8f, 12f, 3.8f)
                close()
                moveTo(12f, 7.8f)
                curveTo(13.44f, 7.8f, 14.6f, 8.96f, 14.6f, 10.4f)
                curveTo(14.6f, 11.84f, 13.44f, 13f, 12f, 13f)
                curveTo(10.56f, 13f, 9.4f, 11.84f, 9.4f, 10.4f)
                curveTo(9.4f, 8.96f, 10.56f, 7.8f, 12f, 7.8f)
                close()
                moveTo(7.1f, 18.2f)
                curveTo(8.3f, 16.3f, 10f, 15.4f, 12f, 15.4f)
                curveTo(14f, 15.4f, 15.7f, 16.3f, 16.9f, 18.2f)
            }
        }
    }

    /** Clean outline album vinyl disc icon. */
    val AlbumDisc: ImageVector by lazy {
        stroked("AlbumDisc") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(12f, 4f)
                curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
                curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
                curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
                curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
                close()
                moveTo(12f, 9.2f)
                curveTo(13.55f, 9.2f, 14.8f, 10.45f, 14.8f, 12f)
                curveTo(14.8f, 13.55f, 13.55f, 14.8f, 12f, 14.8f)
                curveTo(10.45f, 14.8f, 9.2f, 13.55f, 9.2f, 12f)
                curveTo(9.2f, 10.45f, 10.45f, 9.2f, 12f, 9.2f)
                close()
            }
        }
    }

    /** Clean outline eighth music note icon. */
    val MusicNoteOutline: ImageVector by lazy {
        stroked("MusicNoteOutline") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(10.5f, 16.5f)
                verticalLineTo(6.2f)
                lineTo(18.5f, 4.5f)
                verticalLineTo(14.5f)
                moveTo(8.2f, 18.8f)
                curveTo(9.5f, 18.8f, 10.5f, 17.8f, 10.5f, 16.5f)
                curveTo(10.5f, 15.2f, 9.5f, 14.4f, 8.2f, 14.4f)
                curveTo(6.9f, 14.4f, 5.9f, 15.4f, 5.9f, 16.6f)
                curveTo(5.9f, 17.9f, 6.9f, 18.8f, 8.2f, 18.8f)
                close()
                moveTo(16.2f, 16.8f)
                curveTo(17.5f, 16.8f, 18.5f, 15.8f, 18.5f, 14.5f)
                curveTo(18.5f, 13.2f, 17.5f, 12.4f, 16.2f, 12.4f)
                curveTo(14.9f, 12.4f, 13.9f, 13.4f, 13.9f, 14.6f)
                curveTo(13.9f, 15.9f, 14.9f, 16.8f, 16.2f, 16.8f)
                close()
            }
        }
    }

    /** Crisp rounded checkmark for active theme tile / selections. */
    val Checkmark: ImageVector by lazy {
        stroked("Checkmark") {
            strokePath(strokeWidth = 2.1f) {
                moveTo(5.5f, 12.5f)
                lineTo(10f, 17f)
                lineTo(18.5f, 7.5f)
            }
        }
    }

    /** Clean outline info circle icon. */
    val InfoOutline: ImageVector by lazy {
        stroked("InfoOutline") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(12f, 4f)
                curveTo(16.42f, 4f, 20f, 7.58f, 20f, 12f)
                curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
                curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
                curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
                close()
                moveTo(12f, 11.2f); lineTo(12f, 16f)
            }
            strokePath(strokeWidth = 2.2f) {
                moveTo(12f, 8.2f); lineTo(12.01f, 8.2f)
            }
        }
    }

    /** Clean outline clipboard paste icon. */
    val PasteOutline: ImageVector by lazy {
        stroked("PasteOutline") {
            strokePath(strokeWidth = 1.75f) {
                moveTo(9f, 5.2f)
                horizontalLineTo(7f)
                curveTo(5.9f, 5.2f, 5f, 6.1f, 5f, 7.2f)
                verticalLineTo(18.5f)
                curveTo(5f, 19.6f, 5.9f, 20.5f, 7f, 20.5f)
                horizontalLineTo(17f)
                curveTo(18.1f, 20.5f, 19f, 19.6f, 19f, 18.5f)
                verticalLineTo(7.2f)
                curveTo(19f, 6.1f, 18.1f, 5.2f, 17f, 5.2f)
                horizontalLineTo(15f)
                moveTo(9.8f, 3.5f)
                horizontalLineTo(14.2f)
                curveTo(14.64f, 3.5f, 15f, 3.86f, 15f, 4.3f)
                verticalLineTo(6.1f)
                curveTo(15f, 6.54f, 14.64f, 6.9f, 14.2f, 6.9f)
                horizontalLineTo(9.8f)
                curveTo(9.36f, 6.9f, 9f, 6.54f, 9f, 6.1f)
                verticalLineTo(4.3f)
                curveTo(9f, 3.86f, 9.36f, 3.5f, 9.8f, 3.5f)
                close()
            }
        }
    }
}
