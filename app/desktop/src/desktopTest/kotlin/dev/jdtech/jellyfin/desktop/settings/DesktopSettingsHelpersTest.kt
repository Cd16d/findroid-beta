package dev.jdtech.jellyfin.desktop.settings

import dev.jdtech.jellyfin.desktop.components.clearDirectoryContents
import dev.jdtech.jellyfin.desktop.components.computeDirectorySizeBytes
import dev.jdtech.jellyfin.desktop.components.formatBytesHuman
import dev.jdtech.jellyfin.models.DownloadQualityPreset
import dev.jdtech.jellyfin.models.DownloadQualityPresets
import dev.jdtech.jellyfin.models.UiText
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.Constants.MediaSegmentType
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSettingsHelpersTest {
    @Test
    fun `DownloadQualityPresets save, load, and reset round-trip cleanly`() {
        val prefs = AppPreferences.inMemory()
        assertEquals(
            DownloadQualityPresets.defaultPresets.size,
            DownloadQualityPresets.loadPresets(prefs).size,
        )

        val custom =
            DownloadQualityPreset(
                id = "custom_4k",
                name = UiText.DynamicString("4K Archival"),
                maxBitrateBps = 20_000_000L,
                maxWidth = 3840,
                maxHeight = 2160,
                audioBitrateBps = 384_000L,
                customName = "4K Archival",
            )
        DownloadQualityPresets.savePresets(prefs, DownloadQualityPresets.defaultPresets + custom)

        val loaded = DownloadQualityPresets.loadPresets(prefs)
        assertEquals(DownloadQualityPresets.defaultPresets.size + 1, loaded.size)
        val found = loaded.first { it.id == "custom_4k" }
        assertEquals("4K Archival", found.customName)
        assertEquals(20_000_000L, found.maxBitrateBps)
        assertEquals(2160, found.maxHeight)

        DownloadQualityPresets.resetToDefaults(prefs)
        assertEquals(
            DownloadQualityPresets.defaultPresets.size,
            DownloadQualityPresets.loadPresets(prefs).size,
        )
    }

    @Test
    fun `directory size calculation and clearing handle nested files`() {
        val tempDir = Files.createTempDirectory("findroid-cache-test").toFile()
        try {
            val nested = File(tempDir, "sub").apply { mkdirs() }
            File(tempDir, "a.bin").writeBytes(ByteArray(1024))
            File(nested, "b.bin").writeBytes(ByteArray(2048))

            assertEquals(3072L, computeDirectorySizeBytes(tempDir))
            assertEquals("3.0 KB", formatBytesHuman(3072L))

            val freed = clearDirectoryContents(tempDir)
            assertEquals(3072L, freed)
            assertTrue(tempDir.isDirectory)
            assertEquals(0L, computeDirectorySizeBytes(tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `appLanguage and segment colors persist in AppPreferences`() {
        val prefs = AppPreferences.inMemory()
        assertNull(prefs.getValue(prefs.appLanguage))
        prefs.setValue(prefs.appLanguage, "it")
        assertEquals("it", prefs.getValue(prefs.appLanguage))
        prefs.setValue(prefs.appLanguage, null)
        assertNull(prefs.getValue(prefs.appLanguage))

        prefs.setSegmentColor(MediaSegmentType.INTRO.name, 0xFFE53935L)
        assertEquals(0xFFE53935L, prefs.getSegmentColor(MediaSegmentType.INTRO.name))
    }
}
