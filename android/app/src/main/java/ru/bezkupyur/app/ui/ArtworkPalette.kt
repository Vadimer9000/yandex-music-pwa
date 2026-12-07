package ru.bezkupyur.app.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val artworkColors = LruCache<String, Int>(24)
internal val NeutralArtwork = Color(0xFF41414D)

/** Keep the artwork tint inside a luminance range that preserves player text contrast. */
internal fun contrastSafeArtworkColor(color: Color, dark: Boolean): Color {
    val threshold = if (dark) 0.095f else 0.82f
    val adjustment = if (dark) Color.Black else Color.White
    var result = color
    repeat(12) {
        val luminance = result.luminance()
        if ((dark && luminance <= threshold) || (!dark && luminance >= threshold)) return result
        result = lerp(result, adjustment, 0.18f)
    }
    return result
}

/** Keep decorative artwork tint within a range that preserves themed foreground contrast. */
internal fun artworkTintForSurface(color: Color, surface: Color): Color =
    contrastSafeArtworkColor(color, surface.luminance() < 0.5f)

/** Quantized dominant color, sampled at 32px so full-resolution art never blocks the UI. */
internal fun dominantArtworkColor(bitmap: Bitmap): Int {
    val sample = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
    try {
        val pixels = IntArray(32 * 32)
        sample.getPixels(pixels, 0, 32, 0, 0, 32, 32)
        val buckets = HashMap<Int, IntArray>()
        for (pixel in pixels) {
            if (android.graphics.Color.alpha(pixel) < 128) continue
            val r = android.graphics.Color.red(pixel)
            val g = android.graphics.Color.green(pixel)
            val b = android.graphics.Color.blue(pixel)
            // Ignore empty black/white margins. Keep neutral covers neutral.
            val light = (r + g + b) / 3
            if (light < 20 || light > 238) continue
            val key = (r shr 5 shl 6) or (g shr 5 shl 3) or (b shr 5)
            val bucket = buckets.getOrPut(key) { IntArray(4) }
            bucket[0]++; bucket[1] += r; bucket[2] += g; bucket[3] += b
        }
        val winner = buckets.values.maxByOrNull { it[0] } ?: return 0xFF41414D.toInt()
        return android.graphics.Color.rgb(winner[1] / winner[0], winner[2] / winner[0], winner[3] / winner[0])
    } finally {
        if (sample !== bitmap) sample.recycle()
    }
}

@Composable
internal fun rememberArtworkColor(url: String?): Color = rememberArtworkColorState(url).value

/** Defer animated color reads to the smallest drawing scope. */
@Composable
internal fun rememberArtworkColorState(url: String?): State<Color> {
    val context = LocalContext.current
    // Keep the previous tint while loading so a new cover does not flash neutral.
    var target by remember { mutableStateOf(NeutralArtwork) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) {
            target = NeutralArtwork
            return@LaunchedEffect
        }
        artworkColors.get(url)?.let { target = Color(it); return@LaunchedEffect }
        try {
            val result = SingletonImageLoader.get(context).execute(
                ImageRequest.Builder(context).data(url).size(64).allowHardware(false).build())
            if (result is SuccessResult) {
                val color = withContext(Dispatchers.Default) { dominantArtworkColor(result.image.toBitmap()) }
                artworkColors.put(url, color)
                target = Color(color)
            } else {
                target = NeutralArtwork
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A cover is optional: playback and navigation must keep working offline.
            target = NeutralArtwork
        }
    }
    return animateColorAsState(target, tween(450), label = "artwork tint")
}
