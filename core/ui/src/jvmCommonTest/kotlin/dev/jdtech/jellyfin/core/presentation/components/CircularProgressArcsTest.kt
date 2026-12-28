package dev.jdtech.jellyfin.core.presentation.components

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CircularProgressArcsTest {

    @Test
    fun `trackSweep never goes negative across full 0 to 1 progress range`() {
        val diameters = listOf(16f, 28f, 36f, 40f, 84f)
        for (diameter in diameters) {
            for (step in 0..1000) {
                val progress = step / 1000f
                val arcs =
                    computeCircularProgressArcs(
                        progress = progress,
                        arcDiameterPx = diameter,
                        strokeWidthPx = 3.5f,
                        gapSizePx = 3f,
                        isRoundCap = true,
                    )
                assertTrue(
                    "Expected non-negative trackSweep for diameter=$diameter progress=$progress, got ${arcs.trackSweep}",
                    arcs.trackSweep >= 0f,
                )
                assertTrue(
                    "Expected trackAlpha in 0..1 for diameter=$diameter progress=$progress, got ${arcs.trackAlpha}",
                    arcs.trackAlpha in 0f..1f,
                )
                assertTrue(arcs.activeSweep in 0f..360f)
            }
        }
    }

    @Test
    fun `boundary values at 0 and 1 emit clean open or full circle without track`() {
        val zero =
            computeCircularProgressArcs(
                progress = 0f,
                arcDiameterPx = 28f,
                strokeWidthPx = 3.5f,
                gapSizePx = 3f,
                isRoundCap = true,
            )
        assertEquals(0f, zero.activeSweep, 0.001f)
        assertEquals(360f, zero.trackSweep, 0.001f)
        assertEquals(1f, zero.trackAlpha, 0.001f)

        val full =
            computeCircularProgressArcs(
                progress = 1f,
                arcDiameterPx = 28f,
                strokeWidthPx = 3.5f,
                gapSizePx = 3f,
                isRoundCap = true,
            )
        assertEquals(360f, full.activeSweep, 0.001f)
        assertEquals(0f, full.trackSweep, 0.001f)
        assertEquals(0f, full.trackAlpha, 0.001f)
    }

    @Test
    fun `track disappears cleanly whenever remaining arc is narrower than both gaps`() {
        val arcDiameter = 28f
        val strokeWidth = 3.5f
        val gapSize = 3f
        val gapSweep = ((gapSize + strokeWidth) / (PI.toFloat() * arcDiameter)) * 360f

        // Choose progress where 360 - sweep <= 2 * gapSweep (where Material 3 would draw a negative
        // sweep inversion dot)
        val nearEndSweep = 360f - gapSweep * 1.2f
        val nearEndProgress = nearEndSweep / 360f
        val arcs =
            computeCircularProgressArcs(
                progress = nearEndProgress,
                arcDiameterPx = arcDiameter,
                strokeWidthPx = strokeWidth,
                gapSizePx = gapSize,
                isRoundCap = true,
            )
        assertEquals(0f, arcs.trackSweep, 0.001f)
        assertEquals(0f, arcs.trackAlpha, 0.001f)
    }
}
