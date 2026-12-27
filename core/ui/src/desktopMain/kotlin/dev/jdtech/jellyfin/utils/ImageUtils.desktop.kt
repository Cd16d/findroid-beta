package dev.jdtech.jellyfin.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import dev.jdtech.jellyfin.platform.DesktopPlatformPaths
import java.io.File
import java.util.LinkedHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.withSign
import org.jellyfin.sdk.model.api.ImageType
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo

private const val BASE83_CHARS =
    "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz#\$%*+,-.:;=?@[]^_{|}~"

private const val MAX_BLURHASH_CACHE_ENTRIES = 160

private val blurHashCacheLock = Any()
private val blurHashPainterCache =
    object : LinkedHashMap<String, BitmapPainter>(MAX_BLURHASH_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, BitmapPainter>?,
        ): Boolean = size > MAX_BLURHASH_CACHE_ENTRIES
    }

private val desktopFilesDir: File by lazy {
    runCatching { File(DesktopPlatformPaths().filesDir.toString()) }.getOrDefault(File("."))
}

/**
 * Decodes a Woltapp BlurHash string into tightly packed `RGBA_8888` bytes (`width * height * 4`).
 * Returns `null` for null, short, or malformed hashes or invalid dimensions.
 */
internal fun decodeBlurHashPixels(
    blurHash: String,
    width: Int,
    height: Int,
    punch: Float = 1.25f,
): ByteArray? {
    if (width <= 0 || height <= 0 || blurHash.length < 6) return null

    val sizeFlag = decodeBase83(blurHash, 0, 1)
    if (sizeFlag < 0) return null
    val numY = (sizeFlag / 9) + 1
    val numX = (sizeFlag % 9) + 1
    val expectedLength = 4 + 2 * numX * numY
    if (blurHash.length != expectedLength) return null

    val quantisedMaxValue = decodeBase83(blurHash, 1, 2)
    if (quantisedMaxValue < 0) return null
    val maxValue = (quantisedMaxValue + 1) / 166f

    val numColors = numX * numY
    val colorsR = FloatArray(numColors)
    val colorsG = FloatArray(numColors)
    val colorsB = FloatArray(numColors)

    val dcValue = decodeBase83(blurHash, 2, 6)
    if (dcValue < 0) return null
    colorsR[0] = srgbToLinear((dcValue shr 16) and 0xFF)
    colorsG[0] = srgbToLinear((dcValue shr 8) and 0xFF)
    colorsB[0] = srgbToLinear(dcValue and 0xFF)

    for (i in 1 until numColors) {
        val acValue = decodeBase83(blurHash, 4 + i * 2, 6 + i * 2)
        if (acValue < 0) return null
        val quantR = acValue / (19 * 19)
        val quantG = (acValue / 19) % 19
        val quantB = acValue % 19
        colorsR[i] = signPow((quantR - 9) / 9f, 2f) * maxValue * punch
        colorsG[i] = signPow((quantG - 9) / 9f, 2f) * maxValue * punch
        colorsB[i] = signPow((quantB - 9) / 9f, 2f) * maxValue * punch
    }

    val cosX =
        Array(width) { x ->
            FloatArray(numX) { i -> cos((PI * x * i) / width).toFloat() }
        }
    val cosY =
        Array(height) { y ->
            FloatArray(numY) { j -> cos((PI * y * j) / height).toFloat() }
        }

    val rgba = ByteArray(width * height * 4)
    var outIndex = 0
    for (y in 0 until height) {
        val cy = cosY[y]
        for (x in 0 until width) {
            val cx = cosX[x]
            var r = 0f
            var g = 0f
            var b = 0f
            var colorIdx = 0
            for (j in 0 until numY) {
                val basisY = cy[j]
                for (i in 0 until numX) {
                    val basis = cx[i] * basisY
                    r += colorsR[colorIdx] * basis
                    g += colorsG[colorIdx] * basis
                    b += colorsB[colorIdx] * basis
                    colorIdx++
                }
            }
            rgba[outIndex++] = linearToSrgb(r).toByte()
            rgba[outIndex++] = linearToSrgb(g).toByte()
            rgba[outIndex++] = linearToSrgb(b).toByte()
            rgba[outIndex++] = 0xFF.toByte()
        }
    }
    return rgba
}

