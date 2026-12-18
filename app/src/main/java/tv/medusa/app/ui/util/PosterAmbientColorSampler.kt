package tv.medusa.app.ui.util

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Lightweight 72x72 cached poster/artwork dominant color sampler for subtle ambient tinting
 * when an item lacks a wide panoramic backdrop. Zero real-time blur.
 */
object PosterAmbientColorSampler {

    private val colorCache = LruCache<String, Int>(96)

    suspend fun sample(context: Context, imageUrl: String?): Color? {
        val url = imageUrl?.trim()?.takeIf { it.isNotBlank() } ?: return null
        colorCache.get(url)?.let { return Color(it) }

        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(72, 72)
                    .allowHardware(false)
                    .bitmapConfig(Bitmap.Config.ARGB_8888)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
                val bitmap = result.drawable.toBitmap(width = 72, height = 72, config = Bitmap.Config.ARGB_8888)
                extractProminentColor(bitmap)
            }.getOrNull()
        }

        if (extracted != null) {
            colorCache.put(url, extracted.toArgb())
        }
        return extracted
    }

    private fun extractProminentColor(bitmap: Bitmap): Color? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var rSum = 0f
        var gSum = 0f
        var bSum = 0f
        var totalWeight = 0f

        val hsv = FloatArray(3)
        // Step by 2 pixels -> max 1,296 samples, < 1ms
        for (y in 0 until height step 2) {
            for (x in 0 until width step 2) {
                val pixel = pixels[y * width + x]
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha < 180) continue

                val r = (pixel ushr 16) and 0xFF
                val g = (pixel ushr 8) and 0xFF
                val b = pixel and 0xFF
                android.graphics.Color.RGBToHSV(r, g, b, hsv)

                // Favor vibrant non-black/non-white tones for cinema ambient glow
                val saturation = hsv[1]
                val value = hsv[2]
                if (value < 0.12f || value > 0.96f) continue

                val weight = 0.25f + saturation * 2.2f
                rSum += r * weight
                gSum += g * weight
                bSum += b * weight
                totalWeight += weight
            }
        }

        if (totalWeight <= 0f) return null
        // Clamp brightness well below pure white so foreground typography keeps high contrast
        val rFinal = ((rSum / totalWeight) / 255f * 0.55f).coerceIn(0.03f, 0.45f)
        val gFinal = ((gSum / totalWeight) / 255f * 0.55f).coerceIn(0.03f, 0.45f)
        val bFinal = ((bSum / totalWeight) / 255f * 0.55f).coerceIn(0.04f, 0.52f)
        return Color(red = rFinal, green = gFinal, blue = bFinal, alpha = 1f)
    }
}

@Composable
fun rememberSampledAmbientColor(
    imageUrl: String?,
    fallbackColor: Color = Color(0xFF0A1220),
    debounceMs: Long = 140L
): Color {
    val context = LocalContext.current
    val reduceMotion = MotionPrefs.reduceMotion(context)
    var targetColor by remember { mutableStateOf(fallbackColor) }

    LaunchedEffect(imageUrl) {
        if (imageUrl.isNullOrBlank()) {
            targetColor = fallbackColor
            return@LaunchedEffect
        }
        delay(debounceMs)
        val sampled = PosterAmbientColorSampler.sample(context, imageUrl)
        targetColor = sampled ?: fallbackColor
    }

    val animated by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 420),
        label = "ambientPosterColor"
    )
    return animated
}
