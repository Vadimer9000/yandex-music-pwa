package ru.bezkupyur.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

internal val Accent = Color(0xFFF4F4F7)
internal val BgDark = Color(0xFF0B0B0E)
internal val CardDark = Color(0xFF141418)
internal val RaisedDark = Color(0xFF1C1C22)
internal val Hairline = Color.White.copy(alpha = 0.06f)
internal val Muted = Color(0xFFA5A5B2)
internal val Ink = Color(0xFFF4F4F7)

@Composable
fun MusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Accent, onPrimary = BgDark,
            primaryContainer = RaisedDark, onPrimaryContainer = Ink,
            secondary = Accent, onSecondary = BgDark,
            secondaryContainer = Color(0xFF1C1C22), onSecondaryContainer = Ink,
            tertiary = Muted, onTertiary = BgDark, tertiaryContainer = CardDark, onTertiaryContainer = Ink,
            surfaceTint = Color.Transparent, inverseSurface = Ink, inverseOnSurface = BgDark,
            surfaceContainerLowest = BgDark, surfaceContainerLow = CardDark, surfaceContainer = CardDark,
            surfaceContainerHigh = Color(0xFF1C1C22), surfaceContainerHighest = Color(0xFF1C1C22),
            background = BgDark, onBackground = Ink,
            surface = CardDark, onSurface = Ink, surfaceVariant = Color(0xFF1C1C22),
            onSurfaceVariant = Muted, outline = Color(0xFF777784), outlineVariant = Hairline),
        typography = Typography(
            headlineLarge = TextStyle(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
            headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
            titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
            titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
            bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum"),
            labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
            labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
            labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp)),
        content = content
    )
}

internal fun trackCount(count: Int): String {
    val n = count % 100
    val word = when {
        n in 11..14 -> "треков"
        count % 10 == 1 -> "трек"
        count % 10 in 2..4 -> "трека"
        else -> "треков"
    }
    return "$count $word"
}

internal fun formatTime(ms: Long): String {
    val sec = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(java.util.Locale.ROOT, sec / 60, sec % 60)
}
