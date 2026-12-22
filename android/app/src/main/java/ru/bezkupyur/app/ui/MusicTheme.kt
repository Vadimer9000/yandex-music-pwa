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
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val surfaceBright: Color,
    val surfaceDim: Color,
    val divider: Color,
    val outline: Color,
    val muted: Color,
    val text: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val error: Color,
    val onError: Color
)

private val DarkPalette = MusicPalette(
    background = Color(0xFF0B0B0E), surface = Color(0xFF141418), raised = Color(0xFF1C1C22),
    surfaceContainerLowest = Color(0xFF09090B), surfaceContainerLow = Color(0xFF101014),
    surfaceContainer = Color(0xFF141418), surfaceContainerHigh = Color(0xFF1C1C22),
    surfaceContainerHighest = Color(0xFF24242B), divider = Color.White.copy(alpha = 0.06f),
    surfaceBright = Color(0xFF24242B), surfaceDim = Color(0xFF0B0B0E),
    outline = Color(0xFF777784), muted = Color(0xFFA5A5B2), text = Color(0xFFF4F4F7),
    accent = Color(0xFFE26D44), onAccent = Color(0xFF121213),
    success = Color(0xFF42B883), onSuccess = Color(0xFF062116),
    successContainer = Color(0xFF143D2B), onSuccessContainer = Color(0xFFA6F2C6),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005)
)
private val LightPalette = MusicPalette(
    background = Color(0xFFF5F5F7), surface = Color(0xFFFFFFFF), raised = Color(0xFFE9E9ED),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFAFAFC),
    surfaceContainer = Color(0xFFF5F5F7), surfaceContainerHigh = Color(0xFFEEEEF1),
    surfaceContainerHighest = Color(0xFFE9E9ED), divider = Color.Black.copy(alpha = 0.08f),
    surfaceBright = Color(0xFFFFFFFF), surfaceDim = Color(0xFFE9E9ED),
    outline = Color(0xFF5F606A), muted = Color(0xFF686872), text = Color(0xFF17171B),
    accent = Color(0xFFC24B27), onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF18794E), onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFC7F3D8), onSuccessContainer = Color(0xFF06492D),
    error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF)
)
internal val LocalMusicPalette = staticCompositionLocalOf { DarkPalette }
internal val OfflineGreen: Color @Composable get() = LocalMusicPalette.current.success
/** Warm terracotta-coral accent used across the always-dark immersive player states. */
internal val PlayerAccent: Color = Color(0xFFE26D44)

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
        primary = palette.accent, onPrimary = palette.onAccent,
        primaryContainer = palette.raised, onPrimaryContainer = palette.text,
        secondary = palette.accent, onSecondary = palette.onAccent,
        secondaryContainer = palette.raised, onSecondaryContainer = palette.text,
        tertiary = palette.success, onTertiary = palette.onSuccess,
        tertiaryContainer = palette.successContainer, onTertiaryContainer = palette.onSuccessContainer,
        surfaceTint = Color.Transparent, inverseSurface = palette.text, inverseOnSurface = palette.background,
        surfaceContainerLowest = palette.surfaceContainerLowest, surfaceContainerLow = palette.surfaceContainerLow,
        surfaceContainer = palette.surfaceContainer, surfaceContainerHigh = palette.surfaceContainerHigh,
        surfaceContainerHighest = palette.surfaceContainerHighest, background = palette.background, onBackground = palette.text,
        surfaceBright = palette.surfaceBright, surfaceDim = palette.surfaceDim,
        surface = palette.surface, onSurface = palette.text, surfaceVariant = palette.raised,
        onSurfaceVariant = palette.muted, outline = palette.outline, outlineVariant = palette.divider,
        error = palette.error, onError = palette.onError,
        errorContainer = Color(0xFF93000A), onErrorContainer = palette.error
    ) else lightColorScheme(
        primary = palette.accent, onPrimary = palette.onAccent,
        primaryContainer = palette.raised, onPrimaryContainer = palette.text,
        secondary = palette.accent, onSecondary = palette.onAccent,
        secondaryContainer = palette.raised, onSecondaryContainer = palette.text,
        tertiary = palette.success, onTertiary = palette.onSuccess,
        tertiaryContainer = palette.successContainer, onTertiaryContainer = palette.onSuccessContainer,
        surfaceTint = Color.Transparent, inverseSurface = palette.text, inverseOnSurface = palette.background,
        surfaceContainerLowest = palette.surfaceContainerLowest, surfaceContainerLow = palette.surfaceContainerLow,
        surfaceContainer = palette.surfaceContainer, surfaceContainerHigh = palette.surfaceContainerHigh,
        surfaceContainerHighest = palette.surfaceContainerHighest, background = palette.background, onBackground = palette.text,
        surfaceBright = palette.surfaceBright, surfaceDim = palette.surfaceDim,
        surface = palette.surface, onSurface = palette.text, surfaceVariant = palette.raised,
        onSurfaceVariant = palette.muted, outline = palette.outline, outlineVariant = palette.divider,
        error = palette.error, onError = palette.onError,
        errorContainer = Color(0xFFFFDAD6), onErrorContainer = palette.error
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
