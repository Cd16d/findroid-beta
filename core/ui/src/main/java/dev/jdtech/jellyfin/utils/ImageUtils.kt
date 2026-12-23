package dev.jdtech.jellyfin.utils

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.get
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.vanniktech.blurhash.BlurHash
import dev.jdtech.jellyfin.models.FindroidItem
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.jellyfin.sdk.model.api.ImageType
import timber.log.Timber

/**
 * Processes and optimizes an image URI for display:
 * - If local (no scheme), it resolves the path relative to the app's internal files' directory.
 * - If remote (http/https), it appends resizing query parameters based on the target dimensions.
 */
@Composable
fun String?.toOptimizedImageUri(
    widthDp: Dp? = null,
    heightDp: Dp? = null,
    quality: Int = 80,
    imageType: ImageType? = null,
): Uri? =
    this?.let { raw -> remember(raw) { runCatching { Uri.parse(raw) }.getOrNull() } }
        .toOptimizedImageUri(
            widthDp = widthDp,
            heightDp = heightDp,
            quality = quality,
            imageType = imageType,
        )

fun String?.toOptimizedImageUri(
    context: Context,
    targetWidthPx: Int?,
    targetHeightPx: Int?,
    quality: Int = 80,
    imageType: ImageType? = null,
): Uri? =
    this?.let { runCatching { Uri.parse(it) }.getOrNull() }
        .toOptimizedImageUri(
            context = context,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx,
            quality = quality,
            imageType = imageType,
        )

fun String?.toCarouselBackdropUri(context: Context, quality: Int = 80): Uri? =
    this?.let { runCatching { Uri.parse(it) }.getOrNull() }.toCarouselBackdropUri(context, quality)

@Composable
fun Uri?.toOptimizedImageUri(
    widthDp: Dp? = null,
    heightDp: Dp? = null,
    quality: Int = 80,
    imageType: ImageType? = null,
): Uri? {
    if (this == null) return null
    val context = LocalContext.current
    val density = LocalDensity.current

    return remember(this, widthDp, heightDp, quality, imageType) {
        val targetWidthPx = widthDp?.let { with(density) { it.toPx().toInt() } }
        val targetHeightPx = heightDp?.let { with(density) { it.toPx().toInt() } }
        toOptimizedImageUri(
            context = context,
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx,
            quality = quality,
            imageType = imageType,
        )
    }
}

/**
 * Non-composable variant of [toOptimizedImageUri] using explicit pixel target dimensions so both
 * Compose UI and background prefetchers generate identical cache keys.
 */
fun Uri?.toOptimizedImageUri(
    context: Context,
    targetWidthPx: Int?,
    targetHeightPx: Int?,
    quality: Int = 80,
    imageType: ImageType? = null,
): Uri? {
    if (this == null) return null
    val baseUri =
        if (scheme == null) {
            Uri.fromFile(File(context.filesDir, path ?: ""))
        } else {
            this
        }

    return if (
        baseUri.scheme?.startsWith("http") == true &&
            targetWidthPx != null &&
            targetHeightPx != null &&
            targetWidthPx > 0 &&
            targetHeightPx > 0
    ) {
        if (imageType == ImageType.LOGO) {
            baseUri
                .buildUpon()
                .appendQueryParameter("fillWidth", targetWidthPx.toString())
                .appendQueryParameter("fillHeight", targetHeightPx.toString())
                .appendQueryParameter("quality", quality.toString())
                .build()
        } else {
            baseUri
                .buildUpon()
                .appendQueryParameter("maxWidth", targetWidthPx.toString())
                .appendQueryParameter("maxHeight", targetHeightPx.toString())
                .appendQueryParameter("quality", quality.toString())
                .build()
        }
    } else {
        baseUri
    }
}

private fun Context.isTelevision(): Boolean = runCatching {
    packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}
    .getOrDefault(false)

/**
 * Computes deterministic 16:9 backdrop dimensions in pixels matching the actual Home carousel card
 * size on the current device (phone, tablet, or Android TV), quantized to 64px buckets so UI
 * rendering and background prefetching hit the exact same URL and disk cache entry.
 */
