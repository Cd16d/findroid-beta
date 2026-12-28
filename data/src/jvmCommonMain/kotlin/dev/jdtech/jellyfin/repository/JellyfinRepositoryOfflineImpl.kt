package dev.jdtech.jellyfin.repository

import androidx.paging.PagingData
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.FindroidBoxSet
import dev.jdtech.jellyfin.models.FindroidCollection
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImages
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
import dev.jdtech.jellyfin.models.toFindroidEpisode
import dev.jdtech.jellyfin.models.toFindroidMovie
import dev.jdtech.jellyfin.models.toFindroidSeason
import dev.jdtech.jellyfin.models.toFindroidSegment
import dev.jdtech.jellyfin.models.toFindroidShow
import dev.jdtech.jellyfin.models.toFindroidSource
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import java.io.File
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

class JellyfinRepositoryOfflineImpl(
    private val paths: PlatformPaths,
    private val jellyfinApi: JellyfinApi,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : JellyfinRepository {

    override suspend fun getAdditionalParts(itemId: Uuid): List<FindroidPart> {
        return emptyList()
    }

    override suspend fun getPublicSystemInfo(): FindroidPublicSystemInfo {
        throw Exception("System info not available in offline mode")
    }

    override suspend fun authorizeQuickConnect(code: String): Boolean {
        throw Exception("Quick Connect not available in offline mode")
    }

    override suspend fun getUserViews(): List<FindroidUserView> {
        return emptyList()
    }

    override suspend fun getMovie(itemId: Uuid): FindroidMovie =
        withContext(Dispatchers.IO) {
            database.getMovie(itemId).toFindroidMovie(database, jellyfinApi.userId!!)
        }

    override suspend fun getShow(itemId: Uuid): FindroidShow =
        withContext(Dispatchers.IO) {
            database.getShow(itemId).toFindroidShow(database, jellyfinApi.userId!!)
        }

    override suspend fun getSeason(itemId: Uuid): FindroidSeason =
        withContext(Dispatchers.IO) {
            database.getSeason(itemId).toFindroidSeason(database, jellyfinApi.userId!!)
        }

    override suspend fun getEpisode(itemId: Uuid): FindroidEpisode =
        withContext(Dispatchers.IO) {
            database.getEpisode(itemId).toFindroidEpisode(database, jellyfinApi.userId!!)
        }

    override suspend fun getLibraries(): List<FindroidCollection> {
        return emptyList()
    }

    override suspend fun getItemCollections(itemId: Uuid): List<FindroidBoxSet> = emptyList()

    override suspend fun getItem(itemId: Uuid): FindroidItem? {
        return null
    }

    override suspend fun getItems(
        parentId: Uuid?,
        includeTypes: List<FindroidItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        filters: List<FindroidItemFilter>?,
        startIndex: Int?,
        limit: Int?,
    ): List<FindroidItem> {
        return emptyList()
    }

    override suspend fun getItemsPaging(
        parentId: Uuid?,
        includeTypes: List<FindroidItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        filters: List<FindroidItemFilter>?,
    ): Flow<PagingData<FindroidItem>> {
        return flowOf(PagingData.empty())
    }

    override suspend fun getPerson(personId: Uuid): FindroidPerson {
        return FindroidPerson(
            id = personId,
            name = "",
            overview = "",
            images = FindroidImages(),
        )
    }

    override suspend fun getPersonItems(
        personIds: List<Uuid>,
        includeTypes: List<FindroidItemKind>?,
        recursive: Boolean,
    ): List<FindroidItem> {
        return emptyList()
    }

    override suspend fun getFavoriteItems(): List<FindroidItem> {
        return emptyList()
    }

    override suspend fun getAvailableContentTypes(): List<FindroidItemKind> =
        listOf(FindroidItemKind.MOVIE, FindroidItemKind.SERIES, FindroidItemKind.EPISODE)

    override suspend fun getAvailableVideoQualities(): List<String> =
        listOf("SD", "HD", "4K", "3D", "HAS_SUBTITLES")

    override suspend fun getAvailableItemFilters(): List<FindroidItemFilter> =
        listOf(
            FindroidItemFilter.IS_UNPLAYED,
            FindroidItemFilter.IS_PLAYED,
            FindroidItemFilter.IS_FAVORITE,
            FindroidItemFilter.IS_RESUMABLE,
        )

    override suspend fun getAvailableSeriesStatuses(): List<FindroidSeriesStatus> =
        listOf(
            FindroidSeriesStatus.CONTINUING,
            FindroidSeriesStatus.ENDED,
            FindroidSeriesStatus.UNRELEASED,
        )

    override suspend fun getAvailableFeatures(): List<String> =
        listOf(
            "HAS_SUBTITLES",
            "HAS_TRAILER",
            "HAS_EXTRA",
            "HAS_THEME_SONG",
            "HAS_THEME_VIDEO",
        )

    override suspend fun getGenres(includeItemTypes: List<FindroidItemKind>?): List<String> =
        emptyList()

    override suspend fun getTags(includeItemTypes: List<FindroidItemKind>?): List<String> =
        emptyList()

    override suspend fun getStudios(includeItemTypes: List<FindroidItemKind>?): List<String> =
        emptyList()

    override suspend fun getOfficialRatings(
        includeItemTypes: List<FindroidItemKind>?,
    ): List<String> = emptyList()

    override suspend fun getYears(includeItemTypes: List<FindroidItemKind>?): List<Int> =
        emptyList()

    override suspend fun getAudioLanguages(
        includeItemTypes: List<FindroidItemKind>?,
    ): List<String> = emptyList()

    override suspend fun getSubtitleLanguages(
        includeItemTypes: List<FindroidItemKind>?,
    ): List<String> = emptyList()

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
    ): List<FindroidItem> = getSearchItems(query)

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
    ): Flow<PagingData<FindroidItem>> = flow { emit(PagingData.from(getSearchItems(query))) }

    override suspend fun getRandomItem(): FindroidItem? = null

    override suspend fun getSearchSuggestions(): List<String> = emptyList()

    override suspend fun getSearchItems(query: String): List<FindroidItem> {
        return withContext(Dispatchers.IO) {
            val serverId =
                appPreferences.getValue(appPreferences.currentServer)
                    ?: return@withContext emptyList()
            val userId = jellyfinApi.userId ?: return@withContext emptyList()

            val movies =
                database.searchDownloadedMovies(serverId, userId, query).map {
                    it.toFindroidMovie(database, userId)
                }
            val shows =
                database.searchDownloadedShows(serverId, userId, query).map {
                    it.toFindroidShow(database, userId)
                }
            val episodes =
                database.searchDownloadedEpisodes(serverId, userId, query).map {
                    it.toFindroidEpisode(database, userId)
                }
            (movies + shows + episodes).distinctBy { it.id }
        }
    }

    override suspend fun getSuggestions(forceRefresh: Boolean): List<FindroidItem> {
        return emptyList()
    }

    override suspend fun getResumeItems(): List<FindroidItem> {
        return withContext(Dispatchers.IO) {
            val serverId =
                appPreferences.getValue(appPreferences.currentServer)
                    ?: return@withContext emptyList()
            val userId = jellyfinApi.userId ?: return@withContext emptyList()

            val movies =
                database
                    .getDownloadedMoviesByServerAndUser(serverId, userId)
                    .map { it.toFindroidMovie(database, userId) }
                    .filter { it.playbackPositionTicks > 0 }
            val episodes =
                database
                    .getDownloadedEpisodesByServerAndUser(serverId, userId)
                    .map { it.toFindroidEpisode(database, userId) }
                    .filter { it.playbackPositionTicks > 0 }
            (movies + episodes).distinctBy { it.id }
        }
    }

    override suspend fun getLatestMedia(parentId: Uuid): List<FindroidItem> {
        return emptyList()
    }

    override suspend fun getSeasons(seriesId: Uuid, offline: Boolean): List<FindroidSeason> =
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId ?: return@withContext emptyList()
            val downloadedEpisodes = database.getDownloadedEpisodesByShowAndUser(seriesId, userId)
            val seasonIds = downloadedEpisodes.map { it.seasonId }.toSet()
            database
                .getSeasonsByShowId(seriesId)
                .filter { seasonIds.contains(it.id) }
                .map { it.toFindroidSeason(database, userId) }
        }

    override suspend fun getNextUp(seriesId: Uuid?): List<FindroidEpisode> {
        return withContext(Dispatchers.IO) {
            val result = mutableListOf<FindroidEpisode>()
            val serverId =
                appPreferences.getValue(appPreferences.currentServer)
                    ?: return@withContext emptyList()
            val userId = jellyfinApi.userId ?: return@withContext emptyList()

            val shows =
                database.getDownloadedShowsByServerAndUser(serverId, userId).filter {
                    if (seriesId != null) it.id == seriesId else true
                }
            for (show in shows) {
                val episodes =
                    database.getDownloadedEpisodesByShowAndUser(show.id, userId).map {
                        it.toFindroidEpisode(database, userId)
                    }
                val indexOfLastPlayed = episodes.indexOfLast { it.played }
                if (indexOfLastPlayed == -1) {
                    episodes.firstOrNull()?.let { result.add(it) }
                } else {
                    episodes.getOrNull(indexOfLastPlayed + 1)?.let { result.add(it) }
                }
            }
            result.filter { it.playbackPositionTicks == 0L }
        }
    }

    override suspend fun getEpisodes(
        seriesId: Uuid,
        seasonId: Uuid,
        fields: List<FindroidItemField>?,
        startItemId: Uuid?,
        limit: Int?,
        offline: Boolean,
    ): List<FindroidEpisode> =
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId ?: return@withContext emptyList()
            val items =
                database.getDownloadedEpisodesBySeasonAndUser(seasonId, userId).map {
                    it.toFindroidEpisode(database, userId)
                }
            if (startItemId != null) return@withContext items.dropWhile { it.id != startItemId }
            items
        }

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
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId
            if (userId != null && database.isItemDownloadedForUser(userId, itemId)) {
                database.getSources(itemId).map { it.toFindroidSource(database) }
            } else {
                emptyList()
            }
        }

    override suspend fun getStreamUrl(itemId: Uuid, mediaSourceId: String): String {
        return ""
    }

    override suspend fun getSegments(itemId: Uuid): List<FindroidSegment> =
        withContext(Dispatchers.IO) { database.getSegments(itemId).map { it.toFindroidSegment() } }

    override suspend fun getTrickplayData(itemId: Uuid, width: Int, index: Int): ByteArray? =
        withContext(Dispatchers.IO) {
            try {
                val sources =
                    File(paths.filesDir.toString(), "trickplay/$itemId").listFiles()
                        ?: return@withContext null
                val file = sources.firstOrNull()?.let { File(it, index.toString()) }
                if (file != null && file.exists() && file.length() >= 128L) {
                    file.readBytes()
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }

    override suspend fun postCapabilities(extraCommands: Collection<FindroidRemoteCommand>) {}

    override suspend fun postPlaybackStart(
        itemId: Uuid,
        positionTicks: Long?,
        playMethod: FindroidPlayMethod,
        mediaSourceId: String?,
        playSessionId: String?,
    ) {}

    override suspend fun postPlaybackStop(
        itemId: Uuid,
        positionTicks: Long,
        playedPercentage: Int,
        mediaSourceId: String?,
        playSessionId: String?,
    ) {
        withContext(ioDispatcher) {
            val userId = jellyfinApi.userId ?: return@withContext
            when {
                playedPercentage < 10 -> {
                    database.setPlaybackPositionTicks(itemId, userId, 0)
                    database.setPlayed(userId, itemId, false)
                }
                playedPercentage > 90 -> {
                    database.setPlaybackPositionTicks(itemId, userId, 0)
                    database.setPlayed(userId, itemId, true)
                }
                else -> {
                    database.setPlaybackPositionTicks(itemId, userId, positionTicks)
                    database.setPlayed(userId, itemId, false)
                }
            }
            database.setUserDataToBeSynced(userId, itemId, true)
        }
    }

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
    ) {
        withContext(ioDispatcher) {
            val userId = jellyfinApi.userId ?: return@withContext
            database.setPlaybackPositionTicks(itemId, userId, positionTicks)
            database.setUserDataToBeSynced(userId, itemId, true)
        }
    }

    override suspend fun markAsFavorite(itemId: Uuid) {
        withContext(ioDispatcher) {
            val userId = jellyfinApi.userId ?: return@withContext
            database.setFavorite(userId, itemId, true)
            database.setUserDataToBeSynced(userId, itemId, true)
        }
    }

    override suspend fun unmarkAsFavorite(itemId: Uuid) {
        withContext(ioDispatcher) {
            val userId = jellyfinApi.userId ?: return@withContext
            database.setFavorite(userId, itemId, false)
            database.setUserDataToBeSynced(userId, itemId, true)
        }
    }

    override suspend fun markAsPlayed(itemId: Uuid) {
        withContext(ioDispatcher) {
            val userId = jellyfinApi.userId ?: return@withContext
            database.setPlayed(userId, itemId, true)
            database.setPlaybackPositionTicks(itemId, userId, 0)
            database.setUserDataToBeSynced(userId, itemId, true)
        }
    }

    override suspend fun markAsUnplayed(itemId: Uuid) {
        withContext(ioDispatcher) {
            val userId = jellyfinApi.userId ?: return@withContext
            database.setPlayed(userId, itemId, false)
            database.setUserDataToBeSynced(userId, itemId, true)
        }
    }

    override fun getBaseUrl(): String {
        return jellyfinApi.api.baseUrl.orEmpty()
    }

    override fun getDeviceName(): String {
        return appPreferences.getValue(appPreferences.customDeviceName)
    }

    override suspend fun updateDeviceName(name: String) {}

    override suspend fun getUserConfiguration(): FindroidUserConfiguration? {
        return null
    }

    override suspend fun getDownloads(): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<FindroidItem>()
            val serverId = appPreferences.getValue(appPreferences.currentServer)
            val userId = jellyfinApi.userId
            if (serverId != null && userId != null) {
                items.addAll(
                    database.getDownloadedMoviesByServerAndUser(serverId, userId).map {
                        it.toFindroidMovie(database, userId)
                    },
                )
                items.addAll(
                    database.getDownloadedShowsByServerAndUser(serverId, userId).map {
                        it.toFindroidShow(database, userId)
                    },
                )
            }
            items
        }

    override fun getUserId(): Uuid {
        return jellyfinApi.userId!!
    }

    override suspend fun getCurrentServer(): Server? {
        return appPreferences.getValue(appPreferences.currentServer)?.let { id ->
            database.getServer(id)
        }
    }

    override suspend fun refreshUser(userId: Uuid): String? {
        return null
    }

    override suspend fun setCurrentUser(userId: Uuid) {
        val server = getCurrentServer() ?: return
        val user = database.getUser(userId) ?: return

        jellyfinApi.apply { this.userId = user.id }

        server.currentUserId = user.id
        database.updateServer(server)
    }

    override suspend fun canTranscode(): Boolean = false

    override suspend fun getActiveTranscodingInfo(
        playSessionId: String?,
    ): FindroidTranscodingInfo? = null
}
