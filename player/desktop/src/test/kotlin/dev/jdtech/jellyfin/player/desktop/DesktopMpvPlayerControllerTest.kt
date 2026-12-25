package dev.jdtech.jellyfin.player.desktop

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.DialogueBoostFilter
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.repository.JellyfinRepository
import io.mockk.mockk
import java.io.File
import kotlin.uuid.Uuid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

class DesktopMpvPlayerControllerTest {
    @Test
    fun `default options enable libmpv render API, hwdec auto-copy, and sws-fast`() {
        val map = DesktopMpvPlayerController.DEFAULT_OPTIONS.toMap()
        assertEquals("libmpv", map["vo"])
        assertEquals("auto-copy", map["hwdec"])
        assertEquals("yes", map["sws-fast"])
        assertEquals("no", map["osc"])
        assertEquals("0", map["osd-level"])
    }

    @Test
    fun `clampRenderSize preserves aspect ratio and enforces even bounds`() {
        assertEquals(1920 to 1080, DesktopMpvPlayerController.clampRenderSize(3840, 2160))
        assertEquals(1280 to 720, DesktopMpvPlayerController.clampRenderSize(1280, 720))
        assertEquals(16 to 16, DesktopMpvPlayerController.clampRenderSize(4, 6))
        val (w, h) = DesktopMpvPlayerController.clampRenderSize(2561, 1081)
        assertTrue(w in 16..1920 && w % 2 == 0)
        assertTrue(h in 16..1080 && h % 2 == 0)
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

    @Test
    fun `setHwdec before initialization persists desiredHwdec and sanitizes input`() {
        val controller =
            DesktopMpvPlayerController(
                repository = mockk<JellyfinRepository>(relaxed = true),
                libraryLoader = { Result.failure(UnsatisfiedLinkError("missing libmpv")) },
            )
        assertEquals("auto-copy", controller.desiredHwdec)

        controller.setHwdec("auto-safe")
        assertEquals("auto-safe", controller.desiredHwdec)

        controller.setHwdec("  no  ")
        assertEquals("no", controller.desiredHwdec)

        controller.setHwdec("   ")
        assertEquals("auto-copy", controller.desiredHwdec)
    }

    @Test
    fun `setSubtitleDelay clamps within supported range and addExternalSubtitle ignores blanks`() {
        val controller =
            DesktopMpvPlayerController(
                repository = mockk<JellyfinRepository>(relaxed = true),
                libraryLoader = { Result.failure(UnsatisfiedLinkError("missing libmpv")) },
            )
        assertEquals(0L, controller.state.value.subtitleDelayMs)

        controller.setSubtitleDelay(1_500L)
        assertEquals(1_500L, controller.state.value.subtitleDelayMs)

        controller.setSubtitleDelay(25_000L)
        assertEquals(10_000L, controller.state.value.subtitleDelayMs)

        controller.setSubtitleDelay(-25_000L)
        assertEquals(-10_000L, controller.state.value.subtitleDelayMs)

        // Blank paths must be safely ignored without throwing or altering state.
        controller.addExternalSubtitle("")
        controller.addExternalSubtitle("   ")
        assertEquals(-10_000L, controller.state.value.subtitleDelayMs)
    }

    @Test
    fun `resolveMpvConfigOptions enables config-dir only when non-empty conf file exists`() {
        assertTrue(DesktopMpvPlayerController.resolveMpvConfigOptions(null).isEmpty())

        val tempDir =
            File(System.getProperty("java.io.tmpdir"), "findroid-mpv-conf-${Uuid.random()}")
        try {
            tempDir.mkdirs()
            assertTrue(DesktopMpvPlayerController.resolveMpvConfigOptions(tempDir).isEmpty())

            val mpvConf = File(tempDir, "mpv.conf")
            mpvConf.writeText("")
            assertTrue(DesktopMpvPlayerController.resolveMpvConfigOptions(tempDir).isEmpty())

            mpvConf.writeText("sub-font-size=48\n")
            val opts = DesktopMpvPlayerController.resolveMpvConfigOptions(tempDir).toMap()
            assertEquals("yes", opts["config"])
            assertEquals(tempDir.absolutePath, opts["config-dir"])
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `libmpv software render context initializes and frees cleanly`() {
        val candidates =
            listOf(
                File(
                    "../../app/desktop/build/compose/binaries/main/app/Findroid/app/resources/libmpv-2.dll",
                ),
                File(
                    "../../app/desktop/build/libmpv-resources/windows/libmpv-2.dll",
                ),
                File(
                    "app/desktop/build/compose/binaries/main/app/Findroid/app/resources/libmpv-2.dll",
                ),
            )
        val dll = candidates.firstOrNull { it.isFile }
        Assume.assumeTrue("Bundled libmpv-2.dll not present", dll != null && dll.isFile)

        val lib = Native.load(dll!!.absolutePath, MpvNativeLibrary::class.java)
        val handle = lib.mpv_create()
        assertNotNull("mpv_create() returned null", handle)
        var renderCtx: Pointer? = null
        try {
            assertEquals(0, lib.mpv_set_option_string(handle!!, "vo", "libmpv"))
            assertEquals(0, lib.mpv_initialize(handle))

            val apiTypeMem = Memory(3L).apply { setString(0, "sw") }
            @Suppress("UNCHECKED_CAST")
            val params =
                MpvNativeLibrary.MpvRenderParam().toArray(2)
                    as Array<MpvNativeLibrary.MpvRenderParam>
            params[0].type = MpvNativeLibrary.MPV_RENDER_PARAM_API_TYPE
            params[0].data = apiTypeMem
            params[0].write()
            params[1].type = MpvNativeLibrary.MPV_RENDER_PARAM_INVALID
            params[1].data = null
            params[1].write()

            val ctxRef = PointerByReference()
            val rc = lib.mpv_render_context_create(ctxRef, handle, params[0].pointer)
            assertEquals("mpv_render_context_create failed with $rc", 0, rc)
            renderCtx = ctxRef.value
            assertNotNull("mpv_render_context_create returned null context", renderCtx)
        } finally {
            renderCtx?.let { lib.mpv_render_context_free(it) }
            handle?.let { lib.mpv_terminate_destroy(it) }
        }
    }
}
