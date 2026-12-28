package dev.jdtech.jellyfin.player.core.domain.utils

import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamUtilsTest {

    @Test
    fun `computePlaybackBitrates keeps direct play unlimited when transcode cap is low`() {
        val result =
            StreamUtils.computePlaybackBitrates(
                selectedQuality = VideoQualityOption.ORIGINAL,
                settingMaxBitrateKbps = 2000,
                deviceMaxBitrateBps = 120_000_000,
            )

        assertEquals(2_000_000, result.maxStreamingBitrate)
        assertEquals(120_000_000, result.maxStaticBitrate)
    }

    @Test
    fun `computePlaybackBitrates caps Auto transcode without capping Direct Play to transcode limit`() {
        val result =
            StreamUtils.computePlaybackBitrates(
                selectedQuality = VideoQualityOption.AUTO,
                settingMaxBitrateKbps = 2000,
                measuredSpeedBps = 20_000_000,
                deviceMaxBitrateBps = 120_000_000,
            )

        assertEquals(2_000_000, result.maxStreamingBitrate)
        assertEquals(20_000_000, result.maxStaticBitrate)
    }

    @Test
    fun `computePlaybackBitrates treats zero transcode cap as unlimited`() {
        val result =
            StreamUtils.computePlaybackBitrates(
                selectedQuality = VideoQualityOption.ORIGINAL,
                settingMaxBitrateKbps = 0,
                deviceMaxBitrateBps = 120_000_000,
            )

        assertEquals(120_000_000, result.maxStreamingBitrate)
        assertEquals(120_000_000, result.maxStaticBitrate)
    }

    @Test
    fun `computePlaybackBitrates respects min of fixed target, transcode cap, and device ceiling`() {
        val fixed1080p8Mbps = VideoQualityOption.createFixedOption("1080p", 8_000_000)

        val cappedByCpu =
            StreamUtils.computePlaybackBitrates(
                selectedQuality = fixed1080p8Mbps,
                settingMaxBitrateKbps = 2000,
                deviceMaxBitrateBps = 12_000_000,
            )
        assertEquals(2_000_000, cappedByCpu.maxStreamingBitrate)

        val cappedBySelected =
            StreamUtils.computePlaybackBitrates(
                selectedQuality = fixed1080p8Mbps,
                settingMaxBitrateKbps = 0,
                deviceMaxBitrateBps = 12_000_000,
            )
        assertEquals(8_000_000, cappedBySelected.maxStreamingBitrate)
    }

    @Test
    fun `VideoQualityOption preference key round trips cleanly`() {
        assertEquals(
            VideoQualityOption.AUTO,
            VideoQualityOption.fromPreferenceKey(VideoQualityOption.AUTO.toPreferenceKey()),
        )
        assertEquals(
            VideoQualityOption.ORIGINAL,
            VideoQualityOption.fromPreferenceKey(VideoQualityOption.ORIGINAL.toPreferenceKey()),
        )

        val fixed = VideoQualityOption.createFixedOption("1080p", 8_000_000)
        val roundTripped = VideoQualityOption.fromPreferenceKey(fixed.toPreferenceKey())
        assertEquals(fixed.type, roundTripped.type)
        assertEquals(fixed.resolutionName, roundTripped.resolutionName)
        assertEquals(fixed.bitrateBps, roundTripped.bitrateBps)
    }

    @Test
    fun `getAvailableResolutions filters tiers and bitrates for 1080p 12Mbps Chromecast ceiling`() {
        val tiers =
            VideoQualityOption.getAvailableResolutions(
                sourceWidth = 3840,
                sourceHeight = 2160,
                maxDeviceWidth = 1920,
                maxDeviceHeight = 1080,
                maxDeviceBitrateBps = 12_000_000,
            )

        assertFalse(tiers.any { it.name == "4K" })
        assertTrue(tiers.any { it.name == "1080p" })
        val fullHdTier = tiers.first { it.name == "1080p" }
        assertTrue(fullHdTier.bitratesBps.all { it <= 12_000_000 })
        assertEquals(10_000_000, fullHdTier.bitratesBps.max())
    }
}
