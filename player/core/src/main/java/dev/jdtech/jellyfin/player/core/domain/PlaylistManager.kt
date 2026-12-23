package dev.jdtech.jellyfin.player.core.domain

import androidx.core.net.toUri
import androidx.media3.common.MimeTypes
import dev.jdtech.jellyfin.models.FindroidChapter
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImage
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidMediaStreamType
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidPart
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.models.FindroidSources
import dev.jdtech.jellyfin.models.JvmDeviceProfile
import dev.jdtech.jellyfin.player.core.domain.models.ExternalSubtitle
import dev.jdtech.jellyfin.player.core.domain.models.PlayerChapter
import dev.jdtech.jellyfin.player.core.domain.models.PlayerImage
import dev.jdtech.jellyfin.player.core.domain.models.PlayerImages
import dev.jdtech.jellyfin.player.core.domain.models.PlayerItem
import dev.jdtech.jellyfin.player.core.domain.models.PlayerMediaType
import dev.jdtech.jellyfin.player.core.domain.models.PlaylistWindow
import dev.jdtech.jellyfin.player.core.domain.models.TrickplayInfo
import dev.jdtech.jellyfin.player.core.domain.utils.StreamUtils
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.utils.isPartName
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.jellyfin.sdk.model.api.DeviceProfile
import timber.log.Timber

/**
 * Manages playback playlists and queue navigation. Converts Jellyfin domain models into
 * player-ready [PlayerItem] instances and handles sequence navigation.
 */
class PlaylistManager internal constructor(private val repository: JellyfinRepository) {
    private var items: MutableList<FindroidItem> = mutableListOf()
    private val playerItems: MutableList<PlayerItem> = mutableListOf()
    private var seriesId: Uuid? = null
    private var currentSeasonIndex: Int? = null
    private var cachedSeasons: List<FindroidSeason>? = null
    private val loadedSeasonIds: MutableSet<Uuid> = ConcurrentHashMap.newKeySet()
    private val exhaustedSeasonIds: MutableSet<Uuid> = ConcurrentHashMap.newKeySet()
    private val hydratedEpisodeIds: MutableSet<Uuid> = ConcurrentHashMap.newKeySet()

    /** The index of the currently active media item in the playlist. */
    var currentItemIndex: Int = 0

    /**
     * Builds and returns the initial 3-item playback window around the active media item. Pre-seeds
     * adjacent items concurrently to guarantee immediate Next/Previous availability.
     */
    suspend fun getInitialWindow(
        itemId: Uuid,
        itemKind: FindroidItemKind,
        mediaSourceIndex: Int? = null,
        startFromBeginning: Boolean = false,
        maxStreamingBitrate: Int? = null,
        deviceProfile: DeviceProfile? = null,
        enableDirectPlay: Boolean = true,
    ): PlaylistWindow? {
        val initialItem =
            getInitialItem(
                itemId = itemId,
                itemKind = itemKind,
                mediaSourceIndex = mediaSourceIndex,
                startFromBeginning = startFromBeginning,
                maxStreamingBitrate = maxStreamingBitrate,
                deviceProfile = deviceProfile,
                enableDirectPlay = enableDirectPlay,
            ) ?: return null

        if (itemKind != FindroidItemKind.EPISODE) {
            return PlaylistWindow(
                previousItem = null,
                currentItem = initialItem,
                nextItem = null,
            )
        }

        val (prev, next) =
            coroutineScope {
                val prevDeferred = async {
                    getPreviousPlayerItem(
                        maxStreamingBitrate = maxStreamingBitrate,
                        deviceProfile = deviceProfile,
                        enableDirectPlay = enableDirectPlay,
                    )
                }
                val nextDeferred = async {
                    getNextPlayerItem(
                        maxStreamingBitrate = maxStreamingBitrate,
                        deviceProfile = deviceProfile,
                        enableDirectPlay = enableDirectPlay,
                    )
                }
                prevDeferred.await() to nextDeferred.await()
            }

        return PlaylistWindow(
            previousItem = prev,
            currentItem = initialItem,
            nextItem = next,
        )
    }

