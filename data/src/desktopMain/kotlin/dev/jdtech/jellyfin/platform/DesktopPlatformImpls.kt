package dev.jdtech.jellyfin.platform

import java.io.File
import java.net.InetAddress
import java.util.Locale
import java.util.UUID
import okio.Path
import okio.Path.Companion.toOkioPath
import org.slf4j.LoggerFactory

/**
 * [PlatformPaths] for Windows and Linux desktop builds using OS-standard configuration, cache, and
 * data directories.
 */
class DesktopPlatformPaths(appName: String = "Findroid") : PlatformPaths {
    private val isWindows =
        System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)

    private val baseDataDir: File by lazy {
        val dir =
            if (isWindows) {
                val appData =
                    System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                        ?: System.getProperty("user.home")
                File(appData, appName)
            } else {
                val xdgData =
                    System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(System.getProperty("user.home"), ".local/share").absolutePath
                File(xdgData, appName.lowercase(Locale.ROOT))
            }
        dir.apply { mkdirs() }
    }

    private val baseConfigDir: File by lazy {
        val dir =
            if (isWindows) {
                baseDataDir
            } else {
                val xdgConfig =
                    System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(System.getProperty("user.home"), ".config").absolutePath
                File(xdgConfig, appName.lowercase(Locale.ROOT))
            }
        dir.apply { mkdirs() }
    }

    private val baseCacheDir: File by lazy {
        val dir =
            if (isWindows) {
                val localAppData =
                    System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                        ?: baseDataDir.absolutePath
                File(localAppData, "$appName/cache")
            } else {
                val xdgCache =
                    System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(System.getProperty("user.home"), ".cache").absolutePath
                File(xdgCache, appName.lowercase(Locale.ROOT))
            }
        dir.apply { mkdirs() }
    }

    override val filesDir: Path
        get() = baseDataDir.toOkioPath()

    override val noBackupFilesDir: Path
        get() = File(baseDataDir, "nobackup").apply { mkdirs() }.toOkioPath()

    override val cacheDir: Path
        get() = baseCacheDir.toOkioPath()

    override val configDir: Path
        get() = baseConfigDir.toOkioPath()

    override val downloadsDir: Path
        get() = File(baseDataDir, "downloads").apply { mkdirs() }.toOkioPath()
}

/** [PlatformDeviceInfo] for desktop with a persisted device ID inside [paths]. */
class DesktopPlatformDeviceInfo(
    private val paths: PlatformPaths,
    override val clientName: String = "Findroid Desktop",
) : PlatformDeviceInfo {
    override val deviceId: String by lazy {
        val idFile = File(paths.configDir.toString(), "device_id")
        val existing = runCatching {
            idFile.takeIf { it.exists() }?.readText()?.trim()
        }
            .onFailure { Logger.w("DesktopDeviceInfo", "Failed to read device_id file", it) }
            .getOrNull()
        if (!existing.isNullOrBlank()) {
            existing
        } else {
            val generated = UUID.randomUUID().toString()
            runCatching {
                idFile.parentFile?.mkdirs()
                idFile.writeText(generated)
            }
                .onFailure { Logger.w("DesktopDeviceInfo", "Failed to persist device_id file", it) }
            generated
        }
    }

    override val deviceName: String by lazy {
        runCatching { InetAddress.getLocalHost().hostName }
            .onFailure {
                Logger.d("DesktopDeviceInfo", "Unable to resolve local host name: ${it.message}")
            }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: System.getProperty("os.name").orEmpty().ifBlank { "Desktop" }
    }

    override val languages: List<String>
        get() = listOfNotNull(Locale.getDefault().toLanguageTag().takeIf { it.isNotBlank() })
}

/** [AppLogger] delegating to SLF4J with mandatory secret/token sanitization. */
object Slf4jAppLogger : AppLogger {
    override fun d(tag: String, message: String) {
        val logger = LoggerFactory.getLogger(tag)
        if (logger.isDebugEnabled) {
            logger.debug(LogSanitizer.sanitizeMessage(message))
        }
    }

    override fun i(tag: String, message: String) {
        val logger = LoggerFactory.getLogger(tag)
        if (logger.isInfoEnabled) {
            logger.info(LogSanitizer.sanitizeMessage(message))
        }
    }

    override fun w(tag: String, message: String, throwable: Throwable?) {
        val logger = LoggerFactory.getLogger(tag)
        if (!logger.isWarnEnabled) return
        val safeMessage = LogSanitizer.sanitizeMessage(message)
        val safeThrowable = LogSanitizer.sanitizeThrowable(throwable)
        if (safeThrowable != null) {
            logger.warn(safeMessage, safeThrowable)
        } else {
            logger.warn(safeMessage)
        }
    }

    override fun e(tag: String, message: String, throwable: Throwable?) {
        val logger = LoggerFactory.getLogger(tag)
        if (!logger.isErrorEnabled) return
        val safeMessage = LogSanitizer.sanitizeMessage(message)
        val safeThrowable = LogSanitizer.sanitizeThrowable(throwable)
        if (safeThrowable != null) {
            logger.error(safeMessage, safeThrowable)
        } else {
            logger.error(safeMessage)
        }
    }
}
