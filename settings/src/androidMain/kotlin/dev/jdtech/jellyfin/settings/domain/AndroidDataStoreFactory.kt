package dev.jdtech.jellyfin.settings.domain

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File
import okio.Path.Companion.toOkioPath

@Volatile private var androidDataStoreInstance: DataStore<Preferences>? = null

/**
 * Creates (or returns the process-wide) DataStore instance for Android, migrating any existing
 * SharedPreferences file (`<package>_preferences`) automatically on first read.
 */
fun createAndroidDataStore(context: Context): DataStore<Preferences> {
    val appContext = context.applicationContext
    return androidDataStoreInstance
        ?: synchronized(AppPreferences::class.java) {
            androidDataStoreInstance
                ?: PreferenceDataStoreFactory.createWithPath(
                        migrations =
                            listOf(
                                SharedPreferencesMigration(
                                    appContext,
                                    appContext.packageName + "_preferences",
                                ),
                            ),
                        produceFile = {
                            File(
                                    appContext.filesDir,
                                    "datastore/${AppPreferences.DATASTORE_FILE_NAME}",
                                )
                                .apply { parentFile?.mkdirs() }
                                .toOkioPath()
                        },
                    )
                    .also { androidDataStoreInstance = it }
        }
}
