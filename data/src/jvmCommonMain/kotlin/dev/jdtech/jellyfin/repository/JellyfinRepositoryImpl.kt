package dev.jdtech.jellyfin.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.database.ServerDatabaseDao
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
import dev.jdtech.jellyfin.models.JvmDeviceProfile
import dev.jdtech.jellyfin.models.PlaybackDeviceProfile
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.models.SortOrder
import dev.jdtech.jellyfin.models.toDomain
import dev.jdtech.jellyfin.models.toFindroidBoxSet
import dev.jdtech.jellyfin.models.toFindroidCollection
import dev.jdtech.jellyfin.models.toFindroidEpisode
import dev.jdtech.jellyfin.models.toFindroidItem
import dev.jdtech.jellyfin.models.toFindroidMovie
import dev.jdtech.jellyfin.models.toFindroidPart
import dev.jdtech.jellyfin.models.toFindroidPerson
import dev.jdtech.jellyfin.models.toFindroidSeason
import dev.jdtech.jellyfin.models.toFindroidSegment
import dev.jdtech.jellyfin.models.toFindroidShow
import dev.jdtech.jellyfin.models.toFindroidSource
import dev.jdtech.jellyfin.models.toFindroidUserView
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.models.toSdk
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.DeviceOptionsDto
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.api.SortOrder as ItemSortOrder
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import org.jellyfin.sdk.model.api.SubtitleProfile

