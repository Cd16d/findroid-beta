package dev.jdtech.jellyfin.di

import dev.jdtech.jellyfin.BuildConfig
import dev.jdtech.jellyfin.presentation.account.TvAccountUnlockViewModel
import dev.jdtech.jellyfin.presentation.settings.TvAccountSecurityViewModel
import dev.jdtech.jellyfin.settings.domain.AppBuildInfo
import dev.jdtech.jellyfin.utils.AndroidCarouselImagePrefetcher
import dev.jdtech.jellyfin.utils.CarouselImagePrefetcher
import dev.jdtech.jellyfin.viewmodels.ScreensaverViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val tvAppModule = module {
    single {
        AppBuildInfo(
            versionCode = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME,
            isProprietary = false,
            isDebug = BuildConfig.DEBUG,
        )
    }

    single<CarouselImagePrefetcher> { AndroidCarouselImagePrefetcher(androidContext()) }

    viewModelOf(::TvAccountUnlockViewModel)
    viewModelOf(::TvAccountSecurityViewModel)
    viewModelOf(::ScreensaverViewModel)
}
