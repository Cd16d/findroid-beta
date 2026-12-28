package dev.jdtech.jellyfin.player.cast.di

import dev.jdtech.jellyfin.player.cast.CastPlayerControllerImpl
import dev.jdtech.jellyfin.player.cast.CastSessionManagerImpl
import dev.jdtech.jellyfin.player.cast.GoogleCastPlayerDelegate
import dev.jdtech.jellyfin.player.cast.GoogleCastSessionDelegate
import org.koin.core.module.Module
import org.koin.dsl.module

fun googleCastPlatformModule(): Module = module {
    single<GoogleCastSessionDelegate> { CastSessionManagerImpl() }
    single<GoogleCastPlayerDelegate> { CastPlayerControllerImpl() }
}