    /**
     * Builds and returns the initial [PlayerItem] for playback given an item ID and kind.
     *
     * @param itemId Unique identifier of the requested item.
     * @param itemKind The [BaseItemKind] of the requested item (e.g. MOVIE, SERIES, EPISODE).
     * @param mediaSourceIndex Optional index of the specific media source to use.
     * @param startFromBeginning Whether to start playback from position 0 instead of saved
     *   position.
     * @param maxStreamingBitrate Optional maximum bitrate in bps for transcode resolution.
     * @param deviceProfile Optional device profile for transcode compatibility checks.
     * @param enableDirectPlay Whether direct play is allowed for this item.
     * @return The constructed [PlayerItem], or `null` if the item could not be retrieved.
     */
    suspend fun getInitialItem(
        itemId: Uuid,
        itemKind: FindroidItemKind,
        mediaSourceIndex: Int? = null,
        startFromBeginning: Boolean = false,
        maxStreamingBitrate: Int? = null,
        deviceProfile: DeviceProfile? = null,
        enableDirectPlay: Boolean = true,
    ): PlayerItem? {
        Timber.d("Retrieving initial player item")

        cachedSeasons = null
        loadedSeasonIds.clear()
        exhaustedSeasonIds.clear()
        hydratedEpisodeIds.clear()

        val initialItem =
            when (itemKind) {
                FindroidItemKind.MOVIE -> {
                    seriesId = null
                    currentSeasonIndex = null
                    val movie = repository.getMovie(itemId)
                    items = movie.toPlaylist().toMutableList()
                    movie
                }
                FindroidItemKind.VIDEO -> {
                    seriesId = null
                    currentSeasonIndex = null
                    val video = repository.getItem(itemId) ?: return null
                    items = video.toPlaylist().toMutableList()
                    video
                }
                FindroidItemKind.SERIES -> {
                    val nextUpEpisode = repository.getNextUp(itemId).firstOrNull()

                    val season =
                        if (nextUpEpisode != null) {
                            repository.getSeason(nextUpEpisode.seasonId)
                        } else {
                            val seasons = repository.getSeasons(itemId)
                            if (seasons.isEmpty()) {
                                return null
                            }
                            seasons.first()
                        }

                    seriesId = itemId
                    currentSeasonIndex = season.indexNumber
                    loadedSeasonIds.add(season.id)

                    val episodes =
                        repository
                            .getEpisodes(
                                seriesId = itemId,
                                seasonId = season.id,
                                fields = null,
                            )
                            .filter { !it.missing }

                    if (episodes.isEmpty()) {
                        return null
                    }

                    val episode = nextUpEpisode ?: episodes.first()

                    items = episodes.flatMap { it.toPlaylist() }.toMutableList()
                    episode
                }
                FindroidItemKind.SEASON -> {
                    val season = repository.getSeason(itemId)
                    seriesId = season.seriesId
                    currentSeasonIndex = season.indexNumber
                    loadedSeasonIds.add(season.id)

                    val episodes =
                        repository
                            .getEpisodes(
                                seriesId = season.seriesId,
                                seasonId = season.id,
                                fields = null,
                            )
                            .filter { !it.missing }

                    if (episodes.isEmpty()) {
                        return null
                    }

                    val episode = episodes.first()

                    items = episodes.flatMap { it.toPlaylist() }.toMutableList()
                    episode
                }
                FindroidItemKind.EPISODE -> {
                    val episode = repository.getEpisode(itemId)
                    hydratedEpisodeIds.add(episode.id)
                    seriesId = episode.seriesId
                    currentSeasonIndex = episode.parentIndexNumber
                    loadedSeasonIds.add(episode.seasonId)

                    val episodes =
                        repository
                            .getEpisodes(
                                seriesId = episode.seriesId,
                                seasonId = episode.seasonId,
                                fields = null,
                            )
                            .filter { !it.missing }

                    items =
                        episodes
                            .flatMap { stub ->
                                val resolved = if (stub.id == episode.id) episode else stub
                                resolved.toPlaylist()
                            }
                            .toMutableList()
                    episode
                }
                else -> null
            }

        if (initialItem == null) {
            return null
        }

        playerItems.clear()

        currentItemIndex = items.indexOfFirst { it.id == initialItem.id }

        val playbackPosition =
            if (!startFromBeginning) initialItem.playbackPositionTicks / 10000 else 0
        val playerItem =
            initialItem.toPlayerItem(
                mediaSourceIndex = mediaSourceIndex,
                playbackPosition = playbackPosition,
                maxStreamingBitrate = maxStreamingBitrate,
                deviceProfile = deviceProfile,
                enableDirectPlay = enableDirectPlay,
            )
        playerItems.add(playerItem)

        return playerItem
    }

