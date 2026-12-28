package dev.jdtech.jellyfin.utils

import dev.jdtech.jellyfin.models.FindroidItem

/** Optional platform hook for warming image caches for buffered Home carousel suggestions. */
interface CarouselImagePrefetcher {
    suspend fun prefetch(items: List<FindroidItem>, includeLogos: Boolean = false)
}

object NoOpCarouselImagePrefetcher : CarouselImagePrefetcher {
    override suspend fun prefetch(items: List<FindroidItem>, includeLogos: Boolean) = Unit
}
