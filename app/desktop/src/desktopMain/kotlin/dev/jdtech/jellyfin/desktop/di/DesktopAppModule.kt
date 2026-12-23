package dev.jdtech.jellyfin.desktop.di

import dev.jdtech.jellyfin.settings.domain.AppBuildInfo
import org.koin.dsl.module

/** Desktop-specific Koin bindings for `:app:desktop`. */
val desktopAppModule = module {
    single<AppBuildInfo> {
        AppBuildInfo(
            versionCode = 35,
            versionName = System.getProperty("findroid.version", "1.2.1"),
            isProprietary = false,
            isDebug = false,
        )
    }
}
