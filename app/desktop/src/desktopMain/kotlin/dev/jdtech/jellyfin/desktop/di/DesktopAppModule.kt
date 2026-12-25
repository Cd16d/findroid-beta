package dev.jdtech.jellyfin.desktop.di

import dev.jdtech.jellyfin.desktop.account.DesktopAccountManagementViewModel
import dev.jdtech.jellyfin.desktop.account.DesktopAccountUnlockViewModel
import dev.jdtech.jellyfin.desktop.logging.DesktopLogging
import dev.jdtech.jellyfin.desktop.syncplay.DesktopSyncPlayController
import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.settings.domain.AppBuildInfo
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Desktop-specific Koin bindings for `:app:desktop`. */
val desktopAppModule = module {
    single<AppBuildInfo> {
        AppBuildInfo(
            versionCode = 35,
            versionName = System.getProperty("findroid.version", "1.2.1"),
            isProprietary = false,
            isDebug = DesktopLogging.isDebugMode(),
        )
    }

    single {
        DesktopSyncPlayController(
            jellyfinApi = get(),
            connectionMonitor = get(),
            scope = get(ApplicationScopeQualifier),
        )
    }

    viewModelOf(::DesktopAccountUnlockViewModel)
    viewModelOf(::DesktopAccountManagementViewModel)
}