    /**
     * Retrieves the previous [PlayerItem] in the active playlist relative to [currentItemIndex].
     * Lazily queries the preceding season if at the season boundary.
     *
     * @param maxStreamingBitrate Optional maximum bitrate in bps for transcode resolution.
     * @param deviceProfile Optional device profile for transcode compatibility checks.
     * @param enableDirectPlay Whether direct play is allowed for this item.
     * @return The previous [PlayerItem], or `null` if at the start of the playlist or on error.
     */
    suspend fun getPreviousPlayerItem(
        maxStreamingBitrate: Int? = null,
        deviceProfile: DeviceProfile? = null,
        enableDirectPlay: Boolean = true,
    ): PlayerItem? {
        Timber.d("Retrieving previous player item")

        if (currentItemIndex <= 0) {
            val loaded = loadPreviousSeasonEpisodes()
            if (!loaded || currentItemIndex <= 0) {
                return null
            }
        }

        val itemIndex = currentItemIndex - 1
        val item = items[itemIndex]
        val cached = playerItems.firstOrNull { it.itemId == item.id }
        if (cached != null) {
            return cached
        }

        return try {
            val converted =
                item.toPlayerItem(
                    mediaSourceIndex = null,
                    playbackPosition = 0L,
                    maxStreamingBitrate = maxStreamingBitrate,
                    deviceProfile = deviceProfile,
                    enableDirectPlay = enableDirectPlay,
                )
            playerItems.add(converted)
            converted
        } catch (e: Exception) {
            Timber.e("Failed to retrieve previous player item: $e")
            null
        }
    }

    /**
     * Retrieves the next [PlayerItem] in the active playlist relative to [currentItemIndex]. Lazily
     * queries the subsequent season if at the season boundary.
     *
     * @param maxStreamingBitrate Optional maximum bitrate in bps for transcode resolution.
     * @param deviceProfile Optional device profile for transcode compatibility checks.
     * @param enableDirectPlay Whether direct play is allowed for this item.
     * @return The next [PlayerItem], or `null` if at the end of the playlist or on error.
     */
    suspend fun getNextPlayerItem(
        maxStreamingBitrate: Int? = null,
        deviceProfile: DeviceProfile? = null,
        enableDirectPlay: Boolean = true,
    ): PlayerItem? {
        Timber.d("Retrieving next player item")

        if (currentItemIndex >= items.lastIndex) {
            val loaded = loadNextSeasonEpisodes()
            if (!loaded || currentItemIndex >= items.lastIndex) {
                return null
            }
        }

        val itemIndex = currentItemIndex + 1
        val item = items[itemIndex]
        val cached = playerItems.firstOrNull { it.itemId == item.id }
        if (cached != null) {
            return cached
        }

        return try {
            val converted =
                item.toPlayerItem(
                    mediaSourceIndex = null,
                    playbackPosition = 0L,
                    maxStreamingBitrate = maxStreamingBitrate,
                    deviceProfile = deviceProfile,
                    enableDirectPlay = enableDirectPlay,
                )
            playerItems.add(converted)
            converted
        } catch (e: Exception) {
            Timber.e("Failed to retrieve next player item: $e")
            null
        }
    }

