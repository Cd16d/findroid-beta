package dev.jdtech.jellyfin.player.local.mpv

import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayHdrSupportTest {
    private val fullHdrDisplay = DisplayHdrSupport(supportsHdr10 = true, supportsHlg = true)
    private val sdrDisplay = DisplayHdrSupport.NONE

    @Suppress("DEPRECATION")
    @Test
    fun `fromSupportedHdrTypes maps HDR10 HDR10+ DV and HLG`() {
        assertFalse(DisplayHdrSupport.fromSupportedHdrTypes(null).isHdrSupported)
        assertFalse(DisplayHdrSupport.fromSupportedHdrTypes(intArrayOf()).isHdrSupported)

        val hdr10Only =
            DisplayHdrSupport.fromSupportedHdrTypes(
                intArrayOf(Display.HdrCapabilities.HDR_TYPE_HDR10),
            )
        assertTrue(hdr10Only.supportsHdr10)
        assertFalse(hdr10Only.supportsHlg)

        val hlgOnly =
            DisplayHdrSupport.fromSupportedHdrTypes(
                intArrayOf(Display.HdrCapabilities.HDR_TYPE_HLG),
            )
        assertFalse(hlgOnly.supportsHdr10)
        assertTrue(hlgOnly.supportsHlg)

        val dvOnly =
            DisplayHdrSupport.fromSupportedHdrTypes(
                intArrayOf(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION),
            )
        assertFalse(dvOnly.supportsHdr10)
        assertFalse(dvOnly.supportsHlg)
        assertFalse(dvOnly.isHdrSupported)

        val dvAndPlus =
            DisplayHdrSupport.fromSupportedHdrTypes(
                intArrayOf(
                    Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION,
                    Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS,
                    Display.HdrCapabilities.HDR_TYPE_HLG,
                ),
            )
        assertTrue(dvAndPlus.supportsHdr10)
        assertTrue(dvAndPlus.supportsHlg)
    }

    @Test
    fun `gpu-next on HDR display resolves PQ and HLG native HDR`() {
        assertEquals(
            MpvHdrOutputMode.HDR10,
            resolveMpvHdrOutputMode(
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "pq",
                sourceColormatrix = "bt.2020-ncl",
                targetGamma = "pq",
            ),
        )
        assertEquals(
            MpvHdrOutputMode.HLG,
            resolveMpvHdrOutputMode(
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
                sourceColormatrix = "bt.2020-ncl",
                targetGamma = "hlg",
            ),
        )
        assertEquals(
            MpvHdrOutputMode.HDR10,
            resolveMpvHdrOutputMode(
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "pq",
                sourceColormatrix = "dolbyvision",
                targetGamma = "pq",
            ),
        )
    }

    @Test
    fun `gpu-next fallback to sRGB target reports tone-mapped SDR`() {
        assertEquals(
            MpvHdrOutputMode.TONE_MAPPED_SDR,
            resolveMpvHdrOutputMode(
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "pq",
                sourceColormatrix = "bt.2020-ncl",
                targetGamma = "srgb",
            ),
        )
        assertEquals(
            MpvHdrOutputMode.TONE_MAPPED_SDR,
            resolveMpvHdrOutputMode(
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = null,
                sourceColormatrix = "dolbyvision",
                targetGamma = null,
            ),
        )
    }

    @Test
    fun `SDR display or gpu backend reports tone-mapped SDR for HDR and SDR for SDR`() {
        assertEquals(
            MpvHdrOutputMode.TONE_MAPPED_SDR,
            resolveMpvHdrOutputMode(
                activeVo = "gpu-next",
                displayHdrSupport = sdrDisplay,
                sourceGamma = "pq",
                sourceColormatrix = "bt.2020-ncl",
                targetGamma = "srgb",
            ),
        )
        assertEquals(
            MpvHdrOutputMode.TONE_MAPPED_SDR,
            resolveMpvHdrOutputMode(
                activeVo = "gpu",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
                sourceColormatrix = "bt.2020-ncl",
                targetGamma = "pq",
            ),
        )
        assertEquals(
            MpvHdrOutputMode.SDR,
            resolveMpvHdrOutputMode(
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "bt.1886",
                sourceColormatrix = "bt.709",
                targetGamma = "srgb",
            ),
        )
    }
}
