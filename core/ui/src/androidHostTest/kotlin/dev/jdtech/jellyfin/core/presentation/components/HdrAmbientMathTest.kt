package dev.jdtech.jellyfin.core.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HdrAmbientMathTest {

    @Test
    fun `applySeparableBlurFloat preserves uniform extended float values without clamping`() {
        val width = 4
        val height = 4
        val count = width * height
        val extendedVal = 2.5f
        val src = FloatArray(count) { extendedVal }
        val dst = FloatArray(count)
        val temp = FloatArray(count)

        applySeparableBlurFloat(src = src, dst = dst, temp = temp, width = width, height = height)

        for (value in dst) {
            assertEquals(extendedVal, value, 1e-4f)
        }
    }

    @Test
    fun `applySeparableBlurFloat spreads single impulse symmetrically across neighbors`() {
        val width = 5
        val height = 5
        val count = width * height
        val src = FloatArray(count)
        src[2 * width + 2] = 1f
        val dst = FloatArray(count)
        val temp = FloatArray(count)

        applySeparableBlurFloat(
            src = src,
            dst = dst,
            temp = temp,
            width = width,
            height = height,
            passes = 1,
        )

        val center = dst[2 * width + 2]
        val left = dst[2 * width + 1]
        val right = dst[2 * width + 3]
        val top = dst[1 * width + 2]
        val bottom = dst[3 * width + 2]

        assertEquals(1f / 9f, center, 1e-5f)
        assertEquals(center, left, 1e-5f)
        assertEquals(center, right, 1e-5f)
        assertEquals(center, top, 1e-5f)
        assertEquals(center, bottom, 1e-5f)
        assertEquals(1f, dst.sum(), 1e-4f)
    }

    @Test
    fun `pqToLinearChannel converts reference PQ code values to normalized linear light`() {
        assertEquals(0f, pqToLinearChannel(0f), 1e-6f)
        assertEquals(0f, pqToLinearChannel(-0.25f), 1e-6f)
        assertEquals(1f, pqToLinearChannel(1f), 1e-5f)
        assertEquals(1f, pqToLinearChannel(1.5f), 1e-5f)

        // 203 nits (SDR reference white) -> ~0.0203
        assertEquals(0.0203f, pqToLinearChannel(0.5807f), 2e-4f)
        // 1,000 nits HDR peak -> ~0.1000
        assertEquals(0.1f, pqToLinearChannel(0.7518f), 5e-4f)
    }

    @Test
    fun `computeAmbientBorderAlpha maps progress monotonically within unit interval`() {
        assertEquals(0f, computeAmbientBorderAlpha(0f), 1e-6f)
        assertEquals(1f, computeAmbientBorderAlpha(1f), 1e-6f)
        assertEquals(0.75f, computeAmbientBorderAlpha(0.5f), 1e-6f)
        assertEquals(0f, computeAmbientBorderAlpha(-0.5f), 1e-6f)
        assertEquals(1f, computeAmbientBorderAlpha(1.5f), 1e-6f)

        var prev = computeAmbientBorderAlpha(0f)
        for (step in 1..10) {
            val current = computeAmbientBorderAlpha(step / 10f)
            assertTrue(current >= prev)
            prev = current
        }
    }

    @Test
    fun `hasAmbientBlackBars disables ambient when video fills screen in FIT mode`() {
        assertFalse(
            hasAmbientBlackBars(
                containerWidthDp = 960f,
                containerHeightDp = 540f,
                videoAspectRatio = 16f / 9f,
                isFitMode = true,
                isShrunkOrAnimating = false,
            ),
        )
        // Near-16:9 within 1dp tolerance (540 * 1920 / 1081 ≈ 959.11dp)
        assertFalse(
            hasAmbientBlackBars(
                containerWidthDp = 960f,
                containerHeightDp = 540f,
                videoAspectRatio = 1920f / 1081f,
                isFitMode = true,
                isShrunkOrAnimating = false,
            ),
        )
        // Letterboxed 2.39:1 and pillarboxed 4:3 show bars
        assertTrue(
            hasAmbientBlackBars(
                containerWidthDp = 960f,
                containerHeightDp = 540f,
                videoAspectRatio = 2.39f,
                isFitMode = true,
                isShrunkOrAnimating = false,
            ),
        )
        assertTrue(
            hasAmbientBlackBars(
                containerWidthDp = 960f,
                containerHeightDp = 540f,
                videoAspectRatio = 4f / 3f,
                isFitMode = true,
                isShrunkOrAnimating = false,
            ),
        )
        // ZOOM/FILL mode fills screen when panel is closed
        assertFalse(
            hasAmbientBlackBars(
                containerWidthDp = 960f,
                containerHeightDp = 540f,
                videoAspectRatio = 2.39f,
                isFitMode = false,
                isShrunkOrAnimating = false,
            ),
        )
        // Open or animating side panel always exposes ambient borders
        assertTrue(
            hasAmbientBlackBars(
                containerWidthDp = 960f,
                containerHeightDp = 540f,
                videoAspectRatio = 16f / 9f,
                isFitMode = true,
                isShrunkOrAnimating = true,
            ),
        )
        // Invalid container or aspect dimensions
        assertFalse(
            hasAmbientBlackBars(
                containerWidthDp = 0f,
                containerHeightDp = 540f,
                videoAspectRatio = 16f / 9f,
                isFitMode = true,
                isShrunkOrAnimating = false,
            ),
        )
    }

    @Test
    fun `bt2020LinearToScRgb maps reference whites and preserves wide-gamut lobes`() {
        val outR = FloatArray(4)
        val outG = FloatArray(4)
        val outB = FloatArray(4)

        // 203-nit SDR white -> (1.0, 1.0, 1.0) in scRGB
        bt2020LinearToScRgb(0.0203f, 0.0203f, 0.0203f, outR, outG, outB, 0)
        assertEquals(1.0f, outR[0], 1e-3f)
        assertEquals(1.0f, outG[0], 1e-3f)
        assertEquals(1.0f, outB[0], 1e-3f)

        // 1,000-nit HDR white -> ~(4.926, 4.926, 4.926) in scRGB
        val expected1000 = 1000f / 203f
        bt2020LinearToScRgb(0.1f, 0.1f, 0.1f, outR, outG, outB, 1)
        assertEquals(expected1000, outR[1], 1e-3f)
        assertEquals(expected1000, outG[1], 1e-3f)
        assertEquals(expected1000, outB[1], 1e-3f)

        // Pure BT.2020 red produces negative G/B lobes in scRGB without premature clipping
        bt2020LinearToScRgb(0.1f, 0f, 0f, outR, outG, outB, 2)
        assertTrue(outR[2] > 1.0f)
        assertTrue(outG[2] < 0f)
        assertTrue(outB[2] < 0f)

        // Non-finite inputs sanitize to 0f and negative inputs clamp to 0f
        bt2020LinearToScRgb(Float.NaN, Float.POSITIVE_INFINITY, -0.5f, outR, outG, outB, 3)
        assertEquals(0f, outR[3], 1e-6f)
        assertEquals(0f, outG[3], 1e-6f)
        assertEquals(0f, outB[3], 1e-6f)
    }

    @Test
    fun `softLimitScRgbPixel compresses highlights monotonically while preserving hue and wide gamut`() {
        val outR = FloatArray(4)
        val outG = FloatArray(4)
        val outB = FloatArray(4)

        // Below knee (2.0f): 1:1 pass-through while preserving moderate negative lobes
        softLimitScRgbPixel(1.5f, 0.8f, -0.4f, outR, outG, outB, 0)
        assertEquals(1.5f, outR[0], 1e-6f)
        assertEquals(0.8f, outG[0], 1e-6f)
        assertEquals(-0.4f, outB[0], 1e-6f)

        // Saturated highlight above knee (2.0f): peak compressed below 4.0f and exact hue ratio
        // kept
        val inR = 12f
        val inG = 6f
        val inB = 3f
        softLimitScRgbPixel(inR, inG, inB, outR, outG, outB, 1)
        assertTrue(outR[1] > 2.0f && outR[1] < 4.0f)
        assertEquals(inG / inR, outG[1] / outR[1], 1e-5f)
        assertEquals(inB / inR, outB[1] / outR[1], 1e-5f)

        // Extreme negative wide-gamut lobe bounded at -2.0f
        softLimitScRgbPixel(1.0f, -5.0f, 0.5f, outR, outG, outB, 2)
        assertEquals(1.0f, outR[2], 1e-6f)
        assertEquals(-2.0f, outG[2], 1e-6f)
        assertEquals(0.5f, outB[2], 1e-6f)

        // Non-finite values sanitize to 0f
        softLimitScRgbPixel(Float.NaN, Float.NEGATIVE_INFINITY, 0.25f, outR, outG, outB, 3)
        assertEquals(0f, outR[3], 1e-6f)
        assertEquals(0f, outG[3], 1e-6f)
        assertEquals(0.25f, outB[3], 1e-6f)
    }

    @Test
    fun `softLimitScRgbPixel with SDR-window bounds preserves 100-nit PQ and compresses 500-nit hue accurately`() {
        val outR = FloatArray(2)
        val outG = FloatArray(2)
        val outB = FloatArray(2)

        // 100-nit PQ (~0.01f * 10000/203 ≈ 0.4926f) sits below 0.70f knee and passes 1:1
        val nit100 = 0.01f * PQ_LINEAR_TO_SCRGB
        softLimitScRgbPixel(
            r = nit100,
            g = nit100 * 0.6f,
            b = nit100 * 0.2f,
            outR = outR,
            outG = outG,
            outB = outB,
            index = 0,
            softKnee = SCRGB_SDR_WINDOW_SOFT_KNEE,
            peakCeiling = SCRGB_SDR_WINDOW_PEAK_CEILING,
        )
        assertEquals(nit100, outR[0], 1e-5f)
        assertEquals(nit100 * 0.6f, outG[0], 1e-5f)
        assertEquals(nit100 * 0.2f, outB[0], 1e-5f)

        // 500-nit PQ saturated orange compresses cleanly into (0.70f, 1.0f) with identical hue
        // ratio
        val inR = 0.05f * PQ_LINEAR_TO_SCRGB
        val inG = 0.025f * PQ_LINEAR_TO_SCRGB
        val inB = 0.01f * PQ_LINEAR_TO_SCRGB
        softLimitScRgbPixel(
            r = inR,
            g = inG,
            b = inB,
            outR = outR,
            outG = outG,
            outB = outB,
            index = 1,
            softKnee = SCRGB_SDR_WINDOW_SOFT_KNEE,
            peakCeiling = SCRGB_SDR_WINDOW_PEAK_CEILING,
        )
        assertTrue(
            outR[1] > SCRGB_SDR_WINDOW_SOFT_KNEE && outR[1] < SCRGB_SDR_WINDOW_PEAK_CEILING,
        )
        assertEquals(inG / inR, outG[1] / outR[1], 1e-5f)
        assertEquals(inB / inR, outB[1] / outR[1], 1e-5f)
    }

    @Test
    fun `hlgToSceneLinearChannel converts reference HLG code values to scene linear light`() {
        assertEquals(0f, hlgToSceneLinearChannel(0f), 1e-6f)
        assertEquals(0f, hlgToSceneLinearChannel(-0.5f), 1e-6f)
        assertEquals(0f, hlgToSceneLinearChannel(Float.NaN), 1e-6f)
        assertEquals(1f / 12f, hlgToSceneLinearChannel(0.5f), 1e-5f)
        // Continuous across 0.5 boundary
        assertEquals(hlgToSceneLinearChannel(0.4999f), hlgToSceneLinearChannel(0.5001f), 5e-4f)
        // 75% HLG reference white
        assertEquals(0.26496f, hlgToSceneLinearChannel(0.75f), 2e-4f)
        assertEquals(1f, hlgToSceneLinearChannel(1f), 1e-5f)
        assertEquals(1f, hlgToSceneLinearChannel(1.5f), 1e-5f)
    }

    @Test
    fun `hlgBt2020ToScRgb maps reference whites and preserves wide-gamut lobes`() {
        val outR = FloatArray(5)
        val outG = FloatArray(5)
        val outB = FloatArray(5)

        // 75% HLG reference white -> ~1.0 in scRGB (203 nits)
        hlgBt2020ToScRgb(0.75f, 0.75f, 0.75f, outR, outG, outB, 0)
        assertEquals(1.0f, outR[0], 2e-2f)
        assertEquals(1.0f, outG[0], 2e-2f)
        assertEquals(1.0f, outB[0], 2e-2f)

        // 100% HLG peak -> 1000/203 ≈ 4.926 in scRGB
        val expectedPeak = 1000f / 203f
        hlgBt2020ToScRgb(1f, 1f, 1f, outR, outG, outB, 1)
        assertEquals(expectedPeak, outR[1], 1e-2f)
        assertEquals(expectedPeak, outG[1], 1e-2f)
        assertEquals(expectedPeak, outB[1], 1e-2f)

        // 50% HLG mid-grey: (1/12)^1.2 * (1000/203) ≈ 0.250
        hlgBt2020ToScRgb(0.5f, 0.5f, 0.5f, outR, outG, outB, 2)
        assertEquals(0.25f, outR[2], 1e-2f)
        assertEquals(0.25f, outG[2], 1e-2f)
        assertEquals(0.25f, outB[2], 1e-2f)

        // Pure BT.2020 red expands red above 1.0 and yields negative G/B wide-gamut lobes
        hlgBt2020ToScRgb(0.75f, 0f, 0f, outR, outG, outB, 3)
        assertTrue(outR[3] > 1.0f)
        assertTrue(outG[3] < 0f)
        assertTrue(outB[3] < 0f)

        // Non-finite values sanitize cleanly to 0f
        hlgBt2020ToScRgb(
            Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY,
            outR,
            outG,
            outB,
            4,
        )
        assertEquals(0f, outR[4], 1e-6f)
        assertEquals(0f, outG[4], 1e-6f)
        assertEquals(0f, outB[4], 1e-6f)
    }

    @Test
    fun `resolveHdrCaptureMode selects capture strategy by API level and codec surface`() {
        assertEquals(
            HdrCaptureMode.TAGGED_LINEAR_SCRGB,
            resolveHdrCaptureMode(sdkInt = 28, isExternalCodecSurface = false),
        )
        assertEquals(
            HdrCaptureMode.TAGGED_LINEAR_SCRGB,
            resolveHdrCaptureMode(sdkInt = 33, isExternalCodecSurface = false),
        )
        assertEquals(
            HdrCaptureMode.RAW_UNTAGGED_BT2020,
            resolveHdrCaptureMode(sdkInt = 28, isExternalCodecSurface = true),
        )
        assertEquals(
            HdrCaptureMode.RAW_UNTAGGED_BT2020,
            resolveHdrCaptureMode(sdkInt = 33, isExternalCodecSurface = true),
        )
        assertEquals(
            HdrCaptureMode.RAW_UNTAGGED_BT2020,
            resolveHdrCaptureMode(sdkInt = 34, isExternalCodecSurface = true),
        )
        assertEquals(
            HdrCaptureMode.DIRECT_BT2020_PQ,
            resolveHdrCaptureMode(sdkInt = 34, isExternalCodecSurface = false),
        )
        assertEquals(
            HdrCaptureMode.DIRECT_BT2020_PQ,
            resolveHdrCaptureMode(sdkInt = 35, isExternalCodecSurface = false),
        )
        assertEquals(
            HdrCaptureMode.DIRECT_BT2020_PQ,
            resolveHdrCaptureMode(sdkInt = 35, isExternalCodecSurface = true),
        )
        assertEquals(
            HdrCaptureMode.DIRECT_BT2020_PQ,
            resolveHdrCaptureMode(sdkInt = 37, isExternalCodecSurface = true),
        )
    }
}
