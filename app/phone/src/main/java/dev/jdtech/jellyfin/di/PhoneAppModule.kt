package dev.jdtech.jellyfin.di

import dev.jdtech.jellyfin.BaseApplication
import dev.jdtech.jellyfin.BuildConfig
import dev.jdtech.jellyfin.presentation.account.AccountManagementViewModel
import dev.jdtech.jellyfin.presentation.account.security.AccountUnlockViewModel
import dev.jdtech.jellyfin.presentation.settings.DeviceViewModel
import dev.jdtech.jellyfin.presentation.settings.DownloadPresetsViewModel
import dev.jdtech.jellyfin.presentation.settings.SmartDownloadsViewModel
import dev.jdtech.jellyfin.settings.domain.AppBuildInfo
import dev.jdtech.jellyfin.utils.AndroidCarouselImagePrefetcher
import dev.jdtech.jellyfin.utils.CarouselImagePrefetcher
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val phoneAppModule = module {
    single {
        AppBuildInfo(
            versionCode = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME,
            isProprietary = BuildConfig.FLAVOR == "proprietary",
            isDebug = BuildConfig.DEBUG,
        )
    }

    single { androidContext() as BaseApplication }
    single<CarouselImagePrefetcher> { AndroidCarouselImagePrefetcher(androidContext()) }

    viewModelOf(::AccountManagementViewModel)
    viewModelOf(::AccountUnlockViewModel)
    viewModelOf(::DeviceViewModel)
    viewModelOf(::DownloadPresetsViewModel)
    viewModelOf(::SmartDownloadsViewModel)
}
