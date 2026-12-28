package dev.jdtech.jellyfin.desktop.di

import dev.jdtech.jellyfin.desktop.account.DesktopAccountManagementViewModel
import dev.jdtech.jellyfin.desktop.account.DesktopAccountUnlockViewModel
import dev.jdtech.jellyfin.desktop.logging.DesktopLogging
import dev.jdtech.jellyfin.desktop.remote.DesktopMpvRemoteVolumeController
import dev.jdtech.jellyfin.player.core.remote.RemoteVolumeController
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import dev.jdtech.jellyfin.settings.domain.AppBuildInfo
import org.koin.core.module.dsl.viewModel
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

    single<RemoteVolumeController> {
        DesktopMpvRemoteVolumeController(get<DesktopMpvPlayerController>())
    }

    viewModel {
        DesktopAccountUnlockViewModel(
            database = get(),
            accountSecurityManager = get(),
            userAccountRepository = get(),
            setupRepository = get(),
            userAvatarStore = get(),
            serverConnectionManager = get(),
        )
    }
    viewModel {
        DesktopAccountManagementViewModel(
            database = get(),
            userAccountRepository = get(),
            accountSecurityManager = get(),
            setupRepository = get(),
            userAvatarStore = get(),
            appPreferences = get(),
            serverConnectionManager = get(),
        )
    }
}
