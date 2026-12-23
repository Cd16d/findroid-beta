package dev.jdtech.jellyfin.core.presentation.dummy

import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.HomeItem
import dev.jdtech.jellyfin.models.HomeSection
import dev.jdtech.jellyfin.models.UiText
import dev.jdtech.jellyfin.models.View
import kotlin.uuid.Uuid

val dummyHomeSuggestions = HomeItem.Suggestions(id = Uuid.random(), items = dummyMovies)

val dummyHomeSection =
    HomeItem.Section(
        HomeSection(
            id = Uuid.random(),
            name = UiText.DynamicString("Continue watching"),
            items = dummyMovies + dummyEpisodes,
        ),
    )

val dummyHomeView =
    HomeItem.ViewItem(
        View(
            id = Uuid.random(),
            name = "Movies",
            items = dummyMovies,
            type = CollectionType.Movies,
        ),
    )
