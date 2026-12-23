package dev.jdtech.jellyfin.player.desktop

import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.DialogueBoostFilter
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.repository.JellyfinRepository
import io.mockk.mockk
import kotlin.uuid.Uuid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopMpvPlayerControllerTest {
    @Test
    fun `default options enable gpu-next, hwdec auto-safe, and HDR colorspace hint`() {
        val map = DesktopMpvPlayerController.DEFAULT_OPTIONS.toMap()
        assertEquals("gpu-next", map["vo"])
        assertEquals("auto-safe", map["hwdec"])
        assertEquals("yes", map["target-colorspace-hint"])
        assertEquals("no", map["osc"])
    }

    @Test
    fun `aspectRatioProperties maps FIT, CROP, and STRETCH accurately`() {
        val fit = DesktopMpvPlayerController.aspectRatioProperties(AspectRatioMode.FIT).toMap()
        assertEquals("yes", fit["keepaspect"])
        assertEquals("0.0", fit["panscan"])

        val crop = DesktopMpvPlayerController.aspectRatioProperties(AspectRatioMode.CROP).toMap()
        assertEquals("yes", crop["keepaspect"])
        assertEquals("1.0", crop["panscan"])

        val stretch =
            DesktopMpvPlayerController.aspectRatioProperties(AspectRatioMode.STRETCH).toMap()
        assertEquals("no", stretch["keepaspect"])
        assertEquals("0.0", stretch["panscan"])
    }

    @Test
    fun `DialogueBoostFilter builds empty string at 0 and valid ffmpeg chain for levels 1 to 3`() {
        assertEquals("", DialogueBoostFilter.buildFilterChain(0))
        for (level in 1..3) {
            val chain = DialogueBoostFilter.buildFilterChain(level)
            assertTrue(chain.contains("equalizer="))
            assertTrue(chain.contains("acompressor="))
            assertTrue(chain.contains("alimiter="))
        }
    }

    @Test
    fun `loader prioritizes bundled compose resources directory on Windows and Linux`() {
        val win = MpvNativeLoader.candidatePaths(resourcesDir = null, osName = "Windows 11")
        assertTrue(win.contains("libmpv-2"))

        val linux = MpvNativeLoader.candidatePaths(resourcesDir = null, osName = "Linux")
        assertTrue(linux.contains("mpv"))
        assertTrue(linux.contains("libmpv.so.2"))
    }

    @Test
    fun `controller surfaces clear error state when libmpv is unavailable`() {
        val controller =
            DesktopMpvPlayerController(
                repository = mockk<JellyfinRepository>(relaxed = true),
                libraryLoader = { Result.failure(UnsatisfiedLinkError("missing libmpv")) },
            )
        controller.load(
            MediaPlaybackRequest(
                itemId = Uuid.random(),
                streamUrl = "https://example.invalid/video.mkv",
                title = "Sample Movie",
            ),
        )
        assertEquals(PlaybackStatus.ERROR, controller.state.value.status)
        assertTrue(controller.state.value.errorMessage?.contains("missing libmpv") == true)
        assertEquals(AspectRatioMode.CROP, controller.cycleAspectRatioMode())
        assertEquals(AspectRatioMode.STRETCH, controller.cycleAspectRatioMode())
        assertEquals(AspectRatioMode.FIT, controller.cycleAspectRatioMode())
    }
}
