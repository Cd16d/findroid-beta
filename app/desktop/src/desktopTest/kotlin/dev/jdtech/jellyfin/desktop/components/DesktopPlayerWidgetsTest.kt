package dev.jdtech.jellyfin.desktop.components

import dev.jdtech.jellyfin.desktop.screens.computePercentageSeekPositionMs
import dev.jdtech.jellyfin.desktop.screens.findAdjacentChapterPositionMs
import dev.jdtech.jellyfin.desktop.screens.nextCycleAudioTrackId
import dev.jdtech.jellyfin.desktop.screens.nextCycleSubtitleTrackId
import dev.jdtech.jellyfin.player.core.controller.PlayerChapterInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerTrackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopPlayerWidgetsTest {
    @Test
    fun `offsetToFraction and fractionToOffset anchor zero at center and snap cleanly`() {
        assertEquals(0.5f, offsetToFraction(0L, -5000L, 5000L), 0.0001f)
        assertEquals(0.0f, offsetToFraction(-5000L, -5000L, 5000L), 0.0001f)
        assertEquals(1.0f, offsetToFraction(5000L, -5000L, 5000L), 0.0001f)
        assertEquals(0.75f, offsetToFraction(2500L, -5000L, 5000L), 0.0001f)
        assertEquals(0.25f, offsetToFraction(-2500L, -5000L, 5000L), 0.0001f)

        assertEquals(0L, fractionToOffset(0.5f, -5000L, 5000L, 50L))
        assertEquals(0L, fractionToOffset(0.502f, -5000L, 5000L, 50L))
        assertEquals(-5000L, fractionToOffset(0.0f, -5000L, 5000L, 50L))
        assertEquals(5000L, fractionToOffset(1.0f, -5000L, 5000L, 50L))
        assertEquals(2500L, fractionToOffset(0.75f, -5000L, 5000L, 50L))
        assertEquals(-2500L, fractionToOffset(0.25f, -5000L, 5000L, 50L))
    }

    @Test
    fun `speedToFraction and fractionToSpeed anchor 1x at center and snap to 0_05 steps`() {
        assertEquals(0.5f, speedToFraction(1.0f, 0.25f, 2.0f), 0.0001f)
        assertEquals(0.0f, speedToFraction(0.25f, 0.25f, 2.0f), 0.0001f)
        assertEquals(1.0f, speedToFraction(2.0f, 0.25f, 2.0f), 0.0001f)

        assertEquals(1.0f, fractionToSpeed(0.5f, 0.25f, 2.0f), 0.0001f)
        assertEquals(0.25f, fractionToSpeed(0.0f, 0.25f, 2.0f), 0.0001f)
        assertEquals(2.0f, fractionToSpeed(1.0f, 0.25f, 2.0f), 0.0001f)
        assertEquals(1.5f, fractionToSpeed(0.75f, 0.25f, 2.0f), 0.0001f)
    }

    @Test
    fun `computeDesktopAmbientBorderAlpha follows smooth ease-out curve`() {
        assertEquals(0.0f, computeDesktopAmbientBorderAlpha(-0.2f), 0.0001f)
        assertEquals(0.0f, computeDesktopAmbientBorderAlpha(0.0f), 0.0001f)
        assertEquals(0.75f, computeDesktopAmbientBorderAlpha(0.5f), 0.0001f)
        assertEquals(1.0f, computeDesktopAmbientBorderAlpha(1.0f), 0.0001f)
        assertEquals(1.0f, computeDesktopAmbientBorderAlpha(1.5f), 0.0001f)
    }

    @Test
    fun `hasDesktopAmbientBlackBars detects letterbox, pillarbox, and shrunk states`() {
        // Exact 16:9 fit has no black bars when fullscreen
        assertFalse(
            hasDesktopAmbientBlackBars(
                containerWidthDp = 1280f,
                containerHeightDp = 720f,
                videoAspectRatio = 16f / 9f,
                isFitMode = true,
                isShrunkOrAnimating = false,
            ),
        )
        // Ultrawide 2.39:1 inside 16:9 container has letterbox bars
        assertTrue(
            hasDesktopAmbientBlackBars(
                containerWidthDp = 1280f,
                containerHeightDp = 720f,
                videoAspectRatio = 2.39f,
                isFitMode = true,
                isShrunkOrAnimating = false,
            ),
        )
        // Crop/Stretch fullscreen disables bars even for ultrawide content
        assertFalse(
            hasDesktopAmbientBlackBars(
                containerWidthDp = 1280f,
                containerHeightDp = 720f,
                videoAspectRatio = 2.39f,
                isFitMode = false,
                isShrunkOrAnimating = false,
            ),
        )
        // Open or animating side panel always exposes ambient surround
        assertTrue(
            hasDesktopAmbientBlackBars(
                containerWidthDp = 1280f,
                containerHeightDp = 720f,
                videoAspectRatio = 16f / 9f,
                isFitMode = false,
                isShrunkOrAnimating = true,
            ),
        )
    }

    @Test
    fun `sampleBgraFrameToGrid converts BGRA bytes to packed ARGB RGB order`() {
        // 4x2 solid frame with B=0x11, G=0x22, R=0x33, A=0xFF
        val srcW = 4
        val srcH = 2
        val bgra = ByteArray(srcW * srcH * 4)
        for (i in 0 until srcW * srcH) {
            bgra[i * 4] = 0x11.toByte() // B
            bgra[i * 4 + 1] = 0x22.toByte() // G
            bgra[i * 4 + 2] = 0x33.toByte() // R
            bgra[i * 4 + 3] = 0xFF.toByte() // A
        }
        val dst = IntArray(4)
        val ok =
            sampleBgraFrameToGrid(
                bgraBytes = bgra,
                srcWidth = srcW,
                srcHeight = srcH,
                dstRgbOut = dst,
                gridW = 2,
                gridH = 2,
            )
        assertTrue(ok)
        val expected = (0xFF shl 24) or (0x33 shl 16) or (0x22 shl 8) or 0x11
        dst.forEach { pixel -> assertEquals(expected, pixel) }

        assertFalse(sampleBgraFrameToGrid(ByteArray(4), 4, 2, dst, 2, 2))
    }

    @Test
    fun `parseDesktopTranscodeReasons extracts and humanizes URL-encoded reasons`() {
        val url =
            "https://example.invalid/videos/123/master.m3u8?TranscodeReasons=VideoCodecNotSupported%2CAudioBitrateExceedsLimit&ApiKey=secret"
        assertEquals(
            listOf("Video codec not supported", "Audio bitrate exceeds limit"),
            parseDesktopTranscodeReasons(url),
        )
        assertTrue(parseDesktopTranscodeReasons(null).isEmpty())
        assertTrue(parseDesktopTranscodeReasons("https://example.invalid/stream.mkv").isEmpty())
    }

    @Test
    fun `player keyboard shortcut track cycle, chapter jump, and percentage seek helpers`() {
        val tracks =
            listOf(
                PlayerTrackInfo(id = 1, title = "English"),
                PlayerTrackInfo(id = 2, title = "Italian"),
            )
        assertEquals(1, nextCycleSubtitleTrackId(tracks, null))
        assertEquals(2, nextCycleSubtitleTrackId(tracks, 1))
        assertNull(nextCycleSubtitleTrackId(tracks, 2))
        assertNull(nextCycleSubtitleTrackId(emptyList(), null))

        assertEquals(1, nextCycleAudioTrackId(tracks, null))
        assertEquals(2, nextCycleAudioTrackId(tracks, 1))
        assertEquals(1, nextCycleAudioTrackId(tracks, 2))
        assertNull(nextCycleAudioTrackId(emptyList(), 1))

        val chapters =
            listOf(
                PlayerChapterInfo(title = "Intro", startPositionMs = 0L),
                PlayerChapterInfo(title = "Act 1", startPositionMs = 60_000L),
                PlayerChapterInfo(title = "Act 2", startPositionMs = 180_000L),
            )
        assertEquals(60_000L, findAdjacentChapterPositionMs(chapters, 10_000L, forward = true))
        assertEquals(180_000L, findAdjacentChapterPositionMs(chapters, 60_000L, forward = true))
        assertNull(findAdjacentChapterPositionMs(chapters, 180_000L, forward = true))
        assertEquals(60_000L, findAdjacentChapterPositionMs(chapters, 100_000L, forward = false))
        assertEquals(0L, findAdjacentChapterPositionMs(chapters, 1_000L, forward = false))

        assertEquals(0L, computePercentageSeekPositionMs(100_000L, 0))
        assertEquals(50_000L, computePercentageSeekPositionMs(100_000L, 5))
        assertEquals(90_000L, computePercentageSeekPositionMs(100_000L, 9))
        assertNull(computePercentageSeekPositionMs(0L, 5))
    }
}
