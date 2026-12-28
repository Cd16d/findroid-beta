package dev.jdtech.jellyfin.core.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientPlayerSharedTest {
    @Test
    fun `computeAmbientFrameIntervalNanos matches video fps and clamps extremes`() {
        val defaultInterval = computeAmbientFrameIntervalNanos(null)
        assertEquals(1_000_000_000L / 60L, defaultInterval)
        assertEquals(defaultInterval, computeAmbientFrameIntervalNanos(0f))
        assertEquals(defaultInterval, computeAmbientFrameIntervalNanos(Float.NaN))
        assertEquals(defaultInterval, computeAmbientFrameIntervalNanos(120f))
        assertEquals(1_000_000_000L / 15L, computeAmbientFrameIntervalNanos(5f))

        val cinema23976 = computeAmbientFrameIntervalNanos(23.976f)
        assertTrue(cinema23976 in 41_600_000L..41_800_000L)
        assertEquals(1_000_000_000L / 24L, computeAmbientFrameIntervalNanos(24f))
        assertEquals(1_000_000_000L / 30L, computeAmbientFrameIntervalNanos(30f))
        assertEquals(1_000_000_000L / 60L, computeAmbientFrameIntervalNanos(60f))
    }

    @Test
    fun `computeAmbientMinIntervalWithToleranceNanos and interFrameDelayMs suit LTPO cadence`() {
        val interval24 = computeAmbientFrameIntervalNanos(24f)
        assertEquals(
            (interval24 * 0.90).toLong(),
            computeAmbientMinIntervalWithToleranceNanos(interval24),
        )
        assertTrue(computeAmbientInterFrameDelayMs(interval24) > 30L)

        val interval30 = computeAmbientFrameIntervalNanos(30f)
        assertTrue(computeAmbientInterFrameDelayMs(interval30) > 20L)

        val interval60 = computeAmbientFrameIntervalNanos(60f)
        assertEquals(0L, computeAmbientInterFrameDelayMs(interval60))
    }
}