    /**
     * Seeds known series seasons so boundary checks are immediately accurate without refetching.
     */
    fun cacheSeasons(seasons: List<FindroidSeason>) {
        if (seasons.isNotEmpty() && cachedSeasons == null) {
            cachedSeasons = seasons
        }
    }

    /**
     * Returns whether an episode exists before [currentItemId] in the active series playlist,
     * independent of whether its stream URL has finished resolving into the player queue.
     */
    fun hasPreviousInPlaylist(currentItemId: Uuid? = null): Boolean {
        val (idx, boundarySeasonIdx) =
            synchronized(items) {
                val resolved =
                    if (currentItemId != null) {
                        items.indexOfFirst { it.id == currentItemId }
                    } else {
                        currentItemIndex
                    }
                val firstSeason = (items.firstOrNull() as? FindroidEpisode)?.parentIndexNumber
                resolved to (firstSeason ?: currentSeasonIndex)
            }
        if (idx > 0) return true
        if (idx != 0 || seriesId == null) return false
        val seasonIdx = boundarySeasonIdx ?: return false
        if (seasonIdx <= 1) return false
        val seasons = cachedSeasons
        return seasons?.any {
            it.indexNumber in 1 until seasonIdx &&
                it.id !in loadedSeasonIds &&
                it.id !in exhaustedSeasonIds
        } ?: true
    }

    /**
     * Returns whether an episode exists after [currentItemId] in the active series playlist,
     * independent of whether its stream URL has finished resolving into the player queue.
     */
    fun hasNextInPlaylist(currentItemId: Uuid? = null): Boolean {
        val (idx, lastIdx, boundarySeasonIdx) =
            synchronized(items) {
                val resolved =
                    if (currentItemId != null) {
                        items.indexOfFirst { it.id == currentItemId }
                    } else {
                        currentItemIndex
                    }
                val lastSeason = (items.lastOrNull() as? FindroidEpisode)?.parentIndexNumber
                Triple(resolved, items.lastIndex, lastSeason ?: currentSeasonIndex)
            }
        if (idx in 0 until lastIdx) return true
        if (idx < 0 || seriesId == null) return false
        val seasonIdx = boundarySeasonIdx ?: return false
        if (seasonIdx <= 0) return false
        val seasons = cachedSeasons ?: return false
        return seasons.any {
            it.indexNumber > seasonIdx && it.id !in loadedSeasonIds && it.id !in exhaustedSeasonIds
        }
    }

    /**
     * Retrieves the [PlayerItem] immediately preceding [anchorItemId] in the active playlist,
     * lazily loading the preceding season if [anchorItemId] is at the start of the loaded items.
     */
    suspend fun getPreviousPlayerItemBefore(
        anchorItemId: Uuid,
        maxStreamingBitrate: Int? = null,
        deviceProfile: DeviceProfile? = null,
        enableDirectPlay: Boolean = true,
    ): PlayerItem? {
        var anchorIdx = synchronized(items) { items.indexOfFirst { it.id == anchorItemId } }
        if (anchorIdx < 0) return null

        if (anchorIdx == 0) {
            val loaded = loadPreviousSeasonEpisodes()
            anchorIdx = synchronized(items) { items.indexOfFirst { it.id == anchorItemId } }
            if (!loaded || anchorIdx <= 0) {
                return null
            }
        }

        val item = synchronized(items) { items.getOrNull(anchorIdx - 1) } ?: return null
        return convertAndCachePlayerItem(
            item = item,
            maxStreamingBitrate = maxStreamingBitrate,
            deviceProfile = deviceProfile,
            enableDirectPlay = enableDirectPlay,
        )
    }

