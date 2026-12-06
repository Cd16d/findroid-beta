package dev.jdtech.jellyfin.core.presentation.components

import kotlin.math.max
import kotlin.math.pow

private const val PQ_M1 = 2610.0 / 16384.0
private const val PQ_M2 = 2523.0 / 32.0
private const val PQ_C1 = 3424.0 / 4096.0
private const val PQ_C2 = 2413.0 / 128.0
private const val PQ_C3 = 2392.0 / 128.0

internal const val PQ_LINEAR_TO_SCRGB = 10_000f / 203f
internal const val SCRGB_SOFT_KNEE = 2.0f
internal const val SCRGB_PEAK_CEILING = 4.0f
internal const val SCRGB_SDR_WINDOW_SOFT_KNEE = 0.70f
internal const val SCRGB_SDR_WINDOW_PEAK_CEILING = 1.0f
private const val SCRGB_MIN_GAMUT_LOBE = -2.0f

/**
 * Applies a multi-pass 3-tap separable box blur over a single floating-point color channel without
 * clamping extended values.
 */
internal fun applySeparableBlurFloat(
    src: FloatArray,
    dst: FloatArray,
    temp: FloatArray,
    width: Int,
    height: Int,
    passes: Int = 2,
) {
    val count = width * height
    if (width <= 0 || height <= 0 || src.size < count || dst.size < count || temp.size < count) {
        return
    }
    if (passes <= 0) {
        if (src !== dst) {
            src.copyInto(dst, endIndex = count)
        }
        return
    }

    var input = src
    repeat(passes) { pass ->
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val x0 = if (x > 0) x - 1 else 0
                val x2 = if (x < width - 1) x + 1 else width - 1
                temp[rowOffset + x] =
                    (input[rowOffset + x0] + input[rowOffset + x] + input[rowOffset + x2]) / 3f
            }
        }

        for (x in 0 until width) {
            for (y in 0 until height) {
                val y0 = if (y > 0) y - 1 else 0
                val y2 = if (y < height - 1) y + 1 else height - 1
                dst[y * width + x] =
                    (temp[y0 * width + x] + temp[y * width + x] + temp[y2 * width + x]) / 3f
            }
        }

        if (pass == 0 && passes > 1) {
            input = dst
        }
    }
}

/** Converts a normalized ST.2084 PQ code value `[0, 1]` to normalized linear light `[0, 1]`. */
internal fun pqToLinearChannel(pq: Float): Float {
    val clamped = pq.coerceIn(0f, 1f).toDouble()
    if (clamped <= 0.0) return 0f
    val p = clamped.pow(1.0 / PQ_M2)
    val num = max(p - PQ_C1, 0.0)
    val den = PQ_C2 - PQ_C3 * p
    if (den <= 0.0) return 1f
    return (num / den).pow(1.0 / PQ_M1).toFloat()
}

/**
 * Converts a normalized BT.2020 linear pixel (`1.0 = 10,000 nits`) into linear extended-sRGB
 * (scRGB, BT.709 primaries with `1.0 = 203 nits` SDR white) without clipping wide-gamut negative
 * lobes or extended highlights.
 */
internal fun bt2020LinearToScRgb(
    r2020: Float,
    g2020: Float,
    b2020: Float,
    outR: FloatArray,
    outG: FloatArray,
    outB: FloatArray,
    index: Int,
) {
    val r = if (r2020.isFinite()) r2020.coerceIn(0f, 1f) else 0f
    val g = if (g2020.isFinite()) g2020.coerceIn(0f, 1f) else 0f
    val b = if (b2020.isFinite()) b2020.coerceIn(0f, 1f) else 0f
    outR[index] = (1.6604910f * r - 0.5876411f * g - 0.0728499f * b) * PQ_LINEAR_TO_SCRGB
    outG[index] = (-0.1245505f * r + 1.1328999f * g - 0.0083494f * b) * PQ_LINEAR_TO_SCRGB
    outB[index] = (-0.0181508f * r - 0.1005789f * g + 1.1187297f * b) * PQ_LINEAR_TO_SCRGB
}

/**
 * Soft-limits linear scRGB highlights above [softKnee] toward [peakCeiling] while scaling all three
 * channels uniformly so hue and saturation remain faithful, and bounding negative wide-gamut lobes
 * cleanly at [SCRGB_MIN_GAMUT_LOBE].
 */
internal fun softLimitScRgbPixel(
    r: Float,
    g: Float,
    b: Float,
    outR: FloatArray,
    outG: FloatArray,
    outB: FloatArray,
    index: Int,
    softKnee: Float = SCRGB_SOFT_KNEE,
    peakCeiling: Float = SCRGB_PEAK_CEILING,
) {
    val safeR = if (r.isFinite()) r else 0f
    val safeG = if (g.isFinite()) g else 0f
    val safeB = if (b.isFinite()) b else 0f
    val peak = maxOf(safeR, safeG, safeB)
    if (peak <= softKnee) {
        outR[index] = safeR.coerceAtLeast(SCRGB_MIN_GAMUT_LOBE)
        outG[index] = safeG.coerceAtLeast(SCRGB_MIN_GAMUT_LOBE)
        outB[index] = safeB.coerceAtLeast(SCRGB_MIN_GAMUT_LOBE)
        return
    }
    val span = (peakCeiling - softKnee).coerceAtLeast(1e-4f)
    val excess = peak - softKnee
    val mappedPeak = softKnee + span * (excess / (excess + span))
    val scale = mappedPeak / peak
    outR[index] = (safeR * scale).coerceAtLeast(SCRGB_MIN_GAMUT_LOBE)
    outG[index] = (safeG * scale).coerceAtLeast(SCRGB_MIN_GAMUT_LOBE)
    outB[index] = (safeB * scale).coerceAtLeast(SCRGB_MIN_GAMUT_LOBE)
}
