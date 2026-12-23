package dev.jdtech.jellyfin.player.cast.di

import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.player.cast.CastPlayerController
import dev.jdtech.jellyfin.player.cast.CastSessionManager
import dev.jdtech.jellyfin.player.cast.GoogleCastPlayerDelegate
import dev.jdtech.jellyfin.player.cast.GoogleCastSessionDelegate
import dev.jdtech.jellyfin.player.cast.JellyfinSessionController
import dev.jdtech.jellyfin.player.cast.UnifiedCastPlayerController
import dev.jdtech.jellyfin.player.cast.UnifiedCastSessionManager
import dev.jdtech.jellyfin.player.cast.presentation.CastPlayerViewModel
import dev.jdtech.jellyfin.player.cast.presentation.CastSessionViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val castModule = module {
    includes(googleCastPlatformModule())

    single {
        JellyfinSessionController(
            context = androidContext(),
            jellyfinApi = get(),
            playlistManager = get(),
            serverConnectionManager = get(),
            remoteReceiver = get(),
            appPreferences = get(),
        )
    }

    single<CastSessionManager> {
        UnifiedCastSessionManager(
            googleCastDelegate = get<GoogleCastSessionDelegate>(),
            jellyfinSessionController = get(),
            jellyfinApi = get(),
            serverConnectionManager = get(),
            appScope = get(ApplicationScopeQualifier),
        )
    }

    single<CastPlayerController> {
        UnifiedCastPlayerController(
            sessionManager = get(),
            jellyfinSessionController = get(),
            googleCastDelegate = get<GoogleCastPlayerDelegate>(),
            appScope = get(ApplicationScopeQualifier),
        )
    }

    viewModelOf(::CastSessionViewModel)
    viewModel {
        CastPlayerViewModel(
            context = androidContext(),
            sessionManager = get(),
            playerController = get(),
            repository = get(),
            appPreferences = get(),
            savedStateHandle = get(),
        )
    }
}
