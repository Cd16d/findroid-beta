package dev.jdtech.jellyfin.player.desktop.di

import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.player.core.controller.PlayerController
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import java.io.File
import org.koin.dsl.module

/** Koin module binding [DesktopMpvPlayerController] for Desktop Windows & Linux. */
val desktopPlayerModule = module {
    single {
        val paths: PlatformPaths = get()
        DesktopMpvPlayerController(
            repository = get(),
            scope = get(ApplicationScopeQualifier),
            mpvConfigDir = File(paths.configDir.toString(), "mpv"),
        )
    }
    single<PlayerController> { get<DesktopMpvPlayerController>() }
}
