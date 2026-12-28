package dev.jdtech.jellyfin.core.presentation.components

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

private const val PQ_M1 = 2610.0 / 16384.0
private const val PQ_M2 = 2523.0 / 32.0
private const val PQ_C1 = 3424.0 / 4096.0
private const val PQ_C2 = 2413.0 / 128.0
private const val PQ_C3 = 2392.0 / 128.0

internal const val PQ_LINEAR_TO_SCRGB = 10_000f / 203f
internal const val HLG_LINEAR_TO_SCRGB = 1_000f / 203f
internal const val SCRGB_SOFT_KNEE = 2.0f
internal const val SCRGB_PEAK_CEILING = 4.0f
internal const val SCRGB_SDR_WINDOW_SOFT_KNEE = 0.70f
internal const val SCRGB_SDR_WINDOW_PEAK_CEILING = 1.0f
private const val SCRGB_MIN_GAMUT_LOBE = -2.0f

private const val HLG_A = 0.17883277
private const val HLG_B = 0.28466892
private const val HLG_C = 0.55991073
private const val HLG_SYSTEM_GAMMA = 1.2
private const val API_ANDROID_14 = 34
private const val API_ANDROID_15 = 35

/** How `PixelCopy` frames from an HDR surface should be decoded into linear scRGB. */
internal enum class HdrCaptureMode {
    DIRECT_BT2020_PQ,
    TAGGED_LINEAR_SCRGB,
    RAW_UNTAGGED_BT2020,
}

/**
 * Selects how HDR `SurfaceView` frames are read back based on Android API level and producer:
 * - API 35+: `Readback.cpp` falls back to `AHardwareBuffer_getDataSpace`, so `BT2020_PQ` works for
 *   both local EGL and external `MediaCodec` surfaces.
 * - API 28–34 with external `MediaCodec` (ExoPlayer): `Surface.getBuffersDataSpace` stays `0`, so
 *   `Readback` defaults to `sRGB`; copying into `EXTENDED_SRGB` preserves raw BT.2020 PQ/HLG code
 *   values for explicit linearization.
 * - API 28–34 with in-process EGL (MPV): EGL updates `Surface.mDataSpace`, so API 34 uses
 *   `BT2020_PQ` directly and API 28–33 uses `LINEAR_EXTENDED_SRGB` with PQ scale compensation.
 */
internal fun resolveHdrCaptureMode(
    sdkInt: Int,
    isExternalCodecSurface: Boolean,
): HdrCaptureMode =
    when {
        sdkInt >= API_ANDROID_15 -> HdrCaptureMode.DIRECT_BT2020_PQ
        isExternalCodecSurface -> HdrCaptureMode.RAW_UNTAGGED_BT2020
        sdkInt >= API_ANDROID_14 -> HdrCaptureMode.DIRECT_BT2020_PQ
        else -> HdrCaptureMode.TAGGED_LINEAR_SCRGB
    }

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
 * Converts a normalized HLG code value `[0, 1]` to scene linear light `[0, 1]` via ITU-R BT.2100.
 */
internal fun hlgToSceneLinearChannel(hlg: Float): Float {
    if (!hlg.isFinite()) return 0f
    val v = hlg.coerceIn(0f, 1f).toDouble()
    if (v <= 0.0) return 0f
    return if (v <= 0.5) {
        (v * v / 3.0).toFloat()
    } else {
        ((exp((v - HLG_C) / HLG_A) + HLG_B) / 12.0).toFloat()
    }
}

/**
 * Converts a normalized BT.2020 linear pixel into linear extended-sRGB (scRGB, BT.709 primaries
 * with `1.0 = 203 nits` SDR white) without clipping wide-gamut negative lobes or extended
 * highlights.
 */
internal fun bt2020LinearToScRgb(
    r2020: Float,
    g2020: Float,
    b2020: Float,
    outR: FloatArray,
    outG: FloatArray,
    outB: FloatArray,
    index: Int,
    luminanceScale: Float = PQ_LINEAR_TO_SCRGB,
) {
    val r = if (r2020.isFinite()) r2020.coerceIn(0f, 1f) else 0f
    val g = if (g2020.isFinite()) g2020.coerceIn(0f, 1f) else 0f
    val b = if (b2020.isFinite()) b2020.coerceIn(0f, 1f) else 0f
    outR[index] = (1.6604910f * r - 0.5876411f * g - 0.0728499f * b) * luminanceScale
    outG[index] = (-0.1245505f * r + 1.1328999f * g - 0.0083494f * b) * luminanceScale
    outB[index] = (-0.0181508f * r - 0.1005789f * g + 1.1187297f * b) * luminanceScale
}

/**
 * Converts a normalized non-linear BT.2020 HLG pixel into linear scRGB (`1.0 = 203 nits`) by
 * applying the ITU-R BT.2100 inverse OETF and 1,000-nit reference OOTF (`gamma = 1.2`) followed by
 * the BT.2020-to-BT.709 gamut transform.
 */
internal fun hlgBt2020ToScRgb(
    rHlg: Float,
    gHlg: Float,
    bHlg: Float,
    outR: FloatArray,
    outG: FloatArray,
    outB: FloatArray,
    index: Int,
) {
    val rs = hlgToSceneLinearChannel(rHlg)
    val gs = hlgToSceneLinearChannel(gHlg)
    val bs = hlgToSceneLinearChannel(bHlg)
    val ys = (0.2627f * rs + 0.6780f * gs + 0.0593f * bs).coerceAtLeast(0f)
    val ootfGain = if (ys > 0f) ys.toDouble().pow(HLG_SYSTEM_GAMMA - 1.0).toFloat() else 0f
    bt2020LinearToScRgb(
        r2020 = rs * ootfGain,
        g2020 = gs * ootfGain,
        b2020 = bs * ootfGain,
        outR = outR,
        outG = outG,
        outB = outB,
        index = index,
        luminanceScale = HLG_LINEAR_TO_SCRGB,
    )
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
