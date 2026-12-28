package dev.jdtech.jellyfin.player.local.di

import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.player.local.presentation.PlayerViewModel
import org.koin.android.ext.koin.androidApplication
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val playerLocalModule = module {
    viewModel {
        PlayerViewModel(
            application = androidApplication(),
            playlistManager = get(),
            playbackManager = get(),
            repository = get(),
            jellyfinApi = get(),
            appPreferences = get(),
            savedStateHandle = get(),
            syncPlayManager = get(),
            syncPlayTimeSync = get(),
            networkConnectivity = get(),
            jellyfinRemoteReceiver = get(),
            appScope = get(ApplicationScopeQualifier),
        )
    }
}
