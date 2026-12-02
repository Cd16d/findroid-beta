package dev.jdtech.jellyfin.di

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppPreferencesModule {
    @Singleton
    @Provides
    fun provideAppPreferences(
        @ApplicationContext context: Context,
        sp: SharedPreferences,
    ): AppPreferences {
        val isTv = runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        }
            .getOrDefault(false)
        return AppPreferences(sp, isTv = isTv)
    }
}
