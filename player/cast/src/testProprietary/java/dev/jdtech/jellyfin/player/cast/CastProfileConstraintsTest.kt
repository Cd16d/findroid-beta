package dev.jdtech.jellyfin.player.cast

import dev.jdtech.jellyfin.player.cast.devices.Chromecast
import dev.jdtech.jellyfin.player.cast.devices.ChromecastH265
import org.jellyfin.sdk.model.api.CodecType
import org.jellyfin.sdk.model.api.ProfileConditionValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class CastProfileConstraintsTest {

    @Test
    fun `unconstrained original quality returns exact hardware profile instance`() {
        val h264Result =
            Chromecast.deviceProfile.withQualityConstraints(
                maxStreamingBitrate = 12_000_000,
                maxStaticBitrate = 12_000_000,
                maxWidth = null,
                maxHeight = null,
            )
        assertSame(Chromecast.deviceProfile, h264Result)

        val h265Result =
            ChromecastH265.deviceProfile.withQualityConstraints(
                maxStreamingBitrate = 120_000_000,
                maxStaticBitrate = 120_000_000,
                maxWidth = null,
                maxHeight = null,
            )
        assertSame(ChromecastH265.deviceProfile, h265Result)
    }

    @Test
    fun `transcode cap lowers only maxStreamingBitrate while preserving direct play and resolution`() {
        val constrained =
            Chromecast.deviceProfile.withQualityConstraints(
                maxStreamingBitrate = 2_000_000,
                maxStaticBitrate = 12_000_000,
                maxWidth = null,
                maxHeight = null,
            )

        assertNotSame(Chromecast.deviceProfile, constrained)
        assertEquals(2_000_000, constrained.maxStreamingBitrate)
        assertEquals(12_000_000, constrained.maxStaticBitrate)
        assertEquals("1920", constrained.videoConditionValue(ProfileConditionValue.WIDTH))
        assertEquals("1080", constrained.videoConditionValue(ProfileConditionValue.HEIGHT))

        // Shared base profile remains untouched
        assertEquals(12_000_000, Chromecast.deviceProfile.maxStreamingBitrate)
        assertEquals(12_000_000, Chromecast.deviceProfile.maxStaticBitrate)
    }

    @Test
    fun `720p quality clamps width and height on both H264 and H265 profiles`() {
        val h264Constrained =
            Chromecast.deviceProfile.withQualityConstraints(
                maxStreamingBitrate = 4_000_000,
                maxStaticBitrate = 12_000_000,
                maxWidth = 1280,
                maxHeight = 720,
            )
        assertEquals(4_000_000, h264Constrained.maxStreamingBitrate)
        assertEquals("1280", h264Constrained.videoConditionValue(ProfileConditionValue.WIDTH))
        assertEquals("720", h264Constrained.videoConditionValue(ProfileConditionValue.HEIGHT))

        val h265Constrained =
            ChromecastH265.deviceProfile.withQualityConstraints(
                maxStreamingBitrate = 4_000_000,
                maxStaticBitrate = 120_000_000,
                maxWidth = 1280,
                maxHeight = 720,
            )
        assertEquals(4_000_000, h265Constrained.maxStreamingBitrate)
        assertEquals("1280", h265Constrained.videoConditionValue(ProfileConditionValue.WIDTH))
        assertEquals("720", h265Constrained.videoConditionValue(ProfileConditionValue.HEIGHT))
        assertEquals(
            "3840",
            ChromecastH265.deviceProfile.videoConditionValue(ProfileConditionValue.WIDTH),
        )
        assertEquals(
            "2160",
            ChromecastH265.deviceProfile.videoConditionValue(ProfileConditionValue.HEIGHT),
        )
    }

    @Test
    fun `4K quality on 1080p Chromecast clamps to hardware limits`() {
        val constrained =
            Chromecast.deviceProfile.withQualityConstraints(
                maxStreamingBitrate = 40_000_000,
                maxStaticBitrate = 40_000_000,
                maxWidth = 3840,
                maxHeight = 2160,
            )

        assertSame(Chromecast.deviceProfile, constrained)
        assertEquals(12_000_000, constrained.maxStreamingBitrate)
        assertEquals(12_000_000, constrained.maxStaticBitrate)
        assertEquals("1920", constrained.videoConditionValue(ProfileConditionValue.WIDTH))
        assertEquals("1080", constrained.videoConditionValue(ProfileConditionValue.HEIGHT))
    }

    private fun org.jellyfin.sdk.model.api.DeviceProfile.videoConditionValue(
        property: ProfileConditionValue,
    ): String? =
        codecProfiles
            .firstOrNull { it.type == CodecType.VIDEO }
            ?.conditions
            ?.firstOrNull { it.property == property }
            ?.value
}
