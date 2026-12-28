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
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import java.io.File
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

class DesktopMpvPlayerControllerTest {
    @Test
    fun `default options enable libmpv render API, hwdec auto-copy, and performance tuning`() {
        val map = DesktopMpvPlayerController.DEFAULT_OPTIONS.toMap()
        assertEquals("libmpv", map["vo"])
        assertEquals("auto-copy", map["hwdec"])
        assertEquals("yes", map["sws-fast"])
        assertEquals("fast-bilinear", map["sws-scaler"])
        assertEquals("0", map["vd-lavc-threads"])
        assertEquals("vo", map["framedrop"])
        assertEquals("yes", map["cache"])
        assertEquals("no", map["osc"])
        assertEquals("0", map["osd-level"])
        assertEquals("no", map["sub-use-margins"])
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
    fun `computeRenderDimensions fits native aspect ratio without letterbox or upscaling`() {
        // 16:9 inside 16:9
        assertEquals(
            1920 to 1080,
            DesktopMpvPlayerController.computeRenderDimensions(1920, 1080, 1920, 1080),
        )
        assertEquals(
            1280 to 720,
            DesktopMpvPlayerController.computeRenderDimensions(1280, 720, 3840, 2160),
        )

        // 2.39:1 ultrawide inside 16:9 has zero baked-in letterbox height
        assertEquals(
            1920 to 804,
            DesktopMpvPlayerController.computeRenderDimensions(1920, 1080, 1920, 804),
        )
        assertEquals(
            1280 to 536,
            DesktopMpvPlayerController.computeRenderDimensions(1280, 720, 3840, 1608),
        )
        assertEquals(
            1280 to 532,
            DesktopMpvPlayerController.computeRenderDimensions(1280, 720, 1920, 800),
        )

        // 4:3 inside 16:9 has zero pillarbox width
        assertEquals(
            1440 to 1080,
            DesktopMpvPlayerController.computeRenderDimensions(1920, 1080, 1440, 1080),
        )
        assertEquals(
            960 to 720,
            DesktopMpvPlayerController.computeRenderDimensions(1280, 720, 1440, 1080),
        )

        // Source smaller than viewport avoids upscaling
        assertEquals(
            640 to 360,
            DesktopMpvPlayerController.computeRenderDimensions(1920, 1080, 640, 360),
        )
        assertEquals(
            854 to 480,
            DesktopMpvPlayerController.computeRenderDimensions(1280, 720, 854, 480),
        )

        // Invalid or zero source falls back to clampRenderSize
        assertEquals(
            DesktopMpvPlayerController.clampRenderSize(1920, 1080),
            DesktopMpvPlayerController.computeRenderDimensions(1920, 1080, 0, 0),
        )
        assertEquals(
            DesktopMpvPlayerController.clampRenderSize(2560, 1440),
            DesktopMpvPlayerController.computeRenderDimensions(2560, 1440, -1, 1080),
        )
        assertEquals(
            DesktopMpvPlayerController.clampRenderSize(0, 0),
            DesktopMpvPlayerController.computeRenderDimensions(0, 0, 0, 0),
        )

        // Odd and tiny dimensions round to even integers >= 16
        val (oddW, oddH) = DesktopMpvPlayerController.computeRenderDimensions(1920, 1080, 641, 361)
        assertEquals(640 to 360, oddW to oddH)
        assertTrue(oddW >= 16 && oddW % 2 == 0)
        assertTrue(oddH >= 16 && oddH % 2 == 0)

        val (tinyW, tinyH) = DesktopMpvPlayerController.computeRenderDimensions(4, 4, 1920, 1080)
        assertEquals(16 to 16, tinyW to tinyH)
    }

    @Test
    fun `inferDynamicRange and inferBitDepth classify common mpv video params`() {
        assertNull(DesktopMpvPlayerController.inferDynamicRange(null, null))
        assertNull(DesktopMpvPlayerController.inferDynamicRange("", " "))
        assertEquals("HDR10", DesktopMpvPlayerController.inferDynamicRange("pq", "bt.2020"))
        assertEquals("HDR10", DesktopMpvPlayerController.inferDynamicRange("PQ", null))
        assertEquals("HLG", DesktopMpvPlayerController.inferDynamicRange("hlg", "bt.2020"))
        assertEquals("HLG", DesktopMpvPlayerController.inferDynamicRange("hlg", null))
        assertEquals("SDR", DesktopMpvPlayerController.inferDynamicRange("bt.1886", "bt.2020"))
        assertEquals("SDR", DesktopMpvPlayerController.inferDynamicRange("bt.1886", "bt.709"))
        assertEquals("SDR", DesktopMpvPlayerController.inferDynamicRange(null, "bt.709"))

        assertNull(DesktopMpvPlayerController.inferBitDepth(null))
        assertNull(DesktopMpvPlayerController.inferBitDepth(""))
        assertEquals(10, DesktopMpvPlayerController.inferBitDepth("p010"))
        assertEquals(10, DesktopMpvPlayerController.inferBitDepth("yuv420p10le"))
        assertEquals(12, DesktopMpvPlayerController.inferBitDepth("yuv420p12le"))
        assertEquals(12, DesktopMpvPlayerController.inferBitDepth("p012"))
        assertEquals(8, DesktopMpvPlayerController.inferBitDepth("yuv420p"))
        assertEquals(8, DesktopMpvPlayerController.inferBitDepth("nv12"))
    }

    @Test
    fun `aspectRatioProperties maps FIT, CROP, and STRETCH accurately`() {
        val fit = DesktopMpvPlayerController.aspectRatioProperties(AspectRatioMode.FIT).toMap()
        assertEquals("yes", fit["keepaspect"])
        assertEquals("0.0", fit["panscan"])
        assertEquals("no", fit["video-aspect-override"])

        val crop = DesktopMpvPlayerController.aspectRatioProperties(AspectRatioMode.CROP).toMap()
        assertEquals("yes", crop["keepaspect"])
        assertEquals("1.0", crop["panscan"])
        assertEquals("no", crop["video-aspect-override"])

        val stretch =
            DesktopMpvPlayerController.aspectRatioProperties(AspectRatioMode.STRETCH).toMap()
        assertEquals("no", stretch["keepaspect"])
        assertEquals("0.0", stretch["panscan"])
        assertEquals("no", stretch["video-aspect-override"])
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
                systemVolumeController = NoOpSystemVolumeController,
            )
        controller.load(
            MediaPlaybackRequest(
                itemId = Uuid.random(),
                streamUrl = "https://example.invalid/video.mkv",
                title = "Sample Movie",
            ),
        )
        runBlocking {
            val errorState =
                withTimeout(2_000L) {
                    controller.state.first { it.status == PlaybackStatus.ERROR }
                }
            assertEquals(PlaybackStatus.ERROR, errorState.status)
            assertTrue(errorState.errorMessage?.contains("missing libmpv") == true)
        }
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
                systemVolumeController = NoOpSystemVolumeController,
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
                systemVolumeController = NoOpSystemVolumeController,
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
    fun `system volume hydrates initial state and reports synced bounds`() {
        val fake = FakeSystemVolumeController(initialVolume = 42, initialMuted = true)
        val controller =
            DesktopMpvPlayerController(
                repository = mockk<JellyfinRepository>(relaxed = true),
                libraryLoader = { Result.failure(UnsatisfiedLinkError("missing libmpv")) },
                systemVolumeController = fake,
            )
        try {
            assertTrue(controller.isSystemVolumeSynced)
            assertEquals(100, controller.maxVolumePercent)
            controller.refreshSystemVolume()
            runBlocking {
                val hydrated =
                    withTimeout(2_000L) {
                        controller.state.first { it.volume == 42 && it.isMuted }
                    }
                assertEquals(42, hydrated.volume)
                assertTrue(hydrated.isMuted)
            }
        } finally {
            controller.release()
        }
    }

    @Test
    fun `setVolume and setMuted forward to system volume and clamp to 0-100`() {
        val fake = FakeSystemVolumeController(initialVolume = 30, initialMuted = true)
        val controller =
            DesktopMpvPlayerController(
                repository = mockk<JellyfinRepository>(relaxed = true),
                libraryLoader = { Result.failure(UnsatisfiedLinkError("missing libmpv")) },
                systemVolumeController = fake,
            )
        try {
            controller.refreshSystemVolume()
            runBlocking {
                withTimeout(2_000L) {
                    controller.state.first { it.volume == 30 && it.isMuted }
                }
            }
            controller.setVolume(135)
            assertEquals(100, controller.state.value.volume)
            assertFalse(controller.state.value.isMuted)
            runBlocking {
                withTimeout(2_000L) {
                    while (fake.volumePercent != 100 || fake.isMuted) {
                        kotlinx.coroutines.delay(15L)
                    }
                }
            }
            assertEquals(100, fake.volumePercent)
            assertFalse(fake.isMuted)

            controller.setVolume(-10)
            assertEquals(0, controller.state.value.volume)
            controller.toggleMute()
            assertTrue(controller.state.value.isMuted)
            runBlocking {
                withTimeout(2_000L) {
                    while (fake.volumePercent != 0 || !fake.isMuted) {
                        kotlinx.coroutines.delay(15L)
                    }
                }
            }
            assertEquals(0, fake.volumePercent)
            assertTrue(fake.isMuted)
        } finally {
            controller.release()
        }
    }

    @Test
    fun `external system volume changes propagate to player state`() {
        val fake = FakeSystemVolumeController(initialVolume = 50, initialMuted = false)
        val controller =
            DesktopMpvPlayerController(
                repository = mockk<JellyfinRepository>(relaxed = true),
                libraryLoader = { Result.failure(UnsatisfiedLinkError("missing libmpv")) },
                systemVolumeController = fake,
            )
        try {
            controller.refreshSystemVolume()
            fake.volumePercent = 77
            fake.isMuted = true
            runBlocking {
                val updated =
                    withTimeout(2_000L) {
                        controller.state.first { it.volume == 77 && it.isMuted }
                    }
                assertEquals(77, updated.volume)
                assertTrue(updated.isMuted)
            }
        } finally {
            controller.release()
        }
    }

    @Test
    fun `fallback NoOp system volume keeps 150 max volume`() {
        val controller =
            DesktopMpvPlayerController(
                repository = mockk<JellyfinRepository>(relaxed = true),
                libraryLoader = { Result.failure(UnsatisfiedLinkError("missing libmpv")) },
                systemVolumeController = NoOpSystemVolumeController,
            )
        try {
            assertFalse(controller.isSystemVolumeSynced)
            assertEquals(150, controller.maxVolumePercent)
            controller.setVolume(130)
            assertEquals(130, controller.state.value.volume)
        } finally {
            controller.release()
        }
    }

    @Test
    fun `release closes system volume controller`() {
        val fake = FakeSystemVolumeController(initialVolume = 60, initialMuted = false)
        val controller =
            DesktopMpvPlayerController(
                repository = mockk<JellyfinRepository>(relaxed = true),
                libraryLoader = { Result.failure(UnsatisfiedLinkError("missing libmpv")) },
                systemVolumeController = fake,
            )
        assertFalse(fake.closed)
        controller.release()
        assertTrue(fake.closed)
    }

    @Test
    fun `release immediately mutes pauses stops quits wakes and destroys libmpv`() {
        val fakeHandle = Pointer.createConstant(0x1234L)
        val mockLib = mockk<MpvNativeLibrary>(relaxed = true)
        every { mockLib.mpv_create() } returns fakeHandle
        every { mockLib.mpv_initialize(fakeHandle) } returns 0
        every { mockLib.mpv_set_option_string(any(), any(), any()) } returns 0
        every { mockLib.mpv_set_property(any(), any(), any(), any()) } returns 0
        every { mockLib.mpv_set_property_string(any(), any(), any()) } returns 0
        every { mockLib.mpv_command_async(any(), any(), any()) } returns 0
        every { mockLib.mpv_wait_event(fakeHandle, any()) } returns
            MpvNativeLibrary.MpvEvent().apply { event_id = MpvNativeLibrary.MPV_EVENT_SHUTDOWN }
        every { mockLib.mpv_render_context_create(any(), any(), any()) } answers
            {
                secondArg<Pointer>()
                firstArg<PointerByReference>().value = Pointer.createConstant(0x5678L)
                0
            }

        val controller =
            DesktopMpvPlayerController(
                repository = mockk<JellyfinRepository>(relaxed = true),
                libraryLoader = { Result.success(mockLib) },
                systemVolumeController = NoOpSystemVolumeController,
            )
        controller.load(
            MediaPlaybackRequest(
                itemId = Uuid.random(),
                streamUrl = "https://example.invalid/video.mkv",
                title = "Release Test",
            ),
        )
        runBlocking {
            withTimeout(2_000L) {
                controller.state.first { it.hasActiveMedia }
            }
        }
        // Wait briefly until ensureInitialized finishes creating handle
        val deadline = System.currentTimeMillis() + 2_000L
        while (System.currentTimeMillis() < deadline) {
            val created =
                runCatching { verify(atLeast = 1) { mockLib.mpv_create() } }.isSuccess &&
                    runCatching {
                        verify(atLeast = 1) {
                            mockLib.mpv_render_context_create(any(), any(), any())
                        }
                    }
                        .isSuccess
            if (created) break
            Thread.sleep(10L)
        }

        controller.release()

        verifyOrder {
            mockLib.mpv_set_property(
                fakeHandle,
                "mute",
                MpvNativeLibrary.MPV_FORMAT_FLAG,
                match { it.getInt(0) == 1 },
            )
            mockLib.mpv_set_property(
                fakeHandle,
                "pause",
                MpvNativeLibrary.MPV_FORMAT_FLAG,
                match { it.getInt(0) == 1 },
            )
            mockLib.mpv_command_async(fakeHandle, 0L, arrayOf("stop", null))
            mockLib.mpv_command_async(fakeHandle, 0L, arrayOf("quit", null))
            mockLib.mpv_wakeup(fakeHandle)
        }
        verify(exactly = 1) { mockLib.mpv_terminate_destroy(fakeHandle) }
    }

    private class FakeSystemVolumeController(
        initialVolume: Int,
        initialMuted: Boolean,
    ) : SystemVolumeController {
        @Volatile var volumePercent: Int = initialVolume
        @Volatile var isMuted: Boolean = initialMuted
        @Volatile var closed: Boolean = false

        override val isSupported: Boolean = true

        override fun read(): SystemVolumeSnapshot =
            SystemVolumeSnapshot(volumePercent = volumePercent, isMuted = isMuted)

        override fun setVolume(volumePercent: Int): Boolean {
            this.volumePercent = volumePercent.coerceIn(0, 100)
            return true
        }

        override fun setMuted(muted: Boolean): Boolean {
            this.isMuted = muted
            return true
        }

        override fun close() {
            closed = true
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
