package dev.jdtech.jellyfin.desktop.player

import dev.jdtech.jellyfin.models.FindroidMediaStream
import dev.jdtech.jellyfin.models.FindroidMediaStreamType
import dev.jdtech.jellyfin.models.FindroidTrickplayInfo
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopPlaybackHelperTest {
    @Test
    fun `DesktopVideoQualityOption parses keys and filters tiers by source height and bitrate`() {
        assertEquals(DesktopVideoQualityOption.ORIGINAL, DesktopVideoQualityOption.fromKey(null))
        assertEquals(DesktopVideoQualityOption.Q_720P, DesktopVideoQualityOption.fromKey("720p"))
        assertEquals(
            DesktopVideoQualityOption.ORIGINAL,
            DesktopVideoQualityOption.fromKey("unknown"),
        )

        val for1080p = DesktopVideoQualityOption.availableOptions(1080, 120_000).map { it.key }
        assertEquals(listOf("original", "auto", "1080p", "720p", "480p", "360p"), for1080p)

        val for720pCapped = DesktopVideoQualityOption.availableOptions(720, 4_000).map { it.key }
        assertEquals(listOf("original", "auto", "480p", "360p"), for720pCapped)
    }

    @Test
    fun `DesktopVideoQualityOption handles resolution tiers, fixed keys, and bitrate formatting`() {
        val tiers4k =
            DesktopVideoQualityOption.getAvailableResolutions(
                sourceWidth = 3840,
                sourceHeight = 2160,
                maxBitrateKbps = 0,
            )
        assertEquals(listOf("4K", "1080p", "720p", "360p", "240p"), tiers4k.map { it.name })

        val tiers1080pCapped =
            DesktopVideoQualityOption.getAvailableResolutions(
                sourceWidth = 1920,
                sourceHeight = 1080,
                maxBitrateKbps = 10_000,
            )
        assertEquals(listOf("1080p", "720p", "360p", "240p"), tiers1080pCapped.map { it.name })
        val tier1080p = tiers1080pCapped.first { it.name == "1080p" }
        assertTrue(tier1080p.bitratesBps.all { it <= 10_000_000 })

        val fixed = DesktopVideoQualityOption.fromKey("1080p_10000000")
        assertTrue(fixed.isFixed)
        assertEquals("1080p", fixed.resolutionName)
        assertEquals(10_000_000, fixed.maxBitrateBps)
        assertEquals(1920, fixed.maxWidth)
        assertEquals(1080, fixed.maxHeight)
        assertEquals("1080p • 10 Mbps", fixed.displayLabel)

        val created = DesktopVideoQualityOption.createFixedOption("720p", 1_500_000)
        assertEquals("720p_1500000", created.key)
        assertEquals("720p • 1.5 Mbps", created.displayLabel)

        assertEquals("10 Mbps", DesktopVideoQualityOption.formatBitrate(10_000_000))
        assertEquals("1.5 Mbps", DesktopVideoQualityOption.formatBitrate(1_500_000))
        assertEquals("720 kbps", DesktopVideoQualityOption.formatBitrate(720_000))
        assertEquals("", DesktopVideoQualityOption.formatBitrate(0))

        // Wait: "720p" legacy shorthand resolves to Q_720P with 5 Mbps for backwards compatibility
        val fromLegacy = DesktopVideoQualityOption.fromKey("720p")
        assertEquals(DesktopVideoQualityOption.Q_720P, fromLegacy)
        assertEquals("720p • 5 Mbps", fromLegacy.displayLabel)
    }

    @Test
    fun `selectPreferredStreamIndex matches ISO 639-1 and 639-2 aliases and falls back to default`() {
        val streams =
            listOf(
                stream(
                    index = 1,
                    type = FindroidMediaStreamType.AUDIO,
                    lang = "eng",
                    isDefault = true,
                ),
                stream(
                    index = 2,
                    type = FindroidMediaStreamType.AUDIO,
                    lang = "ita",
                    isDefault = false,
                ),
                stream(
                    index = 3,
                    type = FindroidMediaStreamType.SUBTITLE,
                    lang = "eng",
                    isDefault = true,
                ),
                stream(
                    index = 4,
                    type = FindroidMediaStreamType.SUBTITLE,
                    lang = "fre",
                    isDefault = false,
                ),
            )

        assertEquals(2, selectPreferredStreamIndex(streams, FindroidMediaStreamType.AUDIO, "it"))
        assertEquals(1, selectPreferredStreamIndex(streams, FindroidMediaStreamType.AUDIO, "jpn"))
        assertEquals(
            4,
            selectPreferredStreamIndex(streams, FindroidMediaStreamType.SUBTITLE, "fra"),
        )
        assertNull(selectPreferredStreamIndex(streams, FindroidMediaStreamType.SUBTITLE, "jpn"))
    }

    @Test
    fun `computeTrickplayCoord calculates sheet index and crop coordinates with safe clamping`() {
        val info =
            FindroidTrickplayInfo(
                width = 320,
                height = 180,
                tileWidth = 10,
                tileHeight = 5,
                thumbnailCount = 120,
                interval = 10_000,
                bandwidth = 500_000,
            )

        val first = computeTrickplayCoord(info, -5_000L)
        assertNotNull(first)
        assertEquals(0, first!!.sheetIndex)
        assertEquals(0, first.col)
        assertEquals(0, first.row)
        assertEquals(0, first.srcX)
        assertEquals(0, first.srcY)

        // Position 525s -> index 52 -> sheet 1, indexInSheet 2 -> col 2, row 0
        val secondSheet = computeTrickplayCoord(info, 525_000L)
        assertNotNull(secondSheet)
        assertEquals(1, secondSheet!!.sheetIndex)
        assertEquals(2, secondSheet.col)
        assertEquals(0, secondSheet.row)
        assertEquals(640, secondSheet.srcX)
        assertEquals(0, secondSheet.srcY)

        // Past end clamps to thumbnailCount - 1 = 119 -> sheet 2, indexInSheet 19 -> col 9, row 1
        val last = computeTrickplayCoord(info, 9_999_999L)
        assertNotNull(last)
        assertEquals(2, last!!.sheetIndex)
        assertEquals(9, last.col)
        assertEquals(1, last.row)
        assertEquals(2880, last.srcX)
        assertEquals(180, last.srcY)

        // Invalid zero interval returns null safely
        assertNull(computeTrickplayCoord(info.copy(interval = 0), 10_000L))
    }

    @Test
    fun `buildTranscodingDeviceProfile creates HLS video profile with capped bitrate`() {
        val wrapper = buildTranscodingDeviceProfile(maxBitrateBps = 5_000_000)
        assertEquals(5_000_000, wrapper.sdkProfile.maxStreamingBitrate)
        assertEquals(1, wrapper.sdkProfile.transcodingProfiles.size)
        val tp = wrapper.sdkProfile.transcodingProfiles.first()
        assertEquals(MediaStreamProtocol.HLS, tp.protocol)
        assertTrue(tp.videoCodec.contains("h264"))
    }

    private fun stream(
        index: Int,
        type: FindroidMediaStreamType,
        lang: String,
        isDefault: Boolean,
    ): FindroidMediaStream =
        FindroidMediaStream(
            title = "",
            displayTitle = null,
            language = lang,
            type = type,
            codec = "aac",
            isExternal = false,
            path = null,
            channelLayout = null,
            videoRangeType = null,
            height = null,
            width = null,
            videoDoViTitle = null,
            index = index,
            isDefault = isDefault,
        )
}
