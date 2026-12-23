package dev.jdtech.jellyfin.film.di

import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.film.domain.VideoMetadataParser
import dev.jdtech.jellyfin.film.presentation.account.AccountViewModel
import dev.jdtech.jellyfin.film.presentation.collection.CollectionViewModel
import dev.jdtech.jellyfin.film.presentation.downloads.DownloadsViewModel
import dev.jdtech.jellyfin.film.presentation.downloads.ShowDownloadsViewModel
import dev.jdtech.jellyfin.film.presentation.episode.EpisodeViewModel
import dev.jdtech.jellyfin.film.presentation.favorites.FavoritesViewModel
import dev.jdtech.jellyfin.film.presentation.home.HomeViewModel
import dev.jdtech.jellyfin.film.presentation.library.LibraryViewModel
import dev.jdtech.jellyfin.film.presentation.media.MediaViewModel
import dev.jdtech.jellyfin.film.presentation.movie.MovieViewModel
import dev.jdtech.jellyfin.film.presentation.person.PersonViewModel
import dev.jdtech.jellyfin.film.presentation.search.SearchViewModel
import dev.jdtech.jellyfin.film.presentation.season.SeasonViewModel
import dev.jdtech.jellyfin.film.presentation.show.ShowViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val filmModule = module {
    single { VideoMetadataParser }

    viewModelOf(::AccountViewModel)
    viewModelOf(::CollectionViewModel)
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
    viewModel { parameters ->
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
    viewModelOf(::EpisodeViewModel)
    viewModelOf(::FavoritesViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::LibraryViewModel)
    viewModelOf(::MediaViewModel)
    viewModelOf(::MovieViewModel)
    viewModelOf(::PersonViewModel)
    viewModelOf(::SearchViewModel)
    viewModelOf(::SeasonViewModel)
    viewModelOf(::ShowViewModel)
}
