package dev.jdtech.jellyfin.platform

import android.content.Context
import android.os.Build
import android.provider.Settings
import java.util.Locale
import okio.Path
import okio.Path.Companion.toOkioPath
import timber.log.Timber

/** [PlatformPaths] backed by standard Android application storage directories. */
class AndroidPlatformPaths(context: Context) : PlatformPaths {
    private val appContext = context.applicationContext

    override val filesDir: Path
        get() = appContext.filesDir.toOkioPath()

    override val noBackupFilesDir: Path
        get() = appContext.noBackupFilesDir.toOkioPath()

    override val cacheDir: Path
        get() = appContext.cacheDir.toOkioPath()

    override val configDir: Path
        get() = appContext.filesDir.toOkioPath()

    override val downloadsDir: Path
        get() = (appContext.getExternalFilesDir(null) ?: appContext.filesDir).toOkioPath()
}

/** [PlatformDeviceInfo] derived from Android device metadata. */
class AndroidPlatformDeviceInfo(context: Context) : PlatformDeviceInfo {
    private val appContext = context.applicationContext

    override val deviceId: String by lazy {
        Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
            ?.takeIf { it.isNotBlank() } ?: "findroid-android"
    }

    override val deviceName: String
        get() = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"

    override val clientName: String by lazy {
        appContext.applicationInfo.loadLabel(appContext.packageManager).toString()
    }

    override val languages: List<String>
        get() = listOfNotNull(Locale.getDefault().toLanguageTag().takeIf { it.isNotBlank() })
}

/** [AppLogger] delegating to [Timber] with mandatory secret/token sanitization. */
object TimberAppLogger : AppLogger {
    override fun d(tag: String, message: String) {
        Timber.tag(tag).d("%s", LogSanitizer.sanitizeMessage(message))
    }

    override fun i(tag: String, message: String) {
        Timber.tag(tag).i("%s", LogSanitizer.sanitizeMessage(message))
    }

    override fun w(tag: String, message: String, throwable: Throwable?) {
        val safeMessage = LogSanitizer.sanitizeMessage(message)
        val safeThrowable = LogSanitizer.sanitizeThrowable(throwable)
        if (safeThrowable != null) {
            Timber.tag(tag).w(safeThrowable, "%s", safeMessage)
        } else {
            Timber.tag(tag).w("%s", safeMessage)
        }
    }

    override fun e(tag: String, message: String, throwable: Throwable?) {
        val safeMessage = LogSanitizer.sanitizeMessage(message)
        val safeThrowable = LogSanitizer.sanitizeThrowable(throwable)
        if (safeThrowable != null) {
            Timber.tag(tag).e(safeThrowable, "%s", safeMessage)
        } else {
            Timber.tag(tag).e("%s", safeMessage)
        }
    }
}
