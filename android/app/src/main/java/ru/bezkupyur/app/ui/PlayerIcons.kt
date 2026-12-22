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

    /** Audio output device icon (speaker / output route). */
    val OutputDevice: ImageVector by lazy {
        stroked("OutputDevice") {
            strokePath {
                moveTo(11f, 5f)
                lineTo(6.5f, 8.8f)
                horizontalLineTo(4f)
                curveTo(3.45f, 8.8f, 3f, 9.25f, 3f, 9.8f)
                verticalLineTo(14.2f)
                curveTo(3f, 14.75f, 3.45f, 15.2f, 4f, 15.2f)
                horizontalLineTo(6.5f)
                lineTo(11f, 19f)
                close()
            }
            strokePath {
                moveTo(15.2f, 8.8f)
                curveTo(16.9f, 10.5f, 16.9f, 13.5f, 15.2f, 15.2f)
            }
            strokePath {
                moveTo(18.2f, 6.2f)
                curveTo(21.2f, 9.2f, 21.2f, 14.8f, 18.2f, 17.8f)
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
}
