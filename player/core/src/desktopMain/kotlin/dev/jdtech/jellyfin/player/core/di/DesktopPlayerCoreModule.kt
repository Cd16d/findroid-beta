package dev.jdtech.jellyfin.player.core.di

import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.player.core.controller.RemoteSessionController
import dev.jdtech.jellyfin.player.core.presentation.remote.RemoteControlViewModel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.SyncPlayViewModel
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.player.core.remote.NoOpRemoteVolumeController
import dev.jdtech.jellyfin.player.core.remote.SharedJellyfinSessionController
import dev.jdtech.jellyfin.player.core.syncplay.DefaultSyncPlayErrorMessages
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayQueueManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeSync
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Desktop JVM Koin module exposing shared SyncPlay and Jellyfin remote control/session logic. */
val desktopPlayerCoreModule = module {
    single<RemoteSessionController> {
        SharedJellyfinSessionController(
            jellyfinApi = get(),
            serverConnectionManager = get(),
            deviceInfo = get(),
            appScope = get(ApplicationScopeQualifier),
        )
    }

    single { SyncPlayTimeSync(jellyfinApi = get(), appScope = get(ApplicationScopeQualifier)) }
    single {
        SyncPlayQueueManager(
            jellyfinApi = get(),
            repository = get(),
            appScope = get(ApplicationScopeQualifier),
        )
    }
    single {
        SyncPlayManager(
            jellyfinApi = get(),
            repository = get(),
            serverConnectionManager = get(),
            networkConnectivity = get(),
            timeSync = get(),
            queueManager = get(),
            appPreferences = get(),
            appScope = get(ApplicationScopeQualifier),
            errorMessages = getOrNull() ?: DefaultSyncPlayErrorMessages,
        )
    }
    single {
        JellyfinRemoteReceiver(
            jellyfinApi = get(),
            repository = get(),
            serverConnectionManager = get(),
            syncPlayManager = lazy { get<SyncPlayManager>() },
            appScope = get(ApplicationScopeQualifier),
            volumeController = getOrNull() ?: NoOpRemoteVolumeController,
        )
    }

    viewModelOf(::RemoteControlViewModel)
    viewModel {
        SyncPlayViewModel(
            syncPlayManager = get(),
            appScope = get(ApplicationScopeQualifier),
        )
    }
}
