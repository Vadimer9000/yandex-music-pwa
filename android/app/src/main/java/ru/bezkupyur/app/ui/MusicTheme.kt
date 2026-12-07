package ru.bezkupyur.app.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ru.bezkupyur.app.data.ThemeMode

internal data class MusicPalette(
    val background: Color,
    val surface: Color,
    val raised: Color,
    val divider: Color,
    val muted: Color,
    val text: Color,
    val accent: Color
)

private val DarkPalette = MusicPalette(
    background = Color(0xFF0B0B0E), surface = Color(0xFF141418), raised = Color(0xFF1C1C22),
    divider = Color.White.copy(alpha = 0.06f), muted = Color(0xFFA5A5B2),
    text = Color(0xFFF4F4F7), accent = Color(0xFFF4F4F7)
)
private val LightPalette = MusicPalette(
    background = Color(0xFFF5F5F7), surface = Color(0xFFFFFFFF), raised = Color(0xFFE9E9ED),
    divider = Color.Black.copy(alpha = 0.08f), muted = Color(0xFF686872),
    text = Color(0xFF17171B), accent = Color(0xFF17171B)
)
internal val LocalMusicPalette = staticCompositionLocalOf { DarkPalette }
internal val OfflineGreen = Color(0xFF42B883)

internal val Accent: Color @Composable get() = MaterialTheme.colorScheme.primary
internal val BgDark: Color @Composable get() = MaterialTheme.colorScheme.background
internal val CardDark: Color @Composable get() = MaterialTheme.colorScheme.surface
internal val RaisedDark: Color @Composable get() = MaterialTheme.colorScheme.surfaceVariant
internal val Hairline: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant
internal val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val Ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface

@Composable
fun MusicTheme(themeMode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (dark) DarkPalette else LightPalette
    val colorScheme = if (dark) darkColorScheme(
        primary = palette.accent, onPrimary = palette.background,
        primaryContainer = palette.raised, onPrimaryContainer = palette.text,
        secondary = palette.accent, onSecondary = palette.background,
        secondaryContainer = palette.raised, onSecondaryContainer = palette.text,
        tertiary = palette.muted, onTertiary = palette.background,
        tertiaryContainer = palette.surface, onTertiaryContainer = palette.text,
        surfaceTint = Color.Transparent, inverseSurface = palette.text, inverseOnSurface = palette.background,
        surfaceContainerLowest = palette.background, surfaceContainerLow = palette.surface,
        surfaceContainer = palette.surface, surfaceContainerHigh = palette.raised,
        surfaceContainerHighest = palette.raised, background = palette.background, onBackground = palette.text,
        surface = palette.surface, onSurface = palette.text, surfaceVariant = palette.raised,
        onSurfaceVariant = palette.muted, outline = Color(0xFF777784), outlineVariant = palette.divider
    ) else lightColorScheme(
        primary = palette.accent, onPrimary = Color.White,
        primaryContainer = palette.raised, onPrimaryContainer = palette.text,
        secondary = palette.accent, onSecondary = Color.White,
        secondaryContainer = palette.raised, onSecondaryContainer = palette.text,
        tertiary = palette.muted, onTertiary = Color.White,
        tertiaryContainer = palette.surface, onTertiaryContainer = palette.text,
        surfaceTint = Color.Transparent, inverseSurface = palette.text, inverseOnSurface = palette.background,
        background = palette.background, onBackground = palette.text,
        surface = palette.surface, onSurface = palette.text, surfaceVariant = palette.raised,
        onSurfaceVariant = palette.muted, outline = Color(0xFF777784), outlineVariant = palette.divider
    )
    CompositionLocalProvider(LocalMusicPalette provides palette) {
        MaterialTheme(
        colorScheme = colorScheme,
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
        content = {
            CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground, content = content)
        }
        )
    }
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
