package dev.jdtech.jellyfin.setup.di

import dev.jdtech.jellyfin.setup.data.SetupRepositoryImpl
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import org.koin.dsl.module

/** Shared JVM/Android Koin binding for [SetupRepositoryImpl]. */
val jvmSetupModule = module {
    includes(commonSetupModule)

    single<SetupRepository> {
        SetupRepositoryImpl(
            jellyfinApi = get(),
            database = get(),
            appPreferences = get(),
            userAvatarStore = get(),
            homeCacheStore = get(),
            serverConnectionManager = get(),
            accountSecurityManager = get(),
        )
    }
}
