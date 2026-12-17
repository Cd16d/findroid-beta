package dev.jdtech.jellyfin.player.cast.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.jdtech.jellyfin.player.cast.CastPlayerController
import dev.jdtech.jellyfin.player.cast.CastPlayerControllerImpl
import dev.jdtech.jellyfin.player.cast.CastSessionManager
import dev.jdtech.jellyfin.player.cast.CastSessionManagerImpl
import dev.jdtech.jellyfin.player.cast.GoogleCastPlayerDelegate
import dev.jdtech.jellyfin.player.cast.GoogleCastSessionDelegate
import dev.jdtech.jellyfin.player.cast.UnifiedCastPlayerController
import dev.jdtech.jellyfin.player.cast.UnifiedCastSessionManager
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CastModule {
    @Binds
    @Singleton
    abstract fun bindGoogleCastSessionDelegate(
        impl: CastSessionManagerImpl,
    ): GoogleCastSessionDelegate

    @Binds
    @Singleton
    abstract fun bindGoogleCastPlayerDelegate(
        impl: CastPlayerControllerImpl,
    ): GoogleCastPlayerDelegate

    @Binds
    @Singleton
    abstract fun bindCastSessionManager(impl: UnifiedCastSessionManager): CastSessionManager

    @Binds
    @Singleton
    abstract fun bindCastPlayerController(impl: UnifiedCastPlayerController): CastPlayerController
}
