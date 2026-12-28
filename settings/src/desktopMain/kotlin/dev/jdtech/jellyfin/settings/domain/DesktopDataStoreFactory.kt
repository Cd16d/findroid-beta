package dev.jdtech.jellyfin.settings.domain

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File
import okio.Path.Companion.toOkioPath

@Volatile private var desktopDataStoreInstance: DataStore<Preferences>? = null

fun defaultDesktopConfigDir(): File {
    val os = System.getProperty("os.name").lowercase()
    return when {
        os.contains("win") -> {
            val appData = System.getenv("APPDATA") ?: System.getProperty("user.home")
            File(appData, "Findroid")
        }
        os.contains("mac") -> {
            File(System.getProperty("user.home"), "Library/Application Support/Findroid")
        }
        else -> {
            val xdg =
                System.getenv("XDG_CONFIG_HOME")
                    ?: File(System.getProperty("user.home"), ".config").absolutePath
            File(xdg, "findroid")
        }
    }
}

/** Creates (or returns the process-wide) DataStore instance for Desktop JVM. */
fun createDesktopDataStore(configDir: File = defaultDesktopConfigDir()): DataStore<Preferences> {
    return desktopDataStoreInstance
        ?: synchronized(AppPreferences::class.java) {
            desktopDataStoreInstance
                ?: PreferenceDataStoreFactory.createWithPath(
                        produceFile = {
                            File(configDir, AppPreferences.DATASTORE_FILE_NAME)
                                .apply { parentFile?.mkdirs() }
                                .toOkioPath()
                        },
                    )
                    .also { desktopDataStoreInstance = it }
        }
}
