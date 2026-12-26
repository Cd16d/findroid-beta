package dev.jdtech.jellyfin.utils

import org.jellyfin.sdk.model.api.ImageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopImageUtilsTest {

    @Test
    fun decodeBlurHashPixels_validHashReturnsOpaqueRgbaBytes() {
        val bytes = decodeBlurHashPixels("LEHV6nWB2yk8pyo0adR*.7kCMdnj", width = 32, height = 18)
        assertNotNull(bytes)
        assertEquals(32 * 18 * 4, bytes!!.size)

        var hasNonZeroChannel = false
        for (i in bytes.indices step 4) {
            if (bytes[i].toInt() != 0 || bytes[i + 1].toInt() != 0 || bytes[i + 2].toInt() != 0) {
                hasNonZeroChannel = true
            }
            assertEquals(0xFF, bytes[i + 3].toInt() and 0xFF)
        }
        assertTrue(hasNonZeroChannel)
    }

    @Test
    fun decodeBlurHashPixels_invalidInputsReturnNull() {
        assertNull(decodeBlurHashPixels("", 32, 18))
        assertNull(decodeBlurHashPixels("abc", 32, 18))
        assertNull(decodeBlurHashPixels("LEHV6nWB2yk8pyo0adR*.7kCMdnj", 0, 18))
        assertNull(decodeBlurHashPixels("LEHV6nWB2yk8pyo0adR*.7kCMdnj", 32, -1))
        assertNull(decodeBlurHashPixels("LEHV6nWB2yk8", 32, 18))
    }

    @Test
    fun toOptimizedImageUrl_appendsResizingParamsSafely() {
        assertNull(null.toOptimizedImageUrl(200, 300))
        assertNull("   ".toOptimizedImageUrl(200, 300))

        val noQuery = "https://jellyfin.local/Items/123/Images/Primary"
        assertEquals(
            "https://jellyfin.local/Items/123/Images/Primary?maxWidth=312&maxHeight=468&quality=80",
            noQuery.toOptimizedImageUrl(312, 468),
        )

        val withQuery = "https://jellyfin.local/Items/123/Images/Primary?tag=abc123"
        assertEquals(
            "https://jellyfin.local/Items/123/Images/Primary?tag=abc123&maxWidth=312&maxHeight=468&quality=80",
            withQuery.toOptimizedImageUrl(312, 468),
        )

        val logoWithQueryAndFragment = "https://jellyfin.local/Items/123/Images/Logo?tag=xyz#top"
        assertEquals(
            "https://jellyfin.local/Items/123/Images/Logo?tag=xyz&fillWidth=400&fillHeight=120&quality=80#top",
            logoWithQueryAndFragment.toOptimizedImageUrl(400, 120, imageType = ImageType.LOGO),
        )

        val alreadySized = "https://jellyfin.local/Items/123/Images/Primary?maxWidth=500"
        assertEquals(alreadySized, alreadySized.toOptimizedImageUrl(300, 450))

        val localUri = "file:///tmp/poster.jpg"
        assertEquals(localUri, localUri.toOptimizedImageUrl(300, 450))
    }

    @Test
    fun computeDesktopCarouselBackdropSizePx_quantizesTo64pxBuckets() {
        val (smallW, smallH) = computeDesktopCarouselBackdropSizePx(320f, 1f)
        assertEquals(480, smallW)
        assertEquals(270, smallH)

        val (midW, midH) = computeDesktopCarouselBackdropSizePx(1100f, 1.25f)
        assertEquals(0, midW % 64)
        assertTrue(midW in 480..1600)
        assertEquals((midW * 9) / 16, midH)

        val (largeW, largeH) = computeDesktopCarouselBackdropSizePx(2560f, 2f)
        assertEquals(1600, largeW)
        assertEquals(900, largeH)
    }
}
