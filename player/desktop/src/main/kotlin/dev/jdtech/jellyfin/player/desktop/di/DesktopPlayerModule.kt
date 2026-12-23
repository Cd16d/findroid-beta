package dev.jdtech.jellyfin.player.desktop.di

import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.player.core.controller.PlayerController
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import org.koin.dsl.module

/** Koin module binding [DesktopMpvPlayerController] for Desktop Windows & Linux. */
val desktopPlayerModule = module {
    single {
        DesktopMpvPlayerController(
            repository = get(),
            scope = get(ApplicationScopeQualifier),
        )
    }
    single<PlayerController> { get<DesktopMpvPlayerController>() }
}
