package dev.jdtech.jellyfin.film.presentation.episode

import kotlin.uuid.Uuid

sealed interface EpisodeAction {
    data class Play(val startFromBeginning: Boolean = false) : EpisodeAction

    data object MarkAsPlayed : EpisodeAction

    data object UnmarkAsPlayed : EpisodeAction

    data object MarkAsFavorite : EpisodeAction

    data object UnmarkAsFavorite : EpisodeAction

    data object OnBackClick : EpisodeAction

    data object OnHomeClick : EpisodeAction

    data class NavigateToPerson(val personId: Uuid) : EpisodeAction

    data class NavigateToSeason(val seasonId: Uuid) : EpisodeAction
}
