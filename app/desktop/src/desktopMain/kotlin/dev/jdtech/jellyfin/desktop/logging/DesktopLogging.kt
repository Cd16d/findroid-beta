package dev.jdtech.jellyfin.desktop.logging

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger as LogbackLogger
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.encoder.PatternLayoutEncoder
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.ConsoleAppender
import ch.qos.logback.core.rolling.RollingFileAppender
import ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy
import ch.qos.logback.core.util.FileSize
import dev.jdtech.jellyfin.platform.DesktopPlatformPaths
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.platform.Slf4jAppLogger
import java.io.File
import java.util.Locale
import org.slf4j.LoggerFactory

/**
 * Programmatic Logback configuration for `:app:desktop`. Works identically in `:app:desktop:run`,
 * unit tests, and packaged `jpackage` distributions (MSI/EXE/Deb/AppImage).
 */
object DesktopLogging {
    private const val TAG = "DesktopLogging"
    private const val LOG_FILE_NAME = "findroid.log"
    private const val LOG_PATTERN =
        "%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n%ex"

    @Volatile private var activeLogFile: File? = null
    @Volatile private var uncaughtHandlerInstalled: Boolean = false

    fun isDebugMode(
        sysProp: String? = System.getProperty("findroid.debug"),
        envVar: String? = System.getenv("FINDROID_DEBUG"),
    ): Boolean {
        val raw = sysProp?.takeIf { it.isNotBlank() } ?: envVar?.takeIf { it.isNotBlank() }
        return raw.equals("true", ignoreCase = true) || raw == "1"
    }

    fun resolveLogLevel(
        isDebug: Boolean,
        sysProp: String? = System.getProperty("findroid.log.level"),
        envVar: String? = System.getenv("FINDROID_LOG_LEVEL"),
    ): Level {
        val override =
            (sysProp?.takeIf { it.isNotBlank() } ?: envVar?.takeIf { it.isNotBlank() })
                ?.trim()
                ?.uppercase(Locale.ROOT)
        return when (override) {
            "TRACE" -> Level.TRACE
            "DEBUG" -> Level.DEBUG
            "INFO" -> Level.INFO
            "WARN",
            "WARNING" -> Level.WARN
            "ERROR" -> Level.ERROR
            "OFF" -> Level.OFF
            else -> if (isDebug) Level.DEBUG else Level.INFO
        }
    }

    fun logsDirectory(paths: PlatformPaths = DesktopPlatformPaths()): File =
        File(paths.cacheDir.toString(), "logs").apply { mkdirs() }

    /**
     * Initializes [Logger.delegate] and configures Logback console + rotating file appenders.
     *
     * @return The active log file path (`<logsDir>/findroid.log`).
     */
    @Synchronized
    fun initialize(
        paths: PlatformPaths = DesktopPlatformPaths(),
        logDirOverride: File? = null,
        isDebugOverride: Boolean? = null,
        levelOverride: String? = null,
    ): File {
        Logger.delegate = Slf4jAppLogger

        val isDebug = isDebugOverride ?: isDebugMode()
        val level =
            resolveLogLevel(
                isDebug = isDebug,
                sysProp = levelOverride ?: System.getProperty("findroid.log.level"),
            )
        val logsDir = (logDirOverride ?: logsDirectory(paths)).apply { mkdirs() }
        val logFile = File(logsDir, LOG_FILE_NAME)

        val factory = LoggerFactory.getILoggerFactory()
        if (factory is LoggerContext) {
            factory.reset()

            val consoleEncoder =
                PatternLayoutEncoder().apply {
                    context = factory
                    pattern = LOG_PATTERN
                    start()
                }
            val consoleAppender =
                ConsoleAppender<ILoggingEvent>().apply {
                    context = factory
                    name = "CONSOLE"
                    encoder = consoleEncoder
                    start()
                }

            val fileEncoder =
                PatternLayoutEncoder().apply {
                    context = factory
                    pattern = LOG_PATTERN
                    start()
                }
            val fileAppender =
                RollingFileAppender<ILoggingEvent>().apply {
                    context = factory
                    name = "FILE"
                    file = logFile.absolutePath
                    isAppend = true
                    encoder = fileEncoder
                }
            val rollingPolicy =
                SizeAndTimeBasedRollingPolicy<ILoggingEvent>().apply {
                    context = factory
                    setParent(fileAppender)
                    fileNamePattern = File(logsDir, "findroid.%d{yyyy-MM-dd}.%i.log").absolutePath
                    setMaxFileSize(FileSize.valueOf("2MB"))
                    maxHistory = 5
                    setTotalSizeCap(FileSize.valueOf("10MB"))
                    start()
                }
            fileAppender.rollingPolicy = rollingPolicy
            fileAppender.start()

            val rootLogger = factory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as LogbackLogger
            rootLogger.level = level
            rootLogger.addAppender(consoleAppender)
            rootLogger.addAppender(fileAppender)

            // Keep ultra-verbose third-party internals at INFO unless TRACE is explicitly
            // requested.
            if (level != Level.TRACE) {
                listOf("io.netty", "okhttp3", "org.koin").forEach { name ->
                    factory.getLogger(name).level = Level.INFO
                }
            }
        }

        activeLogFile = logFile
        Logger.i(
            TAG,
            "Logging initialized (debug=$isDebug, level=${level.levelStr}, file=${logFile.absolutePath})",
        )
        return logFile
    }

    /** Installs a global uncaught exception handler that logs crashes before delegating. */
    @Synchronized
    fun installUncaughtExceptionHandler() {
        if (uncaughtHandlerInstalled) return
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                Logger.e(
                    "UncaughtException",
                    "Uncaught exception on thread '${thread.name}'",
                    throwable,
                )
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
        uncaughtHandlerInstalled = true
    }

    fun getActiveLogFile(): File? = activeLogFile

    fun getActiveLogsDirectory(): File = activeLogFile?.parentFile ?: logsDirectory()
}
