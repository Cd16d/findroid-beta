package dev.jdtech.jellyfin.core.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HdrAmbientMathTest {

    @Test
    fun `computeFixedSurfaceSize downscales proportionally with even dimensions`() {
        assertEquals(320 to 180, computeFixedSurfaceSize(1920, 1080))
        assertEquals(320 to 144, computeFixedSurfaceSize(2400, 1080))
        assertEquals(144 to 320, computeFixedSurfaceSize(1080, 2400))
        assertEquals(320 to 180, computeFixedSurfaceSize(3840, 2160))
    }

    @Test
    fun `computeFixedSurfaceSize handles invalid and small dimensions`() {
        assertEquals(160 to 90, computeFixedSurfaceSize(0, 0))
        assertEquals(160 to 90, computeFixedSurfaceSize(-10, 1080))

        val (smallW, smallH) = computeFixedSurfaceSize(160, 90)
        assertEquals(160, smallW)
        assertEquals(90, smallH)

        val (clampedW, clampedH) = computeFixedSurfaceSize(10, 10)
        assertTrue(clampedW >= HDR_AMBIENT_MIN_SURFACE_DIM)
        assertTrue(clampedH >= HDR_AMBIENT_MIN_SURFACE_DIM)
        assertEquals(0, clampedW % 2)
        assertEquals(0, clampedH % 2)
    }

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
    fun `pqToLinearChannel and linearToPqChannel round-trip across reference luminances`() {
        assertEquals(0f, pqToLinearChannel(0f), 1e-6f)
        assertEquals(0f, linearToPqChannel(0f), 1e-6f)
        assertEquals(1f, pqToLinearChannel(1f), 1e-5f)
        assertEquals(1f, linearToPqChannel(1f), 1e-5f)

        val pq203 = linearToPqChannel(0.0203f)
        assertEquals(0.5807f, pq203, 0.002f)
        assertEquals(0.0203f, pqToLinearChannel(pq203), 1e-4f)

        val pq1000 = linearToPqChannel(0.1f)
        assertEquals(0.7518f, pq1000, 0.002f)
        assertEquals(0.1f, pqToLinearChannel(pq1000), 1e-4f)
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
}