private fun decodeBase83(str: String, start: Int, end: Int): Int {
    var result = 0
    for (i in start until end) {
        val digit = BASE83_CHARS.indexOf(str[i])
        if (digit < 0) return -1
        result = result * 83 + digit
    }
    return result
}

private fun srgbToLinear(value: Int): Float {
    val v = value / 255f
    return if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
}

private fun linearToSrgb(value: Float): Int {
    val v = value.coerceIn(0f, 1f)
    val srgb = if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1f / 2.4f) - 0.055f
    return (srgb * 255f + 0.5f).toInt().coerceIn(0, 255)
}

private fun signPow(value: Float, exp: Float): Float = abs(value).pow(exp).withSign(value)

/**
 * Creates a cached [BitmapPainter] from a BlurHash string for instant Desktop image placeholders.
 * Matches Android's `toBlurHashPainter` API signature.
 */
actual fun String?.toBlurHashPainter(
    width: Int,
    height: Int,
    punch: Float,
): BitmapPainter? {
    if (this.isNullOrEmpty() || width <= 0 || height <= 0) return null
    val key = "$this:$width:$height:$punch"
    synchronized(blurHashCacheLock) {
        blurHashPainterCache[key]?.let {
            return it
        }
    }

    val pixels = decodeBlurHashPixels(this, width, height, punch) ?: return null
    val painter =
        runCatching {
            SkiaImage.makeRaster(
                    ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.OPAQUE),
                    pixels,
                    width * 4,
                )
                .use { BitmapPainter(it.toComposeImageBitmap()) }
        }
            .getOrNull() ?: return null

    synchronized(blurHashCacheLock) { blurHashPainterCache[key] = painter }
    return painter
}

/**
 * Optimizes a Jellyfin image URL or relative local path for Desktop rendering:
 * - For HTTP(S) URLs with positive target dimensions, appends `maxWidth`/`maxHeight`/`quality` (or
 *   `fillWidth`/`fillHeight`/`quality` for [ImageType.LOGO]), preserving any existing query
 *   parameters and fragments and avoiding duplicate size params.
 * - For local relative paths (e.g. `images/$itemId/primary`), resolves against [filesDir].
 */
fun String?.toOptimizedImageUrl(
    targetWidthPx: Int?,
    targetHeightPx: Int?,
    quality: Int = 80,
    imageType: ImageType? = null,
    filesDir: File? = null,
): String? {
    val raw = this?.takeIf { it.isNotBlank() } ?: return null
    val lower = raw.lowercase()
    val isHttp = lower.startsWith("http://") || lower.startsWith("https://")

    if (!isHttp) {
        if (!raw.contains("://")) {
            val baseDir = filesDir ?: desktopFilesDir
            val localFile = File(baseDir, raw)
            if (localFile.exists()) {
                return localFile.toURI().toString()
            }
        }
        return raw
    }

    if (
        targetWidthPx == null || targetHeightPx == null || targetWidthPx <= 0 || targetHeightPx <= 0
    ) {
        return raw
    }

    val fragmentIdx = raw.indexOf('#')
    val baseAndQuery = if (fragmentIdx >= 0) raw.substring(0, fragmentIdx) else raw
    val fragment = if (fragmentIdx >= 0) raw.substring(fragmentIdx) else ""
    val existingQuery = baseAndQuery.substringAfter('?', missingDelimiterValue = "")
    val hasQuery = baseAndQuery.contains('?')

    val queryLower = existingQuery.lowercase()
    if (
        imageType == ImageType.LOGO &&
            (queryLower.contains("fillwidth=") || queryLower.contains("fillheight="))
    ) {
        return raw
    }
    if (
        imageType != ImageType.LOGO &&
            (queryLower.contains("maxwidth=") || queryLower.contains("maxheight="))
    ) {
        return raw
    }

    val params =
        if (imageType == ImageType.LOGO) {
            "fillWidth=$targetWidthPx&fillHeight=$targetHeightPx&quality=$quality"
        } else {
            "maxWidth=$targetWidthPx&maxHeight=$targetHeightPx&quality=$quality"
        }

    val separator =
        when {
            !hasQuery -> "?"
            baseAndQuery.endsWith("?") || baseAndQuery.endsWith("&") -> ""
            else -> "&"
        }
    return "$baseAndQuery$separator$params$fragment"
}

