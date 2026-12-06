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

    @Test
    fun `isEglHlgExtensionSupported detects exact extension token`() {
        assertEquals(null, DisplayHdrSupport.isEglHlgExtensionSupported(null))
        assertEquals(null, DisplayHdrSupport.isEglHlgExtensionSupported("   "))
        assertEquals(
            false,
            DisplayHdrSupport.isEglHlgExtensionSupported(
                "EGL_EXT_gl_colorspace_bt2020_pq EGL_KHR_gl_colorspace",
            ),
        )
        assertEquals(
            false,
            DisplayHdrSupport.isEglHlgExtensionSupported("EGL_EXT_gl_colorspace_bt2020_hlg_foo"),
        )
        assertEquals(
            true,
            DisplayHdrSupport.isEglHlgExtensionSupported(
                "EGL_EXT_gl_colorspace_bt2020_pq EGL_EXT_gl_colorspace_bt2020_hlg EGL_KHR_fence",
            ),
        )
    }

    @Test
    fun `resolveMpvDynamicHdrHints converts HLG to PQ when EGL lacks HLG on HDR10 display`() {
        val noEglHlgDisplay =
            DisplayHdrSupport(
                supportsHdr10 = true,
                supportsHlg = true,
                supportsEglHlg = false,
            )
        assertEquals(
            MpvDynamicHdrHints(
                targetTrc = "pq",
                targetPrim = "bt.2020",
                targetColorspaceHint = "yes",
            ),
            resolveMpvDynamicHdrHints(
                configuredVideoOutput = "gpu-next",
                displayHdrSupport = noEglHlgDisplay,
                sourceGamma = "hlg",
            ),
        )
        assertEquals(
            MpvDynamicHdrHints(
                targetTrc = "pq",
                targetPrim = "bt.2020",
                targetColorspaceHint = "yes",
            ),
            resolveMpvDynamicHdrHints(
                configuredVideoOutput = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
                eglHlgRejected = true,
            ),
        )

        val hlgWithoutHdr10Display =
            DisplayHdrSupport(
                supportsHdr10 = false,
                supportsHlg = true,
                supportsEglHlg = false,
            )
        assertEquals(
            MpvDynamicHdrHints(
                targetTrc = "auto",
                targetPrim = "auto",
                targetColorspaceHint = "no",
            ),
            resolveMpvDynamicHdrHints(
                configuredVideoOutput = "gpu-next",
                displayHdrSupport = hlgWithoutHdr10Display,
                sourceGamma = "hlg",
            ),
        )

        assertEquals(
            MpvDynamicHdrHints(
                targetTrc = "auto",
                targetPrim = "auto",
                targetColorspaceHint = "yes",
            ),
            resolveMpvDynamicHdrHints(
                configuredVideoOutput = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
            ),
        )
        assertEquals(
            MpvDynamicHdrHints(
                targetTrc = "auto",
                targetPrim = "auto",
                targetColorspaceHint = "yes",
            ),
            resolveMpvDynamicHdrHints(
                configuredVideoOutput = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "pq",
            ),
        )
        assertEquals(
            MpvDynamicHdrHints(
                targetTrc = "auto",
                targetPrim = "auto",
                targetColorspaceHint = "yes",
            ),
            resolveMpvDynamicHdrHints(
                configuredVideoOutput = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "bt.1886",
            ),
        )
        assertEquals(
            MpvDynamicHdrHints(
                targetTrc = "auto",
                targetPrim = "auto",
                targetColorspaceHint = "no",
            ),
            resolveMpvDynamicHdrHints(
                configuredVideoOutput = "gpu",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
            ),
        )
    }

    @Test
    fun `shouldFallbackHlgToPq triggers only when HLG fell back to non-HDR target`() {
        assertTrue(
            shouldFallbackHlgToPq(
                configuredVideoOutput = "gpu-next",
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
                targetGamma = "srgb",
                appliedTargetHint = "yes",
                appliedTargetTrc = "auto",
                alreadyRejected = false,
            ),
        )
        assertTrue(
            shouldFallbackHlgToPq(
                configuredVideoOutput = "gpu-next",
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
                targetGamma = "bt.1886",
                appliedTargetHint = "yes",
                appliedTargetTrc = "auto",
                alreadyRejected = false,
            ),
        )
        assertFalse(
            shouldFallbackHlgToPq(
                configuredVideoOutput = "gpu-next",
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
                targetGamma = "hlg",
                appliedTargetHint = "yes",
                appliedTargetTrc = "auto",
                alreadyRejected = false,
            ),
        )
        assertFalse(
            shouldFallbackHlgToPq(
                configuredVideoOutput = "gpu-next",
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
                targetGamma = "pq",
                appliedTargetHint = "yes",
                appliedTargetTrc = "auto",
                alreadyRejected = false,
            ),
        )
        assertFalse(
            shouldFallbackHlgToPq(
                configuredVideoOutput = "gpu-next",
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
                targetGamma = null,
                appliedTargetHint = "yes",
                appliedTargetTrc = "auto",
                alreadyRejected = false,
            ),
        )
        assertFalse(
            shouldFallbackHlgToPq(
                configuredVideoOutput = "gpu-next",
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "hlg",
                targetGamma = "srgb",
                appliedTargetHint = "yes",
                appliedTargetTrc = "auto",
                alreadyRejected = true,
            ),
        )
        assertFalse(
            shouldFallbackHlgToPq(
                configuredVideoOutput = "gpu-next",
                activeVo = "gpu-next",
                displayHdrSupport = fullHdrDisplay,
                sourceGamma = "pq",
                targetGamma = "srgb",
                appliedTargetHint = "yes",
                appliedTargetTrc = "auto",
                alreadyRejected = false,
            ),
        )
    }
}
