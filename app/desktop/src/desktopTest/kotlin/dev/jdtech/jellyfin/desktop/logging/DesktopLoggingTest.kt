package dev.jdtech.jellyfin.desktop.logging

import ch.qos.logback.classic.Level
import dev.jdtech.jellyfin.platform.LogSanitizer
import dev.jdtech.jellyfin.platform.Logger
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopLoggingTest {
    @Test
    fun `isDebugMode parses system property and env var`() {
        assertTrue(DesktopLogging.isDebugMode(sysProp = "true", envVar = null))
        assertTrue(DesktopLogging.isDebugMode(sysProp = "1", envVar = null))
        assertTrue(DesktopLogging.isDebugMode(sysProp = null, envVar = "TRUE"))
        assertFalse(DesktopLogging.isDebugMode(sysProp = "false", envVar = "true"))
        assertFalse(DesktopLogging.isDebugMode(sysProp = null, envVar = null))
    }

    @Test
    fun `resolveLogLevel honors debug default and explicit overrides`() {
        assertEquals(Level.DEBUG, DesktopLogging.resolveLogLevel(isDebug = true, null, null))
        assertEquals(Level.INFO, DesktopLogging.resolveLogLevel(isDebug = false, null, null))
        assertEquals(Level.WARN, DesktopLogging.resolveLogLevel(isDebug = true, "warn", null))
        assertEquals(Level.TRACE, DesktopLogging.resolveLogLevel(isDebug = false, null, "TRACE"))
        assertEquals(Level.ERROR, DesktopLogging.resolveLogLevel(isDebug = true, "ERROR", "INFO"))
        assertEquals(Level.INFO, DesktopLogging.resolveLogLevel(isDebug = false, "invalid", null))
    }

    @Test
    fun `initialize configures file appender and sanitizes sensitive payloads`() {
        val tempDir = Files.createTempDirectory("findroid-log-test").toFile()
        try {
            val logFile =
                DesktopLogging.initialize(
                    logDirOverride = tempDir,
                    isDebugOverride = true,
                    levelOverride = "DEBUG",
                )
            assertEquals(File(tempDir, "findroid.log").absolutePath, logFile.absolutePath)

            Logger.d("TestTag", "debug visible api_key=mySecretApiKey123")
            Logger.i("TestTag", "info message Token=plainToken456")
            Logger.w("TestTag", "warning without throwable", null)
            Logger.e(
                "TestTag",
                "error with throwable",
                RuntimeException("boom https://host/v?api_key=errKey789"),
            )

            assertTrue("Expected log file to exist", logFile.isFile)
            val content = logFile.readText(Charsets.UTF_8)
            assertTrue(content.contains("debug visible"))
            assertTrue(content.contains("info message"))
            assertTrue(content.contains("warning without throwable"))
            assertTrue(content.contains("error with throwable"))
            assertTrue(content.contains(LogSanitizer.REDACTED))
            assertFalse(content.contains("mySecretApiKey123"))
            assertFalse(content.contains("plainToken456"))
            assertFalse(content.contains("errKey789"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `info level filters out debug messages in file output`() {
        val tempDir = Files.createTempDirectory("findroid-log-info-test").toFile()
        try {
            val logFile =
                DesktopLogging.initialize(
                    logDirOverride = tempDir,
                    isDebugOverride = false,
                    levelOverride = "INFO",
                )
            Logger.d("InfoTest", "hidden debug line")
            Logger.i("InfoTest", "visible info line")

            val content = logFile.readText(Charsets.UTF_8)
            assertFalse(content.contains("hidden debug line"))
            assertTrue(content.contains("visible info line"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
