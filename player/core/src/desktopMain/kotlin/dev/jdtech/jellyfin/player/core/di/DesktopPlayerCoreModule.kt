package dev.jdtech.jellyfin.player.core.di

import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.player.core.controller.RemoteSessionController
import dev.jdtech.jellyfin.player.core.remote.SharedJellyfinSessionController
import org.koin.dsl.module

/** Desktop JVM Koin module exposing shared Jellyfin remote session control. */
val desktopPlayerCoreModule = module {
    single<RemoteSessionController> {
        SharedJellyfinSessionController(
            jellyfinApi = get(),
            serverConnectionManager = get(),
            deviceInfo = get(),
            appScope = get(ApplicationScopeQualifier),
        )
    }
}