fun computeCarouselBackdropSizePx(context: Context): Pair<Int, Int> {
    val displayMetrics = context.resources.displayMetrics
    val density = displayMetrics.density.coerceAtLeast(1f)
    val screenWidthDp = displayMetrics.widthPixels / density
    val screenHeightDp = displayMetrics.heightPixels / density

    return if (context.isTelevision()) {
        val heroHeightDp = (screenHeightDp - 200f).coerceAtLeast(380f)
        val heroWidthDp = heroHeightDp * 16f / 9f
        val rawWidthPx = (heroWidthDp * density).toInt()
        val targetWidthPx = (((rawWidthPx + 63) / 64) * 64).coerceIn(640, 1920)
        targetWidthPx to (targetWidthPx * 9) / 16
    } else {
        val hasNavRail = screenWidthDp >= 840f || screenHeightDp < 480f
        val horizontalChromeDp = (if (hasNavRail) 80f else 0f) + 48f
        val availableWidthDp = (screenWidthDp - horizontalChromeDp).coerceAtLeast(1f)
        val pageSpacingDp = 16f
        val cardWidthDp =
            if (availableWidthDp >= 720f) {
                val rightCardWidthDp = (availableWidthDp * 0.30f).coerceIn(240f, 310f)
                (availableWidthDp - pageSpacingDp - rightCardWidthDp).coerceIn(460f, 840f)
            } else {
                availableWidthDp
            }
        val rawWidthPx = (cardWidthDp * density).toInt()
        val targetWidthPx = (((rawWidthPx + 63) / 64) * 64).coerceIn(480, 1600)
        targetWidthPx to (targetWidthPx * 9) / 16
    }
}

/** Resolves the card-sized backdrop URI used by Home carousel items and background prefetching. */
fun Uri?.toCarouselBackdropUri(context: Context, quality: Int = 80): Uri? {
    val (widthPx, heightPx) = computeCarouselBackdropSizePx(context)
    return toOptimizedImageUri(
        context = context,
        targetWidthPx = widthPx,
        targetHeightPx = heightPx,
        quality = quality,
    )
}

/**
 * Pre-populates Coil's disk cache (with memory cache disabled) for the buffered next-session
 * carousel [items] using the exact same optimized URIs rendered by the carousel UI.
 */
/** Android [CarouselImagePrefetcher] backed by Coil's disk cache. */
class AndroidCarouselImagePrefetcher(private val context: Context) : CarouselImagePrefetcher {
    override suspend fun prefetch(items: List<FindroidItem>, includeLogos: Boolean) {
        prefetchCarouselImages(context = context, items = items, includeLogos = includeLogos)
    }
}