@Composable
actual fun String?.toOptimizedImageModel(
    widthDp: Dp?,
    heightDp: Dp?,
    quality: Int,
    isLogo: Boolean,
): Any? =
    toOptimizedImageUri(
        widthDp = widthDp,
        heightDp = heightDp,
        quality = quality,
        imageType = if (isLogo) ImageType.LOGO else null,
    )

/**
 * Composable variant of [toOptimizedImageUrl] converting `Dp` target bounds with [LocalDensity] so
 * Desktop requests appropriately sized thumbnails from Jellyfin just like Android.
 */
@Composable
fun String?.toOptimizedImageUri(
    widthDp: Dp? = null,
    heightDp: Dp? = null,
    quality: Int = 80,
    imageType: ImageType? = null,
): String? {
    if (this.isNullOrBlank()) return null
    val density = LocalDensity.current
    return remember(this, widthDp, heightDp, quality, imageType, density.density) {
        val targetWidthPx = widthDp?.let { with(density) { it.toPx().roundToInt() } }
        val targetHeightPx = heightDp?.let { with(density) { it.toPx().roundToInt() } }
        toOptimizedImageUrl(
            targetWidthPx = targetWidthPx,
            targetHeightPx = targetHeightPx,
            quality = quality,
            imageType = imageType,
        )
    }
}

/**
 * Computes deterministic 16:9 backdrop dimensions in pixels matching the Desktop Home carousel card
 * size, quantized to 64px buckets within `[480, 1600]` like Android's
 * `computeCarouselBackdropSizePx`.
 */
fun computeDesktopCarouselBackdropSizePx(availableWidthDp: Float, density: Float): Pair<Int, Int> {
    val safeDensity = density.coerceAtLeast(1f)
    val safeAvailableDp = availableWidthDp.coerceAtLeast(1f)
    val pageSpacingDp = 16f
    val cardWidthDp =
        if (safeAvailableDp >= 720f) {
            val rightCardWidthDp = (safeAvailableDp * 0.35f).coerceIn(276f, 365f)
            (safeAvailableDp - pageSpacingDp - rightCardWidthDp).coerceAtLeast(430f)
        } else {
            safeAvailableDp
        }
    val rawWidthPx = (cardWidthDp * safeDensity).toInt()
    val targetWidthPx = (((rawWidthPx + 63) / 64) * 64).coerceIn(480, 1600)
    return targetWidthPx to (targetWidthPx * 9) / 16
}

/** Resolves the card-sized backdrop URI used by Desktop Home carousel items. */
@Composable
fun String?.toCarouselBackdropUri(availableWidthDp: Dp, quality: Int = 80): String? {
    if (this.isNullOrBlank()) return null
    val density = LocalDensity.current
    return remember(this, availableWidthDp, quality, density.density) {
        val (w, h) = computeDesktopCarouselBackdropSizePx(availableWidthDp.value, density.density)
        toOptimizedImageUrl(targetWidthPx = w, targetHeightPx = h, quality = quality)
    }
}
