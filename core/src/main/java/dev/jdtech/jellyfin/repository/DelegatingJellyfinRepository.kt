package dev.jdtech.jellyfin.repository

import androidx.paging.PagingData
import dev.jdtech.jellyfin.models.FindroidBoxSet
import dev.jdtech.jellyfin.models.FindroidCollection
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemField
import dev.jdtech.jellyfin.models.FindroidItemFilter
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidPart
import dev.jdtech.jellyfin.models.FindroidPerson
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.models.FindroidPublicSystemInfo
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidSegment
import dev.jdtech.jellyfin.models.FindroidSeriesStatus
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidTranscodingInfo
import dev.jdtech.jellyfin.models.FindroidUserConfiguration
import dev.jdtech.jellyfin.models.FindroidUserView
import dev.jdtech.jellyfin.models.FindroidVideoType
import dev.jdtech.jellyfin.models.PlaybackDeviceProfile
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.models.SortOrder
import dev.jdtech.jellyfin.network.ServerConnectionManager
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

/**
 * Delegates [JellyfinRepository] calls dynamically between [online] and [offline] implementations
 * based on the live [ServerConnectionManager] state, enabling seamless transitions without
 * restarts.
 */
class DelegatingJellyfinRepository(
    private val online: JellyfinRepositoryImpl,
    private val offline: JellyfinRepositoryOfflineImpl,
    private val connectionManager: ServerConnectionManager,
) : JellyfinRepository {
    private fun current(): JellyfinRepository =
        if (connectionManager.state.value.isOffline) offline else online

    override suspend fun getAdditionalParts(itemId: Uuid): List<FindroidPart> =
        current().getAdditionalParts(itemId)

    override suspend fun getPublicSystemInfo(): FindroidPublicSystemInfo =
        current().getPublicSystemInfo()

    override suspend fun authorizeQuickConnect(code: String): Boolean =
        current().authorizeQuickConnect(code)

    override suspend fun getUserViews(): List<FindroidUserView> = current().getUserViews()

    override suspend fun getEpisode(itemId: Uuid): FindroidEpisode = current().getEpisode(itemId)

    override suspend fun getMovie(itemId: Uuid): FindroidMovie = current().getMovie(itemId)

    override suspend fun getShow(itemId: Uuid): FindroidShow = current().getShow(itemId)

    override suspend fun getSeason(itemId: Uuid): FindroidSeason = current().getSeason(itemId)

    override suspend fun getLibraries(): List<FindroidCollection> = current().getLibraries()

    override suspend fun getItemCollections(itemId: Uuid): List<FindroidBoxSet> =
        current().getItemCollections(itemId)

    override suspend fun getItem(itemId: Uuid): FindroidItem? = current().getItem(itemId)

    override suspend fun getItems(
        parentId: Uuid?,
        includeTypes: List<FindroidItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        filters: List<FindroidItemFilter>?,
        startIndex: Int?,
        limit: Int?,
    ): List<FindroidItem> =
        current()
            .getItems(
                parentId = parentId,
                includeTypes = includeTypes,
                recursive = recursive,
                sortBy = sortBy,
                sortOrder = sortOrder,
                filters = filters,
                startIndex = startIndex,
                limit = limit,
            )

    override suspend fun getItemsPaging(
        parentId: Uuid?,
        includeTypes: List<FindroidItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        filters: List<FindroidItemFilter>?,
    ): Flow<PagingData<FindroidItem>> =
        current()
            .getItemsPaging(
                parentId = parentId,
                includeTypes = includeTypes,
                recursive = recursive,
                sortBy = sortBy,
                sortOrder = sortOrder,
                filters = filters,
            )

    override suspend fun getPerson(personId: Uuid): FindroidPerson = current().getPerson(personId)

    override suspend fun getPersonItems(
        personIds: List<Uuid>,
        includeTypes: List<FindroidItemKind>?,
        recursive: Boolean,
    ): List<FindroidItem> = current().getPersonItems(personIds, includeTypes, recursive)

    override suspend fun getFavoriteItems(): List<FindroidItem> = current().getFavoriteItems()

    override suspend fun getSearchItems(query: String): List<FindroidItem> =
        current().getSearchItems(query)

    override suspend fun getSearchSuggestions(): List<String> = current().getSearchSuggestions()

    override suspend fun getAvailableContentTypes(): List<FindroidItemKind> =
        current().getAvailableContentTypes()

    override suspend fun getAvailableVideoQualities(): List<String> =
        current().getAvailableVideoQualities()

    override suspend fun getAvailableItemFilters(): List<FindroidItemFilter> =
        current().getAvailableItemFilters()

    override suspend fun getAvailableSeriesStatuses(): List<FindroidSeriesStatus> =
        current().getAvailableSeriesStatuses()

    override suspend fun getAvailableFeatures(): List<String> = current().getAvailableFeatures()

    override suspend fun getGenres(includeItemTypes: List<FindroidItemKind>?): List<String> =
        current().getGenres(includeItemTypes)

    override suspend fun getTags(includeItemTypes: List<FindroidItemKind>?): List<String> =
        current().getTags(includeItemTypes)

    override suspend fun getStudios(includeItemTypes: List<FindroidItemKind>?): List<String> =
        current().getStudios(includeItemTypes)

    override suspend fun getOfficialRatings(
        includeItemTypes: List<FindroidItemKind>?,
    ): List<String> = current().getOfficialRatings(includeItemTypes)

    override suspend fun getYears(includeItemTypes: List<FindroidItemKind>?): List<Int> =
        current().getYears(includeItemTypes)

    override suspend fun getAudioLanguages(
        includeItemTypes: List<FindroidItemKind>?,
    ): List<String> = current().getAudioLanguages(includeItemTypes)

    override suspend fun getSubtitleLanguages(
        includeItemTypes: List<FindroidItemKind>?,
    ): List<String> = current().getSubtitleLanguages(includeItemTypes)

    override suspend fun getSearchItemsFiltered(
        query: String,
        includeItemTypes: List<FindroidItemKind>?,
        seriesStatuses: List<FindroidSeriesStatus>?,
        genres: List<String>?,
        tags: List<String>?,
        officialRatings: List<String>?,
        years: List<Int>?,
        studios: List<String>?,
        audioLanguages: List<String>?,
        subtitleLanguages: List<String>?,
        filters: List<FindroidItemFilter>?,
        is3D: Boolean?,
        hasSubtitles: Boolean?,
        is4K: Boolean?,
        isHD: Boolean?,
        videoTypes: List<FindroidVideoType>?,
        hasTrailer: Boolean?,
        hasSpecialFeatures: Boolean?,
        hasThemeSong: Boolean?,
        hasThemeVideo: Boolean?,
        minCommunityRating: Double?,
        startIndex: Int?,
        limit: Int?,
    ): List<FindroidItem> =
        current()
            .getSearchItemsFiltered(
                query = query,
                includeItemTypes = includeItemTypes,
                seriesStatuses = seriesStatuses,
                genres = genres,
                tags = tags,
                officialRatings = officialRatings,
                years = years,
                studios = studios,
                audioLanguages = audioLanguages,
                subtitleLanguages = subtitleLanguages,
                filters = filters,
                is3D = is3D,
                hasSubtitles = hasSubtitles,
                is4K = is4K,
                isHD = isHD,
                videoTypes = videoTypes,
                hasTrailer = hasTrailer,
                hasSpecialFeatures = hasSpecialFeatures,
                hasThemeSong = hasThemeSong,
                hasThemeVideo = hasThemeVideo,
                minCommunityRating = minCommunityRating,
                startIndex = startIndex,
                limit = limit,
            )

    override fun getSearchItemsFilteredPaging(
        query: String,
        includeItemTypes: List<FindroidItemKind>?,
        seriesStatuses: List<FindroidSeriesStatus>?,
        genres: List<String>?,
        tags: List<String>?,
        officialRatings: List<String>?,
        years: List<Int>?,
        studios: List<String>?,
        audioLanguages: List<String>?,
        subtitleLanguages: List<String>?,
        filters: List<FindroidItemFilter>?,
        is3D: Boolean?,
        hasSubtitles: Boolean?,
        is4K: Boolean?,
        isHD: Boolean?,
        videoTypes: List<FindroidVideoType>?,
        hasTrailer: Boolean?,
        hasSpecialFeatures: Boolean?,
        hasThemeSong: Boolean?,
        hasThemeVideo: Boolean?,
        minCommunityRating: Double?,
    ): Flow<PagingData<FindroidItem>> =
        current()
            .getSearchItemsFilteredPaging(
                query = query,
                includeItemTypes = includeItemTypes,
                seriesStatuses = seriesStatuses,
                genres = genres,
                tags = tags,
                officialRatings = officialRatings,
                years = years,
                studios = studios,
                audioLanguages = audioLanguages,
                subtitleLanguages = subtitleLanguages,
                filters = filters,
                is3D = is3D,
                hasSubtitles = hasSubtitles,
                is4K = is4K,
                isHD = isHD,
                videoTypes = videoTypes,
                hasTrailer = hasTrailer,
                hasSpecialFeatures = hasSpecialFeatures,
                hasThemeSong = hasThemeSong,
                hasThemeVideo = hasThemeVideo,
                minCommunityRating = minCommunityRating,
            )

    override suspend fun getRandomItem(): FindroidItem? = current().getRandomItem()

    override suspend fun getSuggestions(forceRefresh: Boolean): List<FindroidItem> =
        current().getSuggestions(forceRefresh)

    override suspend fun getResumeItems(): List<FindroidItem> = current().getResumeItems()

    override suspend fun getLatestMedia(parentId: Uuid): List<FindroidItem> =
        current().getLatestMedia(parentId)

    override suspend fun getSeasons(seriesId: Uuid, offline: Boolean): List<FindroidSeason> =
        current().getSeasons(seriesId, offline)

    override suspend fun getNextUp(seriesId: Uuid?): List<FindroidEpisode> =
        current().getNextUp(seriesId)

    override suspend fun getEpisodes(
        seriesId: Uuid,
        seasonId: Uuid,
        fields: List<FindroidItemField>?,
        startItemId: Uuid?,
        limit: Int?,
        offline: Boolean,
    ): List<FindroidEpisode> =
        current().getEpisodes(seriesId, seasonId, fields, startItemId, limit, offline)

    override suspend fun getMediaSources(
        itemId: Uuid,
        includePath: Boolean,
        maxStreamingBitrate: Int?,
        audioStreamIndex: Int?,
        subtitleStreamIndex: Int?,
        mediaSourceId: String?,
        deviceProfile: PlaybackDeviceProfile?,
        enableDirectPlay: Boolean,
    ): List<FindroidSource> =
        current()
            .getMediaSources(
                itemId = itemId,
                includePath = includePath,
                maxStreamingBitrate = maxStreamingBitrate,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
                mediaSourceId = mediaSourceId,
                deviceProfile = deviceProfile,
                enableDirectPlay = enableDirectPlay,
            )

    override suspend fun getStreamUrl(itemId: Uuid, mediaSourceId: String): String =
        current().getStreamUrl(itemId, mediaSourceId)

    override suspend fun getSegments(itemId: Uuid): List<FindroidSegment> =
        current().getSegments(itemId)

    override suspend fun getTrickplayData(itemId: Uuid, width: Int, index: Int): ByteArray? =
        current().getTrickplayData(itemId, width, index)

    override fun configureRemoteCapabilities(extraCommands: Collection<FindroidRemoteCommand>) {
        online.configureRemoteCapabilities(extraCommands)
    }

    override suspend fun postCapabilities(extraCommands: Collection<FindroidRemoteCommand>) =
        current().postCapabilities(extraCommands)

    override suspend fun postPlaybackStart(
        itemId: Uuid,
        positionTicks: Long?,
        playMethod: FindroidPlayMethod,
        mediaSourceId: String?,
        playSessionId: String?,
    ) = current().postPlaybackStart(itemId, positionTicks, playMethod, mediaSourceId, playSessionId)

    override suspend fun postPlaybackStop(
        itemId: Uuid,
        positionTicks: Long,
        playedPercentage: Int,
        mediaSourceId: String?,
        playSessionId: String?,
    ) =
        current()
            .postPlaybackStop(
                itemId,
                positionTicks,
                playedPercentage,
                mediaSourceId,
                playSessionId,
            )

    override suspend fun postPlaybackProgress(
        itemId: Uuid,
        positionTicks: Long,
        isPaused: Boolean,
        playMethod: FindroidPlayMethod,
        mediaSourceId: String?,
        playSessionId: String?,
        volumeLevel: Int?,
        isMuted: Boolean,
        audioStreamIndex: Int?,
        subtitleStreamIndex: Int?,
    ) =
        current()
            .postPlaybackProgress(
                itemId,
                positionTicks,
                isPaused,
                playMethod,
                mediaSourceId,
                playSessionId,
                volumeLevel,
                isMuted,
                audioStreamIndex,
                subtitleStreamIndex,
            )

    override suspend fun markAsFavorite(itemId: Uuid) = current().markAsFavorite(itemId)

    override suspend fun unmarkAsFavorite(itemId: Uuid) = current().unmarkAsFavorite(itemId)

    override suspend fun markAsPlayed(itemId: Uuid) = current().markAsPlayed(itemId)

    override suspend fun markAsUnplayed(itemId: Uuid) = current().markAsUnplayed(itemId)

    override fun getBaseUrl(): String = current().getBaseUrl()

    override fun getDeviceName(): String = current().getDeviceName()

    override suspend fun updateDeviceName(name: String) = current().updateDeviceName(name)

    override suspend fun getUserConfiguration(): FindroidUserConfiguration? =
        current().getUserConfiguration()

    override suspend fun getDownloads(): List<FindroidItem> = current().getDownloads()

    override fun getUserId(): Uuid = current().getUserId()

    override suspend fun getCurrentServer(): Server? = current().getCurrentServer()

    override suspend fun refreshUser(userId: Uuid): String? = current().refreshUser(userId)

    override suspend fun setCurrentUser(userId: Uuid) = current().setCurrentUser(userId)

    override suspend fun canTranscode(): Boolean = current().canTranscode()

    override suspend fun getActiveTranscodingInfo(
        playSessionId: String?,
    ): FindroidTranscodingInfo? = current().getActiveTranscodingInfo(playSessionId)
}