suspend fun prefetchCarouselImages(
    context: Context,
    items: List<FindroidItem>,
    includeLogos: Boolean = false,
) {
    if (items.isEmpty()) return
    val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    val logoWidthPx = (400f * density).toInt()
    val logoHeightPx = (120f * density).toInt()

    val uris = buildList {
        for (item in items) {
            val backdrop =
                item.images.backdrop
                    ?: item.images.showBackdrop
                    ?: item.images.primary
                    ?: item.images.showPrimary
            backdrop?.uri.toCarouselBackdropUri(context)?.let { add(it) }

            if (includeLogos) {
                val logo = item.images.logo ?: item.images.showLogo
                logo
                    ?.uri
                    .toOptimizedImageUri(
                        context = context,
                        targetWidthPx = logoWidthPx,
                        targetHeightPx = logoHeightPx,
                        imageType = ImageType.LOGO,
                    )
                    ?.let { add(it) }
            }
        }
    }

    if (uris.isEmpty()) return
    val imageLoader = SingletonImageLoader.get(context)
    for (uri in uris) {
        currentCoroutineContext().ensureActive()
        try {
            val request =
                ImageRequest.Builder(context)
                    .data(uri)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            imageLoader.execute(request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.d(e, "Failed to prefetch carousel image %s", uri)
        }
    }
}

/** Creates a [BitmapPainter] from a BlurHash string. */
fun String?.toBlurHashPainter(
    width: Int = 64,
    height: Int = 36,
    punch: Float = 1.25f,
): BitmapPainter? {
    if (!this.isNullOrEmpty()) {
        val bitmap =
            BlurHash.decode(
                blurHash = this,
                width = width,
                height = height,
                punch = punch,
            )
        return bitmap?.asImageBitmap()?.let { BitmapPainter(it) }
    } else {
        return null
    }
}

/**
 * Extracts a dominant, vibrant palette color from a BlurHash string, filtering out muddy
 * dark/gray/brown tones and boosting vibrancy. Returns null if invalid or failed.
 */
fun String?.toBlurHashColor(): Color? {
    if (this.isNullOrEmpty()) return null
    return try {
        // Decode an 8x8 bitmap (64 pixels) for accurate spatial color sampling
        val bitmap = BlurHash.decode(blurHash = this, width = 8, height = 8) ?: return null

        val hsv = FloatArray(3)
        var bestColor: Color? = null
        var highestScore = -1f

        var fallbackTotalRed = 0L
        var fallbackTotalGreen = 0L
        var fallbackTotalBlue = 0L

        for (x in 0 until 8) {
            for (y in 0 until 8) {
                val pixel = bitmap[x, y]
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF

                fallbackTotalRed += r
                fallbackTotalGreen += g
                fallbackTotalBlue += b

                android.graphics.Color.colorToHSV(pixel, hsv)
                val hue = hsv[0]
                val saturation = hsv[1]
                val value = hsv[2]

                // Filter out extremes: pure blacks/whites and completely desaturated grays
                if (value <= 0.08f || value >= 0.96f || saturation < 0.16f) {
                    continue
                }

                // Filter out muddy browns (Hue 10°..38°) unless saturation is exceptionally high
                if (hue in 10f..38f && saturation < 0.75f) {
                    continue
                }

                // Score candidate based on saturation and brightness vibrancy
                val score = saturation * 1.5f + value * 0.8f
                if (score > highestScore) {
                    highestScore = score
                    // Balanced vibrant color
                    val targetSaturation = (saturation * 1.15f).coerceIn(0.40f, 0.80f)
                    val targetValue = value.coerceIn(0.50f, 0.85f)
                    val vibrantHsv = floatArrayOf(hue, targetSaturation, targetValue)
                    val vibrantInt = android.graphics.Color.HSVToColor(vibrantHsv)
                    bestColor = Color(vibrantInt)
                }
            }
        }
        bitmap.recycle()

        bestColor
            ?: run {
                // Graceful fallback to average if all pixels were filtered out (e.g. monochrome)
                val avgR = (fallbackTotalRed / 64).toInt()
                val avgG = (fallbackTotalGreen / 64).toInt()
                val avgB = (fallbackTotalBlue / 64).toInt()
                Color(red = avgR, green = avgG, blue = avgB)
            }
    } catch (_: Exception) {
        null
    }
}

private const val BLURHASH_BASE83_CHARS =
    "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz#\$%*+,-.:;=?@[]^_{|}~"

/**
 * Decodes the 24-bit sRGB DC (average) color from BlurHash base-83 indices `2..5` in under 0.05 ms
 * without allocating a bitmap. Returns `null` if the string is missing or malformed.
 */
fun String?.decodeBlurHashColor(): Color? {
    if (this == null || length < 6) return null
    var value = 0
    for (i in 2 until 6) {
        val digit = BLURHASH_BASE83_CHARS.indexOf(this[i])
        if (digit < 0) return null
        value = value * 83 + digit
    }
    val r = (value shr 16) and 0xFF
    val g = (value shr 8) and 0xFF
    val b = value and 0xFF
    return Color(red = r, green = g, blue = b)
}

/**
 * Derived dark cinematic surface tint, luminous ambient glow, and harmonized title/button colors
 * for a hero card.
 */
data class HeroCardColors(
    val surfaceTint: Color,
    val glowColor: Color,
    val titleTint: Color,
    val buttonContainer: Color,
    val buttonContent: Color,
)

val DefaultHeroSurfaceTint = Color(0xFF161922)
val DefaultHeroGlowColor = Color(0xFF4B5568)
val DefaultHeroTitleTint = Color(0xFFE6ECFF)
val DefaultHeroButtonContainer = Color(0xFFDCE4FF)
val DefaultHeroButtonContent = Color(0xFF0E1422)

/**
 * Computes high-contrast dark cinematic [HeroCardColors] directly from the BlurHash DC component so
 * typography, transparent white logos, and primary action buttons remain legible and visually
 * harmonized in both Dark and Light themes.
 */
fun String?.toHeroCardColors(
    fallbackSurface: Color = DefaultHeroSurfaceTint,
    fallbackGlow: Color = DefaultHeroGlowColor,
    fallbackTitleTint: Color = DefaultHeroTitleTint,
    fallbackButtonContainer: Color = DefaultHeroButtonContainer,
    fallbackButtonContent: Color = DefaultHeroButtonContent,
): HeroCardColors {
    val dcColor =
        decodeBlurHashColor()
            ?: return HeroCardColors(
                surfaceTint = fallbackSurface,
                glowColor = fallbackGlow,
                titleTint = fallbackTitleTint,
                buttonContainer = fallbackButtonContainer,
                buttonContent = fallbackButtonContent,
            )
    val (hue, sat, _) = rgbToHsl(dcColor.red, dcColor.green, dcColor.blue)
    if (sat < 0.06f) {
        val neutralSat = sat.coerceAtMost(0.10f)
        return HeroCardColors(
            surfaceTint = hslToColor(hue, sat.coerceAtMost(0.08f), 0.13f),
            glowColor = hslToColor(hue, neutralSat, 0.42f),
            titleTint = hslToColor(hue, sat.coerceAtMost(0.08f), 0.94f),
            buttonContainer = hslToColor(hue, neutralSat, 0.90f),
            buttonContent = hslToColor(hue, neutralSat, 0.10f),
        )
    }
    val surfaceSaturation = (sat * 0.90f).coerceIn(0.24f, 0.58f)
    val glowSaturation = (sat * 1.15f).coerceIn(0.38f, 0.85f)
    val accentSaturation = (sat * 1.05f).coerceIn(0.32f, 0.78f)
    return HeroCardColors(
        surfaceTint = hslToColor(hue, surfaceSaturation, 0.14f),
        glowColor = hslToColor(hue, glowSaturation, 0.48f),
        titleTint = hslToColor(hue, accentSaturation, 0.91f),
        buttonContainer = hslToColor(hue, accentSaturation, 0.86f),
        buttonContent = hslToColor(hue, (sat * 0.95f).coerceIn(0.28f, 0.68f), 0.11f),
    )
}

private fun rgbToHsl(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    if (max == min) return Triple(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h =
        when (max) {
            r -> ((g - b) / d + if (g < b) 6f else 0f)
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } / 6f
    return Triple(h, s, l)
}

private fun hslToColor(h: Float, s: Float, l: Float): Color {
    if (s == 0f) return Color(l, l, l)
    val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
    val p = 2f * l - q
    val r = hueToRgb(p, q, h + 1f / 3f).coerceIn(0f, 1f)
    val g = hueToRgb(p, q, h).coerceIn(0f, 1f)
    val b = hueToRgb(p, q, h - 1f / 3f).coerceIn(0f, 1f)
    return Color(r, g, b)
}

private fun hueToRgb(p: Float, q: Float, tRaw: Float): Float {
    var t = tRaw
    if (t < 0f) t += 1f
    if (t > 1f) t -= 1f
    return when {
        t < 1f / 6f -> p + (q - p) * 6f * t
        t < 1f / 2f -> q
        t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
        else -> p
    }
}