    /**
     * Retrieves the [PlayerItem] immediately following [anchorItemId] in the active playlist,
     * lazily loading the next season if [anchorItemId] is at the end of the loaded items.
     */
    suspend fun getNextPlayerItemAfter(
        anchorItemId: Uuid,
        maxStreamingBitrate: Int? = null,
        deviceProfile: DeviceProfile? = null,
        enableDirectPlay: Boolean = true,
    ): PlayerItem? {
        var anchorIdx = synchronized(items) { items.indexOfFirst { it.id == anchorItemId } }
        if (anchorIdx < 0) return null

        val lastIdx = synchronized(items) { items.lastIndex }
        if (anchorIdx >= lastIdx) {
            val loaded = loadNextSeasonEpisodes()
            anchorIdx = synchronized(items) { items.indexOfFirst { it.id == anchorItemId } }
            val updatedLastIdx = synchronized(items) { items.lastIndex }
            if (!loaded || anchorIdx < 0 || anchorIdx >= updatedLastIdx) {
                return null
            }
        }

        val item = synchronized(items) { items.getOrNull(anchorIdx + 1) } ?: return null
        return convertAndCachePlayerItem(
            item = item,
            maxStreamingBitrate = maxStreamingBitrate,
            deviceProfile = deviceProfile,
            enableDirectPlay = enableDirectPlay,
        )
    }

    private suspend fun convertAndCachePlayerItem(
        item: FindroidItem,
        maxStreamingBitrate: Int?,
        deviceProfile: DeviceProfile?,
        enableDirectPlay: Boolean,
    ): PlayerItem? {
        val cached = synchronized(playerItems) { playerItems.firstOrNull { it.itemId == item.id } }
        if (cached != null) {
            return cached
        }
        return try {
            val converted =
                item.toPlayerItem(
                    mediaSourceIndex = null,
                    playbackPosition = 0L,
                    maxStreamingBitrate = maxStreamingBitrate,
                    deviceProfile = deviceProfile,
                    enableDirectPlay = enableDirectPlay,
                )
            synchronized(playerItems) {
                if (playerItems.none { it.itemId == converted.itemId }) {
                    playerItems.add(converted)
                }
            }
            converted
        } catch (e: Exception) {
            Timber.e("Failed to convert playlist item ${item.id}: $e")
            null
        }
    }

    private suspend fun loadNextSeasonEpisodes(): Boolean {
        val sId = seriesId ?: return false
        val boundarySeasonIdx =
            synchronized(items) {
                (items.lastOrNull() as? FindroidEpisode)?.parentIndexNumber ?: currentSeasonIndex
            } ?: return false
        // Do not advance from Season 0 (Specials) or unnumbered seasons into Season 1
        if (boundarySeasonIdx <= 0) return false
        try {
            val seasons = cachedSeasons ?: repository.getSeasons(sId).also { cachedSeasons = it }
            val candidates =
                seasons
                    .filter {
                        it.indexNumber > boundarySeasonIdx &&
                            it.id !in loadedSeasonIds &&
                            it.id !in exhaustedSeasonIds
                    }
                    .sortedBy { it.indexNumber }

            for (nextSeason in candidates) {
                val nextEpisodes =
                    repository
                        .getEpisodes(
                            seriesId = sId,
                            seasonId = nextSeason.id,
                            fields = null,
                        )
                        .filter { !it.missing }

                if (nextEpisodes.isEmpty()) {
                    exhaustedSeasonIds.add(nextSeason.id)
                    continue
                }

                val newItems = nextEpisodes.flatMap { it.toPlaylist() }
                loadedSeasonIds.add(nextSeason.id)
                synchronized(items) { items.addAll(newItems) }
                return true
            }
            return false
        } catch (e: Exception) {
            Timber.e(e, "Failed to load next season episodes")
            return false
        }
    }

