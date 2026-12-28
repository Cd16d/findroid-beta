package dev.jdtech.jellyfin.film.di

import dev.jdtech.jellyfin.film.domain.VideoMetadataParser
import dev.jdtech.jellyfin.film.presentation.account.AccountViewModel
import dev.jdtech.jellyfin.film.presentation.collection.CollectionViewModel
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
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Shared KMP Koin definitions for film/media ViewModels used across Android and Desktop. */
val commonFilmModule = module {
    single { VideoMetadataParser }

    viewModelOf(::AccountViewModel)
    viewModelOf(::CollectionViewModel)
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
