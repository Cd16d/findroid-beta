package dev.jdtech.jellyfin.player.core.di

import dev.jdtech.jellyfin.core.presentation.downloader.DownloadQueue
import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.player.core.domain.PlaybackManager
import dev.jdtech.jellyfin.player.core.domain.PlaylistManager
import dev.jdtech.jellyfin.player.core.presentation.remote.RemoteControlViewModel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.SyncPlayViewModel
import dev.jdtech.jellyfin.player.core.remote.AndroidRemoteVolumeController
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.player.core.syncplay.AndroidSyncPlayErrorMessages
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayQueueManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeSync
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val playerCoreModule = module {
    single { PlaylistManager(get()) }
    single { PlaybackManager(repository = get(), downloadQueue = lazy { get<DownloadQueue>() }) }

    single {
        SyncPlayTimeSync(jellyfinApi = get(), appScope = get(ApplicationScopeQualifier))
    }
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
            errorMessages = AndroidSyncPlayErrorMessages(androidContext()),
        )
    }
    single {
        JellyfinRemoteReceiver(
            jellyfinApi = get(),
            repository = get(),
            serverConnectionManager = get(),
            syncPlayManager = lazy { get<SyncPlayManager>() },
            appScope = get(ApplicationScopeQualifier),
            volumeController = AndroidRemoteVolumeController(androidContext()),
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