    private suspend fun loadPreviousSeasonEpisodes(): Boolean {
        val sId = seriesId ?: return false
        val boundarySeasonIdx =
            synchronized(items) {
                (items.firstOrNull() as? FindroidEpisode)?.parentIndexNumber ?: currentSeasonIndex
            } ?: return false
        // Intentionally skip Season 0 (Specials) when traversing backwards from Season 1
        if (boundarySeasonIdx <= 1) return false

        try {
            val seasons = cachedSeasons ?: repository.getSeasons(sId).also { cachedSeasons = it }
            val candidates =
                seasons
                    .filter {
                        it.indexNumber in 1 until boundarySeasonIdx &&
                            it.id !in loadedSeasonIds &&
                            it.id !in exhaustedSeasonIds
                    }
                    .sortedByDescending { it.indexNumber }

            for (prevSeason in candidates) {
                val prevEpisodes =
                    repository
                        .getEpisodes(
                            seriesId = sId,
                            seasonId = prevSeason.id,
                            fields = null,
                        )
                        .filter { !it.missing }

                if (prevEpisodes.isEmpty()) {
                    exhaustedSeasonIds.add(prevSeason.id)
                    continue
                }

                val prevItems = prevEpisodes.flatMap { it.toPlaylist() }
                loadedSeasonIds.add(prevSeason.id)
                synchronized(items) { items.addAll(0, prevItems) }
                currentItemIndex += prevItems.size
                return true
            }
            return false
        } catch (e: Exception) {
            Timber.e(e, "Failed to load previous season episodes")
            return false
        }
    }

    /**
     * Updates [currentItemIndex] to match the specified item ID and synchronizes season pointers.
     *
     * @param itemId Unique identifier of the target item in the playlist.
     */
    fun setCurrentMediaItemIndex(itemId: Uuid) {
        val idx = items.indexOfFirst { it.id == itemId }
        if (idx >= 0) {
            currentItemIndex = idx
            val currentItem = items[idx]
            if (currentItem is FindroidEpisode) {
                currentSeasonIndex = currentItem.parentIndexNumber
            }
        }
    }

    /** Resolves and builds a [PlayerItem] with explicit quality and device profile constraints. */
    suspend fun resolvePlayerItem(
        itemId: Uuid,
        mediaSourceIndex: Int? = null,
        playbackPosition: Long = 0L,
        maxStreamingBitrate: Int? = null,
        deviceProfile: DeviceProfile? = null,
        enableDirectPlay: Boolean = true,
    ): PlayerItem? {
        val item =
            items.firstOrNull { it.id == itemId } ?: repository.getItem(itemId) ?: return null
        return try {
            item.toPlayerItem(
                mediaSourceIndex = mediaSourceIndex,
                playbackPosition = playbackPosition,
                maxStreamingBitrate = maxStreamingBitrate,
                deviceProfile = deviceProfile,
                enableDirectPlay = enableDirectPlay,
            )
        } catch (e: Exception) {
            Timber.e(e, "Error resolving player item $itemId")
            null
        }
    }

