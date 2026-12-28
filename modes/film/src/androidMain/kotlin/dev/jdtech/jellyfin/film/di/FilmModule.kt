package dev.jdtech.jellyfin.film.di

import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.film.R as FilmR
import dev.jdtech.jellyfin.film.presentation.downloads.DownloadsViewModel
import dev.jdtech.jellyfin.film.presentation.downloads.ShowDownloadsViewModel
import dev.jdtech.jellyfin.models.UiTextKey
import dev.jdtech.jellyfin.models.UiTextKeyAndroidRegistry
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val filmModule = module {
    UiTextKeyAndroidRegistry.register { resources, key, args ->
        val resId =
            when (key) {
                UiTextKey.CONTINUE_WATCHING -> FilmR.string.continue_watching
                UiTextKey.NEXT_UP -> FilmR.string.next_up
                else -> null
            }
        resId?.let { resources.getString(it, *args) }
    }

    includes(commonFilmModule)

    viewModel {
        DownloadsViewModel(
            repository = get(),
            database = get(),
            downloader = get(),
            downloadQueue = get(),
            appPreferences = get(),
            context = androidContext(),
            appScope = get(ApplicationScopeQualifier),
            serverConnectionManager = get(),
        )
    }
    viewModel {
        ShowDownloadsViewModel(
            repository = get(),
            database = get(),
            downloader = get(),
            downloadQueue = get(),
            appPreferences = get(),
            context = androidContext(),
            savedStateHandle = get(),
            appScope = get(ApplicationScopeQualifier),
        )
    }
}
