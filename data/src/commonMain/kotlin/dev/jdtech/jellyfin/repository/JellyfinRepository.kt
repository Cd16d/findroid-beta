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
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

/**
 * Pure KMP repository interface defining operations for accessing Jellyfin media items, user views,
 * library contents, user metadata, and playback status.
 */
interface JellyfinRepository {
    suspend fun getAdditionalParts(itemId: Uuid): List<FindroidPart>

    suspend fun getPublicSystemInfo(): FindroidPublicSystemInfo

    suspend fun authorizeQuickConnect(code: String): Boolean

    suspend fun getUserViews(): List<FindroidUserView>

    suspend fun getEpisode(itemId: Uuid): FindroidEpisode

    suspend fun getMovie(itemId: Uuid): FindroidMovie

    suspend fun getShow(itemId: Uuid): FindroidShow

    suspend fun getSeason(itemId: Uuid): FindroidSeason

    suspend fun getLibraries(): List<FindroidCollection>

    suspend fun getItemCollections(itemId: Uuid): List<FindroidBoxSet> = emptyList()

    suspend fun getItem(itemId: Uuid): FindroidItem?

    suspend fun getItems(
        parentId: Uuid? = null,
        includeTypes: List<FindroidItemKind>? = null,
        recursive: Boolean = false,
        sortBy: SortBy = SortBy.defaultValue,
        sortOrder: SortOrder = SortOrder.ASCENDING,
        filters: List<FindroidItemFilter>? = null,
        startIndex: Int? = null,
        limit: Int? = null,
    ): List<FindroidItem>

    suspend fun getItemsPaging(
        parentId: Uuid? = null,
        includeTypes: List<FindroidItemKind>? = null,
        recursive: Boolean = false,
        sortBy: SortBy = SortBy.defaultValue,
        sortOrder: SortOrder = SortOrder.ASCENDING,
        filters: List<FindroidItemFilter>? = null,
    ): Flow<PagingData<FindroidItem>>

    suspend fun getPerson(personId: Uuid): FindroidPerson

    suspend fun getPersonItems(
        personIds: List<Uuid>,
        includeTypes: List<FindroidItemKind>? = null,
        recursive: Boolean = true,
    ): List<FindroidItem>

    suspend fun getFavoriteItems(): List<FindroidItem>

    suspend fun getSearchItems(query: String): List<FindroidItem>

    suspend fun getSearchSuggestions(): List<String>

    suspend fun getAvailableContentTypes(): List<FindroidItemKind>

    suspend fun getAvailableVideoQualities(): List<String>

    suspend fun getAvailableItemFilters(): List<FindroidItemFilter>

    suspend fun getAvailableSeriesStatuses(): List<FindroidSeriesStatus>

    suspend fun getAvailableFeatures(): List<String>

    suspend fun getGenres(includeItemTypes: List<FindroidItemKind>? = null): List<String>

    suspend fun getTags(includeItemTypes: List<FindroidItemKind>? = null): List<String>

    suspend fun getStudios(includeItemTypes: List<FindroidItemKind>? = null): List<String>

    suspend fun getOfficialRatings(includeItemTypes: List<FindroidItemKind>? = null): List<String>

    suspend fun getYears(includeItemTypes: List<FindroidItemKind>? = null): List<Int>

    suspend fun getAudioLanguages(includeItemTypes: List<FindroidItemKind>? = null): List<String>

    suspend fun getSubtitleLanguages(includeItemTypes: List<FindroidItemKind>? = null): List<String>

    suspend fun getSearchItemsFiltered(
        query: String,
        includeItemTypes: List<FindroidItemKind>? = null,
        seriesStatuses: List<FindroidSeriesStatus>? = null,
        genres: List<String>? = null,
        tags: List<String>? = null,
        officialRatings: List<String>? = null,
        years: List<Int>? = null,
        studios: List<String>? = null,
        audioLanguages: List<String>? = null,
        subtitleLanguages: List<String>? = null,
        filters: List<FindroidItemFilter>? = null,
        is3D: Boolean? = null,
        hasSubtitles: Boolean? = null,
        is4K: Boolean? = null,
        isHD: Boolean? = null,
        videoTypes: List<FindroidVideoType>? = null,
        hasTrailer: Boolean? = null,
        hasSpecialFeatures: Boolean? = null,
        hasThemeSong: Boolean? = null,
        hasThemeVideo: Boolean? = null,
        minCommunityRating: Double? = null,
        startIndex: Int? = null,
        limit: Int? = null,
    ): List<FindroidItem>