    private suspend fun FindroidItem.toPlayerItem(
        mediaSourceIndex: Int?,
        playbackPosition: Long,
        maxStreamingBitrate: Int? = null,
        deviceProfile: DeviceProfile? = null,
        enableDirectPlay: Boolean = true,
    ): PlayerItem {
        Timber.d("Converting FindroidItem ${this.id} to PlayerItem")

        val (hydratedItem, mediaSources) =
            coroutineScope {
                val itemDeferred =
                    if (this@toPlayerItem is FindroidEpisode && id !in hydratedEpisodeIds) {
                        async {
                            try {
                                repository.getEpisode(id).also { hydrated ->
                                    hydratedEpisodeIds.add(id)
                                    synchronized(items) {
                                        val idx = items.indexOfFirst { it.id == id }
                                        if (idx >= 0) {
                                            items[idx] = hydrated
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                Timber.w(
                                    e,
                                    "Failed to hydrate full metadata for episode $id; using stub",
                                )
                                this@toPlayerItem
                            }
                        }
                    } else {
                        null
                    }
                val sourcesDeferred = async {
                    try {
                        repository.getMediaSources(
                            itemId = id,
                            includePath = true,
                            maxStreamingBitrate = maxStreamingBitrate,
                            deviceProfile = deviceProfile?.let(::JvmDeviceProfile),
                            enableDirectPlay = enableDirectPlay,
                        )
                    } catch (e: Exception) {
                        Timber.e(e, "Error fetching media sources for $id")
                        emptyList()
                    }
                }
                (itemDeferred?.await() ?: this@toPlayerItem) to sourcesDeferred.await()
            }
        val mediaSource =
            if (mediaSourceIndex == null) {
                mediaSources.firstOrNull { it.type == FindroidSourceType.LOCAL }
                    ?: mediaSources.firstOrNull()
            } else {
                mediaSources.getOrNull(mediaSourceIndex) ?: mediaSources.firstOrNull()
            }
        if (mediaSource == null) {
            throw IllegalStateException("No media source available for item $id")
        }

        val playMethod =
            PlayMethodHelper.determinePlayMethod(
                supportsDirectPlay = mediaSource.supportsDirectPlay,
                enableDirectPlay = enableDirectPlay,
                transcodingUrl = mediaSource.transcodingUrl,
            )

        val targetUri =
            if (mediaSource.type == FindroidSourceType.LOCAL && mediaSource.path.isNotBlank()) {
                mediaSource.path
            } else if (
                playMethod != FindroidPlayMethod.DIRECT_PLAY ||
                    !mediaSource.transcodingUrl.isNullOrBlank()
            ) {
                StreamUtils.buildStreamUrl(
                    baseUrl = repository.getBaseUrl(),
                    itemId = id,
                    mediaSourceId = mediaSource.id,
                    transcodingUrl = mediaSource.transcodingUrl,
                )
            } else {
                mediaSource.path.takeIf { it.isNotBlank() }
                    ?: StreamUtils.buildStreamUrl(
                        baseUrl = repository.getBaseUrl(),
                        itemId = id,
                        mediaSourceId = mediaSource.id,
                        transcodingUrl = null,
                    )
            }

        val externalSubtitles =
            if (playMethod != FindroidPlayMethod.DIRECT_PLAY) {
                mediaSource.mediaStreams
                    .filter { mediaStream ->
                        mediaStream.type == FindroidMediaStreamType.SUBTITLE &&
                            !mediaStream.path.isNullOrBlank()
                    }
                    .map { mediaStream ->
                        ExternalSubtitle(
                            title = mediaStream.title,
                            language = mediaStream.language,
                            uri = mediaStream.path!!.toUri(),
                            mimeType =
                                when (mediaStream.codec.lowercase()) {
                                    "subrip",
                                    "srt" -> MimeTypes.APPLICATION_SUBRIP
                                    "webvtt",
                                    "vtt" -> MimeTypes.TEXT_VTT
                                    "ass",
                                    "ssa" -> MimeTypes.TEXT_SSA
                                    else -> MimeTypes.TEXT_VTT
                                },
                            isForced = mediaStream.isForced ?: false,
                            isHearingImpaired = mediaStream.isHearingImpaired ?: false,
                            isDefault = mediaStream.isDefault ?: false,
                            codec = mediaStream.codec,
                            displayTitle = mediaStream.displayTitle,
                            index = mediaStream.index,
                        )
                    }
            } else {
                mediaSource.mediaStreams
                    .filter { mediaStream ->
                        mediaStream.isExternal &&
                            mediaStream.type == FindroidMediaStreamType.SUBTITLE &&
                            !mediaStream.path.isNullOrBlank()
                    }
                    .map { mediaStream ->
                        ExternalSubtitle(
                            title = mediaStream.title,
                            language = mediaStream.language,
                            uri = mediaStream.path!!.toUri(),
                            mimeType =
                                when (mediaStream.codec.lowercase()) {
                                    "subrip",
                                    "srt" -> MimeTypes.APPLICATION_SUBRIP
                                    "webvtt",
                                    "vtt" -> MimeTypes.TEXT_VTT
                                    "ass",
                                    "ssa" -> MimeTypes.TEXT_SSA
                                    else -> MimeTypes.TEXT_UNKNOWN
                                },
                            isForced = mediaStream.isForced ?: false,
                            isHearingImpaired = mediaStream.isHearingImpaired ?: false,
                            isDefault = mediaStream.isDefault ?: false,
                            codec = mediaStream.codec,
                            displayTitle = mediaStream.displayTitle,
                            index = mediaStream.index,
                        )
                    }
            }
        val trickplayInfo =
            when (hydratedItem) {
                is FindroidSources -> {
                    hydratedItem.trickplayInfo?.get(mediaSource.id)?.let {
                        TrickplayInfo(
                            width = it.width,
                            height = it.height,
                            tileWidth = it.tileWidth,
                            tileHeight = it.tileHeight,
                            thumbnailCount = it.thumbnailCount,
                            interval = it.interval,
                            bandwidth = it.bandwidth,
                        )
                    }
                }
                else -> null
            }

        val mainName = (hydratedItem as? FindroidPart)?.parentName ?: hydratedItem.name

        val partName = if (mediaSource.name.isPartName()) mediaSource.name else null

        val episodeInfo =
            when (hydratedItem) {
                is FindroidPart -> {
                    EpisodeInfo(
                        hydratedItem.parentIndexNumber,
                        hydratedItem.indexNumber,
                        hydratedItem.indexNumberEnd,
                        null,
                    )
                }

                is FindroidEpisode -> {
                    EpisodeInfo(
                        hydratedItem.parentIndexNumber,
                        hydratedItem.indexNumber,
                        hydratedItem.indexNumberEnd,
                        hydratedItem.seriesName,
                    )
                }

                else -> {
                    EpisodeInfo(null, null, null, null)
                }
            }

        val mediaType =
            when (hydratedItem) {
                is FindroidPart -> {
                    if (hydratedItem.parentIndexNumber == null) {
                        PlayerMediaType.MOVIE
                    } else {
                        PlayerMediaType.EPISODE
                    }
                }
                is FindroidEpisode -> PlayerMediaType.EPISODE
                else -> PlayerMediaType.MOVIE
            }

        return PlayerItem(
            name = mainName,
            itemId = hydratedItem.id,
            partName = partName,
            mediaType = mediaType,
            mediaSourceId = mediaSource.id,
            mediaSourceUri = targetUri,
            playbackPosition = playbackPosition,
            parentIndexNumber = episodeInfo.parentIndexNumber,
            indexNumber = episodeInfo.indexNumber,
            indexNumberEnd = episodeInfo.indexNumberEnd,
            seriesName = episodeInfo.seriesName,
            externalSubtitles = externalSubtitles,
            chapters = hydratedItem.chapters.toPlayerChapters(),
            trickplayInfo = trickplayInfo,
            images = hydratedItem.images.toPlayerImages(),
            playSessionId = mediaSource.playSessionId,
        )
    }

    private fun List<FindroidChapter>.toPlayerChapters(): List<PlayerChapter> {
        val serverUrl = repository.getBaseUrl()
        return this.map { chapter ->
            val imageUri =
                chapter.imageUri?.let { uri ->
                    if (uri.startsWith("/")) {
                        "$serverUrl$uri"
                    } else uri
                }
            PlayerChapter(
                startPosition = chapter.startPosition,
                name = chapter.name,
                imageUri = imageUri,
            )
        }
    }

    private fun FindroidItem.toPlaylist(): List<FindroidItem> {
        val items = mutableListOf<FindroidItem>()
        items.add(this)
        val parts =
            when (this) {
                is FindroidMovie -> this.additionalParts
                is FindroidEpisode -> this.additionalParts
                else -> emptyList()
            }
        for (part in parts) {
            items.add(part)
        }
        return items
    }

    private fun FindroidImage.toPlayerImage() =
        PlayerImage(
            uri = uri?.let(android.net.Uri::parse),
            blurHash = blurHash,
        )

    private fun FindroidImages.toPlayerImages() =
        PlayerImages(
            primary = primary?.toPlayerImage(),
            backdrop = backdrop?.toPlayerImage(),
            logo = logo?.toPlayerImage(),
            showPrimary = showPrimary?.toPlayerImage(),
            showBackdrop = showBackdrop?.toPlayerImage(),
            showLogo = showLogo?.toPlayerImage(),
        )

    private data class EpisodeInfo(
        val parentIndexNumber: Int?,
        val indexNumber: Int?,
        val indexNumberEnd: Int?,
        val seriesName: String?,
    )
}