class JellyfinRepositoryImpl(
    private val paths: PlatformPaths,
    private val jellyfinApi: JellyfinApi,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
) : JellyfinRepository {
    private var cachedSuggestions: List<FindroidItem>? = null
    private var cachedSuggestionsUserId: Uuid? = null
    private var cachedSuggestionsBaseUrl: String? = null
    private val boxSetIndexMutex = Mutex()
    @Volatile private var itemCollectionsUnsupportedBaseUrl: String? = null
    private var cachedBoxSetIndexKey: Pair<String?, Uuid?>? = null
    private var cachedBoxSetIndex: List<Pair<FindroidBoxSet, Set<Uuid>>> = emptyList()
    @Volatile private var configuredRemoteCommands: List<GeneralCommandType> = emptyList()

    override fun configureRemoteCapabilities(extraCommands: Collection<FindroidRemoteCommand>) {
        configuredRemoteCommands = extraCommands.mapNotNull { it.toSdk() }.distinct()
    }

    override suspend fun getAdditionalParts(itemId: Uuid): List<FindroidPart> =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.videoApi
                    .getAdditionalPart(itemId.toJavaUuid(), jellyfinApi.javaUserId!!)
                    .content
                    .items
                    .mapNotNull { it.toFindroidPart(this@JellyfinRepositoryImpl, database) }
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to load additional parts for $itemId", e)
                emptyList()
            }
        }

    override suspend fun getPublicSystemInfo(): FindroidPublicSystemInfo =
        withContext(Dispatchers.IO) {
            jellyfinApi.systemApi.getPublicSystemInfo().content.toDomain()
        }

    override suspend fun authorizeQuickConnect(code: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.authenticationApi
                    .authorizeQuickConnect(code, userId = jellyfinApi.javaUserId)
                    .content
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "Quick Connect authorization failed", e)
                false
            }
        }

    override suspend fun getUserViews(): List<FindroidUserView> =
        withContext(Dispatchers.IO) {
            jellyfinApi.userViewApi.getUserViews(jellyfinApi.javaUserId!!).content.items.map {
                it.toFindroidUserView()
            }
        }

    override suspend fun getEpisode(itemId: Uuid): FindroidEpisode =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId.toJavaUuid(), jellyfinApi.javaUserId!!)
                .content
                .toFindroidEpisode(this@JellyfinRepositoryImpl, database)!!
        }

    override suspend fun getMovie(itemId: Uuid): FindroidMovie =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId.toJavaUuid(), jellyfinApi.javaUserId!!)
                .content
                .toFindroidMovie(this@JellyfinRepositoryImpl, database)
        }

    override suspend fun getShow(itemId: Uuid): FindroidShow =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId.toJavaUuid(), jellyfinApi.javaUserId!!)
                .content
                .toFindroidShow(this@JellyfinRepositoryImpl)
        }

    override suspend fun getSeason(itemId: Uuid): FindroidSeason =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId.toJavaUuid(), jellyfinApi.javaUserId!!)
                .content
                .toFindroidSeason(this@JellyfinRepositoryImpl)
        }

    override suspend fun getLibraries(): List<FindroidCollection> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(jellyfinApi.javaUserId!!)
                .content
                .items
                .mapNotNull { it.toFindroidCollection(this@JellyfinRepositoryImpl) }
                .distinctBy { it.id }
        }

    override suspend fun getItemCollections(itemId: Uuid): List<FindroidBoxSet> =
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId ?: return@withContext emptyList()
            val javaUserId = userId.toJavaUuid()
            val baseUrl = jellyfinApi.api.baseUrl
            if (itemCollectionsUnsupportedBaseUrl != baseUrl) {
                try {
                    return@withContext jellyfinApi.libraryApi
                        .getItemCollections(itemId = itemId.toJavaUuid(), userId = javaUserId)
                        .content
                        .items
                        .map { it.toFindroidBoxSet(this@JellyfinRepositoryImpl) }
                        .distinctBy { it.id }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: InvalidStatusException) {
                    if (e.status == 404 || e.status == 405) {
                        itemCollectionsUnsupportedBaseUrl = baseUrl
                    } else {
                        Logger.w(TAG, "Failed to load collections for item $itemId", e)
                        return@withContext emptyList()
                    }
                } catch (e: Exception) {
                    Logger.w(TAG, "Failed to load collections for item $itemId", e)
                    return@withContext emptyList()
                }
            }

            // Fallback for Jellyfin <10.12 servers without /Items/{itemId}/Collections
            try {
                val index = boxSetIndexMutex.withLock {
                    val key = baseUrl to userId
                    if (cachedBoxSetIndexKey == key) {
                        cachedBoxSetIndex
                    } else {
                        val boxSets =
                            jellyfinApi.libraryApi
                                .getItems(
                                    userId = javaUserId,
                                    includeItemTypes = listOf(BaseItemKind.BOX_SET),
                                    recursive = true,
                                    limit = 100,
                                )
                                .content
                                .items
                                .map { it.toFindroidBoxSet(this@JellyfinRepositoryImpl) }
                                .distinctBy { it.id }

                        val semaphore = Semaphore(4)
                        val built = coroutineScope {
                            boxSets
                                .map { boxSet ->
                                    async {
                                        semaphore.withPermit {
                                            val childIds =
                                                try {
                                                    jellyfinApi.libraryApi
                                                        .getItems(
                                                            userId = javaUserId,
                                                            parentId = boxSet.id.toJavaUuid(),
                                                            enableImages = false,
                                                            enableUserData = false,
                                                        )
                                                        .content
                                                        .items
                                                        .mapTo(mutableSetOf()) {
                                                            it.id.toKotlinUuid()
                                                        }
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    Logger.d(
                                                        TAG,
                                                        "Failed to load items for boxSet=${boxSet.id}: ${e.message ?: e::class.simpleName}",
                                                    )
                                                    emptySet()
                                                }
                                            boxSet to childIds
                                        }
                                    }
                                }
                                .awaitAll()
                        }
                        cachedBoxSetIndexKey = key
                        cachedBoxSetIndex = built
                        built
                    }
                }
                index.mapNotNull { (boxSet, childIds) ->
                    if (itemId in childIds) boxSet else null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "Fallback collection lookup failed for item $itemId", e)
                emptyList()
            }
        }

    override suspend fun getItem(itemId: Uuid): FindroidItem? =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId = itemId.toJavaUuid(), userId = jellyfinApi.javaUserId!!)
                .content
                .toFindroidItem(this@JellyfinRepositoryImpl)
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
    ): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    jellyfinApi.javaUserId!!,
                    parentId = parentId?.toJavaUuid(),
                    includeItemTypes = includeTypes?.map { it.toSdk() },
                    recursive = recursive,
                    sortBy = listOf(ItemSortBy.fromName(sortBy.sortString)),
                    sortOrder = listOf(ItemSortOrder.fromName(sortOrder.sortString)),
                    filters = filters?.map { it.toSdk() },
                    startIndex = startIndex,
                    limit = limit,
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
                .distinctBy { it.id }
        }

    override suspend fun getItemsPaging(
        parentId: Uuid?,
        includeTypes: List<FindroidItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        filters: List<FindroidItemFilter>?,
    ): Flow<PagingData<FindroidItem>> {
        return Pager(
                config = PagingConfig(pageSize = 10, enablePlaceholders = false),
                pagingSourceFactory = {
                    ItemsPagingSource(
                        this,
                        parentId,
                        includeTypes,
                        recursive,
                        sortBy,
                        sortOrder,
                        filters,
                    )
                },
            )
            .flow
    }

    override suspend fun getPerson(personId: Uuid): FindroidPerson =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(personId.toJavaUuid(), jellyfinApi.javaUserId!!)
                .content
                .toFindroidPerson(this@JellyfinRepositoryImpl)
        }

    override suspend fun getPersonItems(
        personIds: List<Uuid>,
        includeTypes: List<FindroidItemKind>?,
        recursive: Boolean,
    ): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    jellyfinApi.javaUserId!!,
                    personIds = personIds.map { it.toJavaUuid() },
                    includeItemTypes = includeTypes?.map { it.toSdk() },
                    recursive = recursive,
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
                .distinctBy { it.id }
        }

    override suspend fun getFavoriteItems(): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    jellyfinApi.javaUserId!!,
                    filters = listOf(org.jellyfin.sdk.model.api.ItemFilter.IS_FAVORITE),
                    includeItemTypes =
                        listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE),
                    recursive = true,
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
                .distinctBy { it.id }
        }

    override suspend fun getSearchItems(query: String): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    jellyfinApi.javaUserId!!,
                    searchTerm = query,
                    includeItemTypes =
                        listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE),
                    isMissing = false,
                    recursive = true,
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
                .filter { (it as? FindroidEpisode)?.missing != true }
                .distinctBy { it.id }
        }

    override suspend fun getSearchSuggestions(): List<String> =
        withContext(Dispatchers.IO) {
            try {
                val userId = jellyfinApi.javaUserId ?: return@withContext emptyList()
                val hintsResponse = runCatching {
                    jellyfinApi.searchApi.getSearchHints(
                        userId = userId,
                        searchTerm = "",
                        limit = 20,
                    )
                }
                    .onFailure {
                        Logger.d(
                            TAG,
                            "Failed to load search hints for suggestions: ${it.message ?: it::class.simpleName}",
                        )
                    }
                    .getOrNull()
                val hintNames =
                    hintsResponse
                        ?.content
                        ?.searchHints
                        ?.map { it.name }
                        ?.filter { it.isNotBlank() }
                        ?.distinct()
                        .orEmpty()

                if (hintNames.isNotEmpty()) {
                    return@withContext hintNames
                }

                val libraryItemsResponse = runCatching {
                    jellyfinApi.libraryApi.getItems(
                        userId = userId,
                        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                        limit = 20,
                        sortBy = listOf(ItemSortBy.RANDOM),
                        recursive = true,
                    )
                }
                    .onFailure {
                        Logger.d(
                            TAG,
                            "Failed to load fallback library search suggestions: ${it.message ?: it::class.simpleName}",
                        )
                    }
                    .getOrNull()

                libraryItemsResponse
                    ?.content
                    ?.items
                    ?.mapNotNull { it.name }
                    ?.filter { it.isNotBlank() }
                    ?.distinct()
                    .orEmpty()
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to load search suggestions", e)
                emptyList()
            }
        }

    override suspend fun getAvailableContentTypes(): List<FindroidItemKind> =
        listOf(FindroidItemKind.MOVIE, FindroidItemKind.SERIES, FindroidItemKind.EPISODE)

    override suspend fun getAvailableVideoQualities(): List<String> =
        listOf("SD", "HD", "4K", "3D", "DVD", "BLU_RAY", "ISO")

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

    private fun getEffectiveTypes(includeItemTypes: List<FindroidItemKind>?): List<BaseItemKind> =
        includeItemTypes?.ifEmpty { null }?.map { it.toSdk() }
            ?: listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE)

    override suspend fun getGenres(includeItemTypes: List<FindroidItemKind>?): List<String> =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.genreApi
                    .getGenres(
                        userId = jellyfinApi.javaUserId,
                        includeItemTypes = getEffectiveTypes(includeItemTypes),
                    )
                    .content
                    .items
                    .mapNotNull { it.name }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
            } catch (_: Exception) {
                emptyList()
            }
        }

    override suspend fun getTags(includeItemTypes: List<FindroidItemKind>?): List<String> =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.filterApi
                    .getQueryFilters(
                        userId = jellyfinApi.javaUserId,
                        includeItemTypes = getEffectiveTypes(includeItemTypes),
                    )
                    .content
                    .tags
                    .orEmpty()
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
            } catch (_: Exception) {
                emptyList()
            }
        }

    override suspend fun getStudios(includeItemTypes: List<FindroidItemKind>?): List<String> =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.studioApi
                    .getStudios(
                        userId = jellyfinApi.javaUserId,
                        includeItemTypes = getEffectiveTypes(includeItemTypes),
                    )
                    .content
                    .items
                    .mapNotNull { it.name }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
            } catch (_: Exception) {
                emptyList()
            }
        }

    override suspend fun getOfficialRatings(
        includeItemTypes: List<FindroidItemKind>?,
    ): List<String> =
        withContext(Dispatchers.IO) {
            try {
                val legacyRatings: List<String> = runCatching {
                    jellyfinApi.filterApi
                        .getQueryFiltersLegacy(userId = jellyfinApi.javaUserId)
                        .content
                        .officialRatings
                        .orEmpty()
                }
                    .getOrDefault(emptyList())

                val legacyNoUserRatings: List<String> = runCatching {
                    jellyfinApi.filterApi.getQueryFiltersLegacy().content.officialRatings.orEmpty()
                }
                    .getOrDefault(emptyList())

                val itemRatings: List<String> = runCatching {
                    jellyfinApi.libraryApi
                        .getItems(
                            userId = jellyfinApi.javaUserId!!,
                            includeItemTypes = getEffectiveTypes(includeItemTypes),
                            recursive = true,
                            limit = 500,
                        )
                        .content
                        .items
                        .mapNotNull { it.officialRating }
                        .filter { it.isNotBlank() }
                }
                    .getOrDefault(emptyList())

                val result =
                    (legacyRatings + legacyNoUserRatings + itemRatings)
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()

                if (result.isNotEmpty()) {
                    result
                } else {
                    DEFAULT_RATINGS
                }
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to load official ratings", e)
                DEFAULT_RATINGS
            }
        }

    override suspend fun getYears(includeItemTypes: List<FindroidItemKind>?): List<Int> =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.yearApi
                    .getYears(
                        userId = jellyfinApi.javaUserId,
                        includeItemTypes = getEffectiveTypes(includeItemTypes),
                    )
                    .content
                    .items
                    .mapNotNull { it.name?.toIntOrNull() ?: it.productionYear }
                    .distinct()
                    .sortedDescending()
            } catch (_: Exception) {
                emptyList()
            }
        }

    override suspend fun getAudioLanguages(
        includeItemTypes: List<FindroidItemKind>?,
    ): List<String> =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.filterApi
                    .getQueryFilters(
                        userId = jellyfinApi.javaUserId,
                        includeItemTypes = getEffectiveTypes(includeItemTypes),
                    )
                    .content
                    .audioLanguages
                    .orEmpty()
                    .mapNotNull { item ->
                        val code = item.value?.takeIf { it.isNotBlank() } ?: item.name
                        code?.takeIf { it.isNotBlank() }
                    }
                    .distinct()
                    .sorted()
            } catch (_: Exception) {
                emptyList()
            }
        }

    override suspend fun getSubtitleLanguages(
        includeItemTypes: List<FindroidItemKind>?,
    ): List<String> =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.filterApi
                    .getQueryFilters(
                        userId = jellyfinApi.javaUserId,
                        includeItemTypes = getEffectiveTypes(includeItemTypes),
                    )
                    .content
                    .subtitleLanguages
                    .orEmpty()
                    .mapNotNull { item ->
                        val code = item.value?.takeIf { it.isNotBlank() } ?: item.name
                        code?.takeIf { it.isNotBlank() }
                    }
                    .distinct()
                    .sorted()
            } catch (_: Exception) {
                emptyList()
            }
        }

    private fun expandLanguageAliases(languages: List<String>?): List<String>? =
        languages
            ?.flatMap { lang ->
                when (lang.lowercase()) {
                    "english",
                    "eng",
                    "en" -> listOf("English", "eng", "en")
                    "spanish",
                    "spa",
                    "es" -> listOf("Spanish", "spa", "es")
                    "french",
                    "fre",
                    "fra",
                    "fr" -> listOf("French", "fre", "fra", "fr")
                    "german",
                    "ger",
                    "deu",
                    "de" -> listOf("German", "ger", "deu", "de")
                    "japanese",
                    "jpn",
                    "ja" -> listOf("Japanese", "jpn", "ja")
                    "italian",
                    "ita",
                    "it" -> listOf("Italian", "ita", "it")
                    "chinese",
                    "chi",
                    "zho",
                    "zh" -> listOf("Chinese", "chi", "zho", "zh")
                    "korean",
                    "kor",
                    "ko" -> listOf("Korean", "kor", "ko")
                    "russian",
                    "rus",
                    "ru" -> listOf("Russian", "rus", "ru")
                    "portuguese",
                    "por",
                    "pt" -> listOf("Portuguese", "por", "pt")
                    else -> listOf(lang)
                }
            }
            ?.distinct()
            ?.ifEmpty { null }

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
        withContext(Dispatchers.IO) {
            try {
                val processedOfficialRatings =
                    officialRatings
                        ?.flatMap { rating ->
                            if (rating.contains("-")) {
                                listOf(rating, rating.substringAfter("-"))
                            } else {
                                listOf(rating)
                            }
                        }
                        ?.distinct()
                        ?.ifEmpty { null }

                jellyfinApi.libraryApi
                    .getItems(
                        userId = jellyfinApi.javaUserId!!,
                        searchTerm = query.ifBlank { null },
                        includeItemTypes =
                            includeItemTypes?.map { it.toSdk() }
                                ?: listOf(
                                    BaseItemKind.MOVIE,
                                    BaseItemKind.SERIES,
                                    BaseItemKind.EPISODE,
                                ),
                        seriesStatus = seriesStatuses?.map { it.toSdk() }?.ifEmpty { null },
                        genres = genres?.ifEmpty { null },
                        tags = tags?.ifEmpty { null },
                        officialRatings = processedOfficialRatings,
                        years = years?.ifEmpty { null },
                        studios = studios?.ifEmpty { null },
                        audioLanguages = expandLanguageAliases(audioLanguages),
                        subtitleLanguages = expandLanguageAliases(subtitleLanguages),
                        filters = filters?.map { it.toSdk() }?.ifEmpty { null },
                        is3d = is3D,
                        hasSubtitles = hasSubtitles,
                        is4k = is4K,
                        isHd = isHD,
                        videoTypes = videoTypes?.map { it.toSdk() }?.ifEmpty { null },
                        hasTrailer = hasTrailer,
                        hasSpecialFeature = hasSpecialFeatures,
                        hasThemeSong = hasThemeSong,
                        hasThemeVideo = hasThemeVideo,
                        minCommunityRating = minCommunityRating,
                        isMissing = false,
                        recursive = true,
                        startIndex = startIndex,
                        limit = limit,
                    )
                    .content
                    .items
                    .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
                    .filter { (it as? FindroidEpisode)?.missing != true }
                    .distinctBy { it.id }
            } catch (e: Exception) {
                Logger.e(TAG, "Failed filtered search", e)
                emptyList()
            }
        }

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
    ): Flow<PagingData<FindroidItem>> {
        return Pager(
                config = PagingConfig(pageSize = 20, enablePlaceholders = false),
                pagingSourceFactory = {
                    SearchItemsPagingSource(
                        jellyfinRepository = this,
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
                },
            )
            .flow
    }

    override suspend fun getRandomItem(): FindroidItem? =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.libraryApi
                    .getItems(
                        jellyfinApi.javaUserId!!,
                        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                        sortBy = listOf(ItemSortBy.RANDOM),
                        limit = 1,
                        recursive = true,
                    )
                    .content
                    .items
                    .firstOrNull()
                    ?.toFindroidItem(this@JellyfinRepositoryImpl, database)
            } catch (_: Exception) {
                null
            }
        }

    override suspend fun getSuggestions(forceRefresh: Boolean): List<FindroidItem> {
        val currentUserId = jellyfinApi.userId
        val currentBaseUrl = jellyfinApi.api.baseUrl
        if (
            !forceRefresh &&
                cachedSuggestions != null &&
                cachedSuggestionsUserId == currentUserId &&
                cachedSuggestionsBaseUrl == currentBaseUrl
        ) {
            return cachedSuggestions!!
        }

        return withContext(Dispatchers.IO) {
            val javaUserId = currentUserId!!.toJavaUuid()
            val rawSuggestions =
                jellyfinApi.suggestionApi
                    .getSuggestions(
                        javaUserId,
                        limit = 6,
                        type = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                    )
                    .content
                    .items
                    .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
                    .distinctBy { it.id }

            // Some Jellyfin server versions omit ProviderIds from /Items/Suggestions; enrich in
            // one batch call only when every movie/show suggestion lacks providerIds.
            val movieOrShowSuggestions = rawSuggestions.filter {
                it is FindroidMovie || it is FindroidShow
            }
            val needsProviderEnrichment =
                movieOrShowSuggestions.isNotEmpty() &&
                    movieOrShowSuggestions.all { item ->
                        when (item) {
                            is FindroidMovie -> item.providerIds.isEmpty()
                            is FindroidShow -> item.providerIds.isEmpty()
                            else -> true
                        }
                    }

            val suggestions =
                if (needsProviderEnrichment) {
                    val enrichedById = runCatching {
                        jellyfinApi.libraryApi
                            .getItems(
                                userId = javaUserId,
                                ids = rawSuggestions.map { it.id.toJavaUuid() },
                                fields =
                                    listOf(
                                        ItemFields.OVERVIEW,
                                        ItemFields.GENRES,
                                        ItemFields.PROVIDER_IDS,
                                    ),
                            )
                            .content
                            .items
                            .mapNotNull {
                                it.toFindroidItem(this@JellyfinRepositoryImpl, database)
                            }
                            .associateBy { it.id }
                    }
                        .getOrElse { emptyMap() }
                    rawSuggestions.map { enrichedById[it.id] ?: it }
                } else {
                    rawSuggestions
                }

            if (suggestions.isNotEmpty()) {
                cachedSuggestions = suggestions
                cachedSuggestionsUserId = currentUserId
                cachedSuggestionsBaseUrl = currentBaseUrl
            }
            suggestions
        }
    }

    override suspend fun getResumeItems(): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getResumeItems(
                    jellyfinApi.javaUserId!!,
                    limit = 12,
                    includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                    fields = listOf(ItemFields.OVERVIEW, ItemFields.GENRES),
                )
                .content
                .items
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
                .distinctBy { it.id }
        }

    override suspend fun getLatestMedia(parentId: Uuid): List<FindroidItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getLatestMedia(
                    jellyfinApi.javaUserId!!,
                    parentId = parentId.toJavaUuid(),
                    fields = listOf(ItemFields.OVERVIEW, ItemFields.GENRES),
                    limit = 16,
                )
                .content
                .mapNotNull { it.toFindroidItem(this@JellyfinRepositoryImpl, database) }
                .distinctBy { it.id }
        }

    override suspend fun getSeasons(seriesId: Uuid, offline: Boolean): List<FindroidSeason> =
        withContext(Dispatchers.IO) {
            if (!offline) {
                jellyfinApi.showApi
                    .getSeasons(seriesId.toJavaUuid(), jellyfinApi.javaUserId!!)
                    .content
                    .items
                    .map { it.toFindroidSeason(this@JellyfinRepositoryImpl) }
                    .distinctBy { it.id }
            } else {
                database
                    .getSeasonsByShowId(seriesId)
                    .map { it.toFindroidSeason(database, jellyfinApi.userId!!) }
                    .distinctBy { it.id }
            }
        }

    override suspend fun getNextUp(seriesId: Uuid?): List<FindroidEpisode> =
        withContext(Dispatchers.IO) {
            jellyfinApi.showApi
                .getNextUp(
                    jellyfinApi.javaUserId!!,
                    limit = 24,
                    seriesId = seriesId?.toJavaUuid(),
                    enableResumable = false,
                    fields = listOf(ItemFields.OVERVIEW),
                )
                .content
                .items
                .mapNotNull { it.toFindroidEpisode(this@JellyfinRepositoryImpl) }
                .distinctBy { it.id }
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
            if (!offline) {
                jellyfinApi.showApi
                    .getEpisodes(
                        seriesId.toJavaUuid(),
                        jellyfinApi.javaUserId!!,
                        seasonId = seasonId.toJavaUuid(),
                        fields = fields?.map { it.toSdk() },
                        startItemId = startItemId?.toJavaUuid(),
                        limit = limit,
                    )
                    .content
                    .items
                    .mapNotNull { it.toFindroidEpisode(this@JellyfinRepositoryImpl, database) }
                    .distinctBy { it.id }
            } else {
                database
                    .getEpisodesBySeasonId(seasonId)
                    .map { it.toFindroidEpisode(database, jellyfinApi.userId!!) }
                    .distinctBy { it.id }
            }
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
            val effectiveMaxBitrate = maxStreamingBitrate ?: 120_000_000
            val effectiveProfile =
                (deviceProfile as? JvmDeviceProfile)?.sdkProfile
                    ?: DeviceProfile(
                        name = "Findroid Player",
                        maxStaticBitrate = 1_000_000_000,
                        maxStreamingBitrate = effectiveMaxBitrate,
                        codecProfiles = emptyList(),
                        containerProfiles = emptyList(),
                        directPlayProfiles = emptyList(),
                        transcodingProfiles = emptyList(),
                        subtitleProfiles =
                            listOf(
                                SubtitleProfile("srt", SubtitleDeliveryMethod.EXTERNAL),
                                SubtitleProfile("ass", SubtitleDeliveryMethod.EXTERNAL),
                                SubtitleProfile("vtt", SubtitleDeliveryMethod.EXTERNAL),
                            ),
                    )
            val sources = mutableListOf<FindroidSource>()
            try {
                val playbackInfo =
                    jellyfinApi.mediaInfoApi
                        .getPostedPlaybackInfo(
                            itemId.toJavaUuid(),
                            PlaybackInfoDto(
                                userId = jellyfinApi.javaUserId!!,
                                mediaSourceId = mediaSourceId,
                                deviceProfile = effectiveProfile,
                                maxStreamingBitrate = effectiveMaxBitrate,
                                audioStreamIndex = audioStreamIndex,
                                subtitleStreamIndex = subtitleStreamIndex,
                                enableDirectPlay = enableDirectPlay,
                                enableDirectStream = true,
                                enableTranscoding = true,
                                allowAudioStreamCopy = true,
                                allowVideoStreamCopy = true,
                            ),
                        )
                        .content
                val playSessionId = playbackInfo.playSessionId
                sources.addAll(
                    playbackInfo.mediaSources.map {
                        it.toFindroidSource(
                            this@JellyfinRepositoryImpl,
                            itemId,
                            includePath,
                            playSessionId = playSessionId,
                        )
                    },
                )
            } catch (e: Exception) {
                Logger.e(TAG, "Error fetching posted playback info", e)
            }
            val currentUserId = jellyfinApi.userId
            if (currentUserId != null && database.isItemDownloadedForUser(currentUserId, itemId)) {
                sources.addAll(database.getSources(itemId).map { it.toFindroidSource(database) })
            }
            sources
        }

    override suspend fun getStreamUrl(itemId: Uuid, mediaSourceId: String): String =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.videoApi.getVideoStreamUrl(
                    itemId.toJavaUuid(),
                    static = true,
                    mediaSourceId = mediaSourceId,
                )
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to get stream URL for $itemId", e)
                ""
            }
        }

    override suspend fun getSegments(itemId: Uuid): List<FindroidSegment> =
        withContext(Dispatchers.IO) {
            val databaseSegments = database.getSegments(itemId).map { it.toFindroidSegment() }

            if (databaseSegments.isNotEmpty()) {
                return@withContext databaseSegments
            }

            try {
                val apiSegments =
                    jellyfinApi.mediaSegmentApi
                        .getItemSegments(itemId.toJavaUuid())
                        .content
                        .items
                        .map { it.toFindroidSegment() }

                Logger.d(TAG, "Segments count: ${apiSegments.size}")

                return@withContext apiSegments
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to load segments for $itemId", e)
                return@withContext emptyList()
            }
        }

    override suspend fun getTrickplayData(itemId: Uuid, width: Int, index: Int): ByteArray? =
        withContext(Dispatchers.IO) {
            try {
                try {
                    val sources = File(paths.filesDir.toString(), "trickplay/$itemId").listFiles()
                    val file = sources?.firstOrNull()?.let { File(it, index.toString()) }
                    if (file != null && file.exists() && file.length() >= 128L) {
                        val bytes = file.readBytes()
                        if (bytes.isNotEmpty()) {
                            return@withContext bytes
                        }
                    }
                } catch (_: Exception) {}

                return@withContext jellyfinApi.trickPlayApi
                    .getTrickplayTileImage(itemId.toJavaUuid(), width, index)
                    .content
            } catch (_: Exception) {
                return@withContext null
            }
        }

    override suspend fun postCapabilities(extraCommands: Collection<FindroidRemoteCommand>) {
        Logger.d(TAG, "Sending capabilities")
        withContext(Dispatchers.IO) {
            val customName = appPreferences.getValue(appPreferences.customDeviceName)
            if (customName.isNotBlank()) {
                try {
                    updateDeviceName(customName)
                } catch (e: Exception) {
                    Logger.w(TAG, "Could not sync custom device name on capabilities post", e)
                }
            }
            val baseCommands =
                listOf(
                    GeneralCommandType.VOLUME_UP,
                    GeneralCommandType.VOLUME_DOWN,
                    GeneralCommandType.TOGGLE_MUTE,
                    GeneralCommandType.SET_AUDIO_STREAM_INDEX,
                    GeneralCommandType.SET_SUBTITLE_STREAM_INDEX,
                    GeneralCommandType.MUTE,
                    GeneralCommandType.UNMUTE,
                    GeneralCommandType.SET_VOLUME,
                    GeneralCommandType.DISPLAY_MESSAGE,
                    GeneralCommandType.PLAY,
                    GeneralCommandType.PLAY_STATE,
                    GeneralCommandType.PLAY_NEXT,
                    GeneralCommandType.PLAY_MEDIA_SOURCE,
                )
            val mergedCommands =
                (baseCommands + configuredRemoteCommands + extraCommands.mapNotNull { it.toSdk() })
                    .distinct()
            jellyfinApi.sessionApi.postCapabilities(
                playableMediaTypes = listOf(MediaType.VIDEO),
                supportedCommands = mergedCommands,
                supportsMediaControl = true,
                supportsPersistentIdentifier = true,
            )
        }
    }

    override suspend fun postPlaybackStart(
        itemId: Uuid,
        positionTicks: Long?,
        playMethod: FindroidPlayMethod,
        mediaSourceId: String?,
        playSessionId: String?,
    ) {
        Logger.d(TAG, "Sending start $itemId, position: $positionTicks")
        withContext(Dispatchers.IO) {
            jellyfinApi.sessionApi.reportPlaybackStart(
                PlaybackStartInfo(
                    itemId = itemId.toJavaUuid(),
                    canSeek = true,
                    isPaused = false,
                    isMuted = false,
                    positionTicks = positionTicks,
                    playMethod = playMethod.toSdk(),
                    repeatMode = RepeatMode.REPEAT_NONE,
                    playbackOrder = PlaybackOrder.DEFAULT,
                    mediaSourceId = mediaSourceId,
                    playSessionId = playSessionId,
                ),
            )
        }
    }

    override suspend fun postPlaybackStop(
        itemId: Uuid,
        positionTicks: Long,
        playedPercentage: Int,
        mediaSourceId: String?,
        playSessionId: String?,
    ) {
        Logger.d(TAG, "Sending stop $itemId, position: $positionTicks")
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId!!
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
            try {
                jellyfinApi.sessionApi.reportPlaybackStopped(
                    PlaybackStopInfo(
                        itemId = itemId.toJavaUuid(),
                        positionTicks = positionTicks,
                        failed = false,
                        mediaSourceId = mediaSourceId,
                        playSessionId = playSessionId,
                    ),
                )
            } catch (_: Exception) {
                database.setUserDataToBeSynced(userId, itemId, true)
            }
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
        Logger.d(TAG, "Posting progress of $itemId, position: $positionTicks")
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId!!
            database.setPlaybackPositionTicks(itemId, userId, positionTicks)
            try {
                jellyfinApi.sessionApi.reportPlaybackProgress(
                    PlaybackProgressInfo(
                        itemId = itemId.toJavaUuid(),
                        canSeek = true,
                        isPaused = isPaused,
                        isMuted = isMuted,
                        volumeLevel = volumeLevel,
                        audioStreamIndex = audioStreamIndex,
                        subtitleStreamIndex = subtitleStreamIndex,
                        playMethod = playMethod.toSdk(),
                        repeatMode = RepeatMode.REPEAT_NONE,
                        playbackOrder = PlaybackOrder.DEFAULT,
                        positionTicks = positionTicks,
                        mediaSourceId = mediaSourceId,
                        playSessionId = playSessionId,
                    ),
                )
            } catch (_: Exception) {
                database.setUserDataToBeSynced(userId, itemId, true)
            }
        }
    }

    override suspend fun markAsFavorite(itemId: Uuid) {
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId!!
            database.setFavorite(userId, itemId, true)
            try {
                jellyfinApi.userDataApi.markFavoriteItem(itemId.toJavaUuid())
            } catch (_: Exception) {
                database.setUserDataToBeSynced(userId, itemId, true)
            }
        }
    }

    override suspend fun unmarkAsFavorite(itemId: Uuid) {
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId!!
            database.setFavorite(userId, itemId, false)
            try {
                jellyfinApi.userDataApi.unmarkFavoriteItem(itemId.toJavaUuid())
            } catch (_: Exception) {
                database.setUserDataToBeSynced(userId, itemId, true)
            }
        }
    }

    override suspend fun markAsPlayed(itemId: Uuid) {
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId!!
            database.setPlayed(userId, itemId, true)
            try {
                jellyfinApi.userDataApi.markPlayedItem(itemId.toJavaUuid())
            } catch (_: Exception) {
                database.setUserDataToBeSynced(userId, itemId, true)
            }
        }
    }

    override suspend fun markAsUnplayed(itemId: Uuid) {
        withContext(Dispatchers.IO) {
            val userId = jellyfinApi.userId!!
            database.setPlayed(userId, itemId, false)
            try {
                jellyfinApi.userDataApi.markUnplayedItem(itemId.toJavaUuid())
            } catch (_: Exception) {
                database.setUserDataToBeSynced(userId, itemId, true)
            }
        }
    }

    override fun getBaseUrl() = jellyfinApi.api.baseUrl.orEmpty()

    override fun getDeviceName(): String {
        val customName = appPreferences.getValue(appPreferences.customDeviceName)
        if (customName.isNotBlank()) return customName
        return jellyfinApi.jellyfin.deviceInfo?.name.orEmpty()
    }

    override suspend fun updateDeviceName(name: String) {
        withContext(Dispatchers.IO) {
            jellyfinApi.jellyfin.deviceInfo?.id?.let { id ->
                jellyfinApi.deviceApi.updateDeviceOptions(
                    id,
                    DeviceOptionsDto(0, deviceId = id, customName = name),
                )
            }
        }
    }

    override suspend fun getUserConfiguration(): FindroidUserConfiguration =
        withContext(Dispatchers.IO) {
            jellyfinApi.userApi.getCurrentUser().content.configuration!!.toDomain()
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
        return withContext(Dispatchers.IO) {
            try {
                val userDto = jellyfinApi.userApi.getUserById(userId.toJavaUuid()).content
                val existingUser = database.getUser(userId) ?: return@withContext null

                val updatedUser =
                    existingUser.copy(
                        name = userDto.name ?: existingUser.name,
                        primaryImageTag = userDto.primaryImageTag,
                    )
                database.insertUser(updatedUser)
                userDto.primaryImageTag
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to refresh user $userId", e)
                null
            }
        }
    }

    override suspend fun setCurrentUser(userId: Uuid) {
        val server = getCurrentServer() ?: return
        val user = database.getUser(userId) ?: return
        val isSwitchingUser = jellyfinApi.userId != null && jellyfinApi.userId != user.id

        if (isSwitchingUser) {
            jellyfinApi.runBeforeSessionSwitch()
        }

        jellyfinApi.apply {
            api.update(accessToken = user.accessToken)
            this.userId = user.id
        }

        cachedSuggestions = null
        cachedSuggestionsUserId = null
        cachedSuggestionsBaseUrl = null

        server.currentUserId = user.id
        database.updateServer(server)

        if (isSwitchingUser) {
            jellyfinApi.notifySessionChanged()
        }
    }

    override suspend fun canTranscode(): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val policy = jellyfinApi.userApi.getCurrentUser().content.policy
                (policy?.enableSyncTranscoding != false) &&
                    (policy?.enableVideoPlaybackTranscoding != false)
            } catch (_: Exception) {
                true
            }
        }

    override suspend fun getActiveTranscodingInfo(
        playSessionId: String?,
    ): FindroidTranscodingInfo? =
        withContext(Dispatchers.IO) {
            try {
                val sessions =
                    jellyfinApi.sessionApi
                        .getSessions(deviceId = jellyfinApi.jellyfin.deviceInfo?.id)
                        .content
                (sessions.firstOrNull { it.id == playSessionId }?.transcodingInfo
                        ?: sessions.firstOrNull { it.transcodingInfo != null }?.transcodingInfo)
                    ?.toDomain()
            } catch (e: Exception) {
                Logger.e(TAG, "Error fetching active transcoding info", e)
                null
            }
        }

    private companion object {
        const val TAG = "JellyfinRepositoryImpl"
        val DEFAULT_RATINGS =
            listOf(
                "G",
                "PG",
                "PG-13",
                "R",
                "NC-17",
                "TV-Y",
                "TV-Y7",
                "TV-G",
                "TV-PG",
                "TV-14",
                "TV-MA",
            )
    }
}