    fun getSearchItemsFilteredPaging(
        query: String,
        includeItemTypes: List<FindroidItemKind>? = null,
        seriesStatuses: List<FindroidSeriesStatus>? = null,
        genres: List<String>? = null,
        tags: List<String>? = null,
        officialRatings: List<String>? = null,
        years: List<Int>? = null,
        studios: List<String>? = null,
        audioLanguages: List<String>? = null,
        subtitleLanguages: List<String>? = null,
        filters: List<FindroidItemFilter>? = null,
        is3D: Boolean? = null,
        hasSubtitles: Boolean? = null,
        is4K: Boolean? = null,
        isHD: Boolean? = null,
        videoTypes: List<FindroidVideoType>? = null,
        hasTrailer: Boolean? = null,
        hasSpecialFeatures: Boolean? = null,
        hasThemeSong: Boolean? = null,
        hasThemeVideo: Boolean? = null,
        minCommunityRating: Double? = null,
    ): Flow<PagingData<FindroidItem>>

    suspend fun getRandomItem(): FindroidItem?

    suspend fun getSuggestions(forceRefresh: Boolean = false): List<FindroidItem>

    suspend fun getResumeItems(): List<FindroidItem>

    suspend fun getLatestMedia(parentId: Uuid): List<FindroidItem>

    suspend fun getSeasons(seriesId: Uuid, offline: Boolean = false): List<FindroidSeason>

    suspend fun getNextUp(seriesId: Uuid? = null): List<FindroidEpisode>

    suspend fun getEpisodes(
        seriesId: Uuid,
        seasonId: Uuid,
        fields: List<FindroidItemField>? = null,
        startItemId: Uuid? = null,
        limit: Int? = null,
        offline: Boolean = false,
    ): List<FindroidEpisode>

    suspend fun getMediaSources(
        itemId: Uuid,
        includePath: Boolean = false,
        maxStreamingBitrate: Int? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        mediaSourceId: String? = null,
        deviceProfile: PlaybackDeviceProfile? = null,
        enableDirectPlay: Boolean = true,
    ): List<FindroidSource>

    suspend fun getStreamUrl(itemId: Uuid, mediaSourceId: String): String

    suspend fun getSegments(itemId: Uuid): List<FindroidSegment>

    suspend fun getTrickplayData(itemId: Uuid, width: Int, index: Int): ByteArray?

    fun configureRemoteCapabilities(extraCommands: Collection<FindroidRemoteCommand>) {}

    suspend fun postCapabilities(extraCommands: Collection<FindroidRemoteCommand> = emptyList())

    suspend fun postPlaybackStart(
        itemId: Uuid,
        positionTicks: Long? = null,
        playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY,
        mediaSourceId: String? = null,
        playSessionId: String? = null,
    )

    suspend fun postPlaybackStop(
        itemId: Uuid,
        positionTicks: Long,
        playedPercentage: Int,
        mediaSourceId: String? = null,
        playSessionId: String? = null,
    )

    suspend fun postPlaybackProgress(
        itemId: Uuid,
        positionTicks: Long,
        isPaused: Boolean,
        playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY,
        mediaSourceId: String? = null,
        playSessionId: String? = null,
        volumeLevel: Int? = null,
        isMuted: Boolean = false,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
    )

    suspend fun markAsFavorite(itemId: Uuid)

    suspend fun unmarkAsFavorite(itemId: Uuid)

    suspend fun markAsPlayed(itemId: Uuid)

    suspend fun markAsUnplayed(itemId: Uuid)

    fun getBaseUrl(): String

    fun getDeviceName(): String

    suspend fun updateDeviceName(name: String)

    suspend fun getUserConfiguration(): FindroidUserConfiguration?

    suspend fun getDownloads(): List<FindroidItem>

    fun getUserId(): Uuid

    suspend fun getCurrentServer(): Server?

    suspend fun refreshUser(userId: Uuid): String?

    suspend fun setCurrentUser(userId: Uuid)

    suspend fun canTranscode(): Boolean

    suspend fun getActiveTranscodingInfo(playSessionId: String?): FindroidTranscodingInfo?
}
