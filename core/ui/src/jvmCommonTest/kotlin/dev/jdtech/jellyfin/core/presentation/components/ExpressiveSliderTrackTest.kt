package dev.jdtech.jellyfin.core.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ExpressiveSliderTrackTest {
    @Test
    fun `computeAdaptiveTrackCornerRadii preserves desired radii when segment is wide enough`() {
        val wide =
            computeAdaptiveTrackCornerRadii(
                segmentWidthPx = 80f,
                trackHeightPx = 40f,
                desiredOuterRadiusPx = 20f,
                desiredInnerRadiusPx = 2f,
            )
        assertEquals(20f, wide.outerRadiusPx, 0.001f)
        assertEquals(2f, wide.innerRadiusPx, 0.001f)
    }

    @Test
    fun `computeAdaptiveTrackCornerRadii scales radii proportionally for narrow segments`() {
        val narrow =
            computeAdaptiveTrackCornerRadii(
                segmentWidthPx = 11f,
                trackHeightPx = 40f,
                desiredOuterRadiusPx = 20f,
                desiredInnerRadiusPx = 2f,
            )
        assertEquals(10f, narrow.outerRadiusPx, 0.001f)
        assertEquals(1f, narrow.innerRadiusPx, 0.001f)
        assertEquals(11f, narrow.outerRadiusPx + narrow.innerRadiusPx, 0.001f)
    }

    @Test
    fun `computeAdaptiveTrackCornerRadii handles zero and negative widths safely`() {
        val zero = computeAdaptiveTrackCornerRadii(0f, 40f, 20f, 2f)
        assertEquals(0f, zero.outerRadiusPx, 0.001f)
        assertEquals(0f, zero.innerRadiusPx, 0.001f)

        val negative = computeAdaptiveTrackCornerRadii(-5f, 40f, 20f, 2f)
        assertEquals(0f, negative.outerRadiusPx, 0.001f)
        assertEquals(0f, negative.innerRadiusPx, 0.001f)
    }
}
