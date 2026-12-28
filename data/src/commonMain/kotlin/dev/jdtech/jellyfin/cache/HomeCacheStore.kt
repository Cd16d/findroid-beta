package dev.jdtech.jellyfin.cache

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.FindroidBoxSet
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidFolder
import dev.jdtech.jellyfin.models.FindroidImage
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.PlatformFileOps
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class HomeCacheSnapshot(
    val cacheVersion: Int = 1,
    val serverId: String,
    val serverName: String,
    val userId: String,
    val userName: String,
    val userPrimaryImageTag: String? = null,
    val currentSuggestions: List<CachedHomeItem> = emptyList(),
    val bufferedSuggestions: List<CachedHomeItem> = emptyList(),
    val resumeItems: List<CachedHomeItem> = emptyList(),
    val nextUpItems: List<CachedHomeItem> = emptyList(),
    val views: List<CachedHomeView> = emptyList(),
    val updatedAtMs: Long = 0L,
)

private const val CURRENT_CACHE_VERSION = 3

@Serializable
data class CachedHomeView(
    val id: String,
    val name: String,
    val type: String,
    val items: List<CachedHomeItem> = emptyList(),
)

@Serializable data class CachedFindroidImage(val uri: String? = null, val blurHash: String? = null)

@Serializable
data class CachedFindroidImages(
    val primary: CachedFindroidImage? = null,
    val backdrop: CachedFindroidImage? = null,
    val logo: CachedFindroidImage? = null,
    val showPrimary: CachedFindroidImage? = null,
    val showBackdrop: CachedFindroidImage? = null,
    val showLogo: CachedFindroidImage? = null,
)

@Serializable
data class CachedHomeItem(
    val kind: String,
    val id: String,
    val name: String,
    val originalTitle: String? = null,
    val overview: String = "",
    val played: Boolean = false,
    val favorite: Boolean = false,
    val canPlay: Boolean = true,
    val canDownload: Boolean = false,
    val runtimeTicks: Long = 0L,
    val playbackPositionTicks: Long = 0L,
    val unplayedItemCount: Int? = null,
    val premiereDate: String? = null,
    val productionYear: Int? = null,
    val endDate: String? = null,
    val genres: List<String> = emptyList(),
    val communityRating: Float? = null,
    val criticRating: Float? = null,
    val providerIds: Map<String, String> = emptyMap(),
    val officialRating: String? = null,
    val status: String = "Ended",
    val indexNumber: Int = 0,
    val indexNumberEnd: Int? = null,
    val parentIndexNumber: Int = 0,
    val seriesId: String? = null,
    val seriesName: String = "",
    val seasonId: String? = null,
    val seasonName: String? = null,
    val missing: Boolean = false,
    val images: CachedFindroidImages = CachedFindroidImages(),
)

/**
 * Persistent disk-backed SWR cache for the Home screen with double-buffered Suggestions rotation
 * across app sessions.
 */
class HomeCacheStore(
    private val paths: PlatformPaths,
    private val appPreferences: AppPreferences,
    private val database: ServerDatabaseDao,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val cacheDir: String by lazy {
        "${paths.noBackupFilesDir}/home_cache".also { PlatformFileOps.ensureDir(it) }
    }

    @Volatile private var inMemorySnapshots: Map<String, HomeCacheSnapshot> = emptyMap()
    @Volatile private var promotedSessions: Set<String> = emptySet()
    @Volatile private var hasCompletedInitialLaunch: Boolean = false
    private val writeMutex = Mutex()

    @Volatile private var activeCacheKey: String? = null

    private val _isPreloadComplete = MutableStateFlow(false)
    val isPreloadComplete: StateFlow<Boolean> = _isPreloadComplete.asStateFlow()

    /**
     * Notifies the store of a fresh launch. Cold process launches already promote buffered
     * suggestions via [preloadActiveUserCache]; subsequent warm launches clear [promotedSessions]
     * so the buffered carousel is promoted for the new launch.
     */
    fun onFreshActivityLaunch(): Boolean {
        if (!hasCompletedInitialLaunch) {
            hasCompletedInitialLaunch = true
            return false
        }
        promotedSessions = emptySet()
        return true
    }

    /** Updates the active cache key when switching server or user so preloads stay scoped. */
    fun setActiveKey(serverId: String, userId: Uuid?) {
        activeCacheKey = userId?.let { cacheKey(serverId, it) }
    }

    /**
     * Preloads the active user's cached Home snapshot into memory during app startup and promotes
     * any buffered suggestions carousel once per process session.
     */
    suspend fun preloadActiveUserCache() {
        try {
            withContext(Dispatchers.Default) {
                val serverId =
                    appPreferences.getValue(appPreferences.currentServer) ?: return@withContext
                val user = database.getServerCurrentUser(serverId) ?: return@withContext
                loadSnapshot(serverId, user.id)
            }
        } catch (e: Exception) {
            Logger.w(TAG, "Failed to preload active user home cache", e)
        } finally {
            _isPreloadComplete.value = true
        }
    }

    /**
     * Synchronous non-blocking memory read so HomeViewModel can render cached sections on frame 0.
     */
    fun getPreloadedSnapshot(serverId: String? = null, userId: Uuid? = null): HomeCacheSnapshot? {
        if (serverId != null && userId != null) {
            return inMemorySnapshots[cacheKey(serverId, userId)]
        }
        val targetServerId =
            serverId ?: appPreferences.getValue(appPreferences.currentServer) ?: return null
        val key = activeCacheKey ?: return null
        return if (key.startsWith("${sanitize(targetServerId)}_")) {
            inMemorySnapshots[key]
        } else {
            null
        }
    }

    /**
     * Loads the snapshot for [serverId] and [userId] from memory or disk, promoting any buffered
     * suggestions on the first read of this process session.
     */
    suspend fun loadSnapshot(serverId: String, userId: Uuid): HomeCacheSnapshot? {
        return withContext(Dispatchers.Default) {
            writeMutex.withLock {
                val key = cacheKey(serverId, userId)
                val existing = inMemorySnapshots[key] ?: readSnapshotFromDisk(serverId, userId)
                if (existing == null) {
                    return@withLock null
                }
                val result = promoteBufferIfNeededLocked(serverId, userId, existing)
                inMemorySnapshots = inMemorySnapshots + (key to result)
                activeCacheKey = key
                result
            }
        }
    }

    /**
     * Returns whether a next-session buffered carousel is already stored for [serverId] and
     * [userId].
     */
    suspend fun hasBufferedSuggestions(serverId: String, userId: Uuid): Boolean {
        return withContext(Dispatchers.Default) {
            writeMutex.withLock {
                val key = cacheKey(serverId, userId)
                val snapshot = inMemorySnapshots[key] ?: readSnapshotFromDisk(serverId, userId)
                snapshot?.bufferedSuggestions?.isNotEmpty() == true
            }
        }
    }

    /**
     * Persists a refreshed Home snapshot while preserving any already-buffered suggestions unless
     * [bufferedSuggestions] is explicitly provided.
     */
    suspend fun saveSnapshot(
        server: Server,
        userId: Uuid,
        userName: String,
        userPrimaryImageTag: String?,
        currentSuggestions: List<FindroidItem>,
        resumeItems: List<FindroidItem>,
        nextUpItems: List<FindroidItem>,
        views: List<CachedHomeView>,
        bufferedSuggestions: List<FindroidItem>? = null,
    ) {
        withContext(Dispatchers.Default) {
            writeMutex.withLock {
                val key = cacheKey(server.id, userId)
                val previous = inMemorySnapshots[key] ?: readSnapshotFromDisk(server.id, userId)
                val resolvedBuffer =
                    bufferedSuggestions?.map { it.toCachedHomeItem() }
                        ?: previous?.bufferedSuggestions.orEmpty()

                val snapshot =
                    HomeCacheSnapshot(
                        cacheVersion = CURRENT_CACHE_VERSION,
                        serverId = server.id,
                        serverName = server.name,
                        userId = userId.toString(),
                        userName = userName,
                        userPrimaryImageTag = userPrimaryImageTag,
                        currentSuggestions = currentSuggestions.map { it.toCachedHomeItem() },
                        bufferedSuggestions = resolvedBuffer,
                        resumeItems = resumeItems.map { it.toCachedHomeItem() },
                        nextUpItems = nextUpItems.map { it.toCachedHomeItem() },
                        views = views,
                        updatedAtMs = Clock.System.now().toEpochMilliseconds(),
                    )
                inMemorySnapshots = inMemorySnapshots + (key to snapshot)
                activeCacheKey = key
                promotedSessions = promotedSessions + sessionKey(server.id, userId)
                writeSnapshotToDisk(server.id, userId, snapshot)
            }
        }
    }

    /**
     * Updates only [HomeCacheSnapshot.bufferedSuggestions] in background without altering the
     * currently displayed carousel.
     */
    suspend fun saveBufferedSuggestions(
        serverId: String,
        userId: Uuid,
        items: List<FindroidItem>,
    ) {
        if (items.isEmpty()) return
        withContext(Dispatchers.Default) {
            writeMutex.withLock {
                val key = cacheKey(serverId, userId)
                val existing = inMemorySnapshots[key] ?: readSnapshotFromDisk(serverId, userId)
                val cachedItems = items.map { it.toCachedHomeItem() }
                val updated =
                    existing?.copy(
                        bufferedSuggestions = cachedItems,
                        updatedAtMs = Clock.System.now().toEpochMilliseconds(),
                    ) ?: return@withLock
                inMemorySnapshots = inMemorySnapshots + (key to updated)
                writeSnapshotToDisk(serverId, userId, updated)
            }
        }
    }

    /** Updates cached user metadata (name and image tag) after a background profile sync. */
    suspend fun updateUserMetadata(
        serverId: String,
        userId: Uuid,
        userName: String,
        primaryImageTag: String?,
    ) {
        withContext(Dispatchers.Default) {
            writeMutex.withLock {
                val key = cacheKey(serverId, userId)
                val existing =
                    inMemorySnapshots[key]
                        ?: readSnapshotFromDisk(serverId, userId)
                        ?: return@withLock
                if (
                    existing.userName == userName && existing.userPrimaryImageTag == primaryImageTag
                ) {
                    return@withLock
                }
                val updated =
                    existing.copy(
                        userName = userName,
                        userPrimaryImageTag = primaryImageTag,
                    )
                inMemorySnapshots = inMemorySnapshots + (key to updated)
                writeSnapshotToDisk(serverId, userId, updated)
            }
        }
    }

    private fun promoteBufferIfNeededLocked(
        serverId: String,
        userId: Uuid,
        snapshot: HomeCacheSnapshot,
    ): HomeCacheSnapshot {
        val sKey = sessionKey(serverId, userId)
        if (sKey in promotedSessions) {
            return snapshot
        }
        promotedSessions = promotedSessions + sKey
        if (snapshot.bufferedSuggestions.isEmpty()) {
            return snapshot
        }
        val promoted =
            snapshot.copy(
                currentSuggestions = snapshot.bufferedSuggestions,
                bufferedSuggestions = emptyList(),
            )
        writeSnapshotToDisk(serverId, userId, promoted)
        return promoted
    }

    private fun readSnapshotFromDisk(serverId: String, userId: Uuid): HomeCacheSnapshot? {
        val path = snapshotPath(serverId, userId)
        if (!PlatformFileOps.exists(path) || PlatformFileOps.fileSize(path) == 0L) return null
        return try {
            val content = PlatformFileOps.readText(path) ?: return null
            val snapshot = json.decodeFromString<HomeCacheSnapshot>(content)
            if (snapshot.cacheVersion != CURRENT_CACHE_VERSION) {
                PlatformFileOps.delete(path)
                null
            } else {
                snapshot
            }
        } catch (e: Exception) {
            Logger.w(TAG, "Failed to decode home cache snapshot $path", e)
            PlatformFileOps.delete(path)
            null
        }
    }

    private fun writeSnapshotToDisk(serverId: String, userId: Uuid, snapshot: HomeCacheSnapshot) {
        val targetPath = snapshotPath(serverId, userId)
        try {
            PlatformFileOps.ensureDir(cacheDir)
            PlatformFileOps.writeTextAtomic(
                targetPath,
                json.encodeToString(snapshot),
            )
        } catch (e: Exception) {
            Logger.w(TAG, "Failed to persist home cache snapshot $targetPath", e)
        }
    }

    private fun cacheKey(serverId: String, userId: Uuid): String =
        "${sanitize(serverId)}_${sanitize(userId.toString())}"

    private fun sessionKey(serverId: String, userId: Uuid): String = "$serverId:$userId"

    private fun snapshotPath(serverId: String, userId: Uuid): String =
        "$cacheDir/${cacheKey(serverId, userId)}.json"

    private fun sanitize(raw: String): String = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    private companion object {
        const val TAG = "HomeCacheStore"
    }
}

private const val KIND_MOVIE = "MOVIE"
private const val KIND_SHOW = "SHOW"
private const val KIND_EPISODE = "EPISODE"
private const val KIND_SEASON = "SEASON"
private const val KIND_BOX_SET = "BOX_SET"
private const val KIND_FOLDER = "FOLDER"

fun CachedHomeItem.toFindroidItem(): FindroidItem? {
    val parsedId = runCatching { Uuid.parse(id) }.getOrNull() ?: return null
    val mappedImages = images.toFindroidImages()
    return when (kind) {
        KIND_MOVIE ->
            FindroidMovie(
                id = parsedId,
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                sources = emptyList(),
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                premiereDate = premiereDate.toLocalDateTimeOrNull(),
                people = emptyList(),
                genres = genres,
                communityRating = communityRating,
                criticRating = criticRating,
                providerIds = providerIds,
                officialRating = officialRating,
                status = status,
                productionYear = productionYear,
                endDate = endDate.toLocalDateTimeOrNull(),
                trailer = null,
                unplayedItemCount = unplayedItemCount,
                images = mappedImages,
                chapters = emptyList(),
                trickplayInfo = null,
                additionalParts = emptyList(),
            )
        KIND_SHOW ->
            FindroidShow(
                id = parsedId,
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                sources = emptyList(),
                seasons = emptyList(),
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                genres = genres,
                people = emptyList(),
                runtimeTicks = runtimeTicks,
                communityRating = communityRating,
                criticRating = criticRating,
                providerIds = providerIds,
                officialRating = officialRating,
                status = status,
                productionYear = productionYear,
                endDate = endDate.toLocalDateTimeOrNull(),
                trailer = null,
                images = mappedImages,
            )
        KIND_EPISODE -> {
            val parsedSeriesId =
                seriesId?.let { runCatching { Uuid.parse(it) }.getOrNull() } ?: return null
            val parsedSeasonId =
                seasonId?.let { runCatching { Uuid.parse(it) }.getOrNull() } ?: return null
            FindroidEpisode(
                id = parsedId,
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                indexNumber = indexNumber,
                indexNumberEnd = indexNumberEnd,
                parentIndexNumber = parentIndexNumber,
                sources = emptyList(),
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                premiereDate = premiereDate.toLocalDateTimeOrNull(),
                seriesId = parsedSeriesId,
                seriesName = seriesName,
                seasonId = parsedSeasonId,
                seasonName = seasonName,
                communityRating = communityRating,
                criticRating = criticRating,
                providerIds = providerIds,
                people = emptyList(),
                unplayedItemCount = unplayedItemCount,
                missing = missing,
                images = mappedImages,
                chapters = emptyList(),
                trickplayInfo = null,
            )
        }
        KIND_SEASON -> {
            val parsedSeriesId =
                seriesId?.let { runCatching { Uuid.parse(it) }.getOrNull() } ?: return null
            FindroidSeason(
                id = parsedId,
                name = name,
                seriesId = parsedSeriesId,
                seriesName = seriesName,
                originalTitle = originalTitle,
                overview = overview,
                sources = emptyList(),
                indexNumber = indexNumber,
                episodes = emptyList(),
                premiereDate = premiereDate.toLocalDateTimeOrNull(),
                productionYear = productionYear,
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                images = mappedImages,
            )
        }
        KIND_BOX_SET ->
            FindroidBoxSet(
                id = parsedId,
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                sources = emptyList(),
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                images = mappedImages,
            )
        KIND_FOLDER ->
            FindroidFolder(
                id = parsedId,
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                sources = emptyList(),
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                images = mappedImages,
            )
        else -> null
    }
}

fun FindroidItem.toCachedHomeItem(): CachedHomeItem {
    val cachedImages = images.toCachedFindroidImages()
    return when (this) {
        is FindroidMovie ->
            CachedHomeItem(
                kind = KIND_MOVIE,
                id = id.toString(),
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                premiereDate = premiereDate?.toString(),
                productionYear = productionYear,
                endDate = endDate?.toString(),
                genres = genres,
                communityRating = communityRating,
                criticRating = criticRating,
                providerIds = providerIds,
                officialRating = officialRating,
                status = status,
                images = cachedImages,
            )
        is FindroidShow ->
            CachedHomeItem(
                kind = KIND_SHOW,
                id = id.toString(),
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                productionYear = productionYear,
                endDate = endDate?.toString(),
                genres = genres,
                communityRating = communityRating,
                criticRating = criticRating,
                providerIds = providerIds,
                officialRating = officialRating,
                status = status,
                images = cachedImages,
            )
        is FindroidEpisode ->
            CachedHomeItem(
                kind = KIND_EPISODE,
                id = id.toString(),
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                premiereDate = premiereDate?.toString(),
                communityRating = communityRating,
                criticRating = criticRating,
                providerIds = providerIds,
                indexNumber = indexNumber,
                indexNumberEnd = indexNumberEnd,
                parentIndexNumber = parentIndexNumber,
                seriesId = seriesId.toString(),
                seriesName = seriesName,
                seasonId = seasonId.toString(),
                seasonName = seasonName,
                missing = missing,
                images = cachedImages,
            )
        is FindroidSeason ->
            CachedHomeItem(
                kind = KIND_SEASON,
                id = id.toString(),
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                premiereDate = premiereDate?.toString(),
                productionYear = productionYear,
                indexNumber = indexNumber,
                seriesId = seriesId.toString(),
                seriesName = seriesName,
                images = cachedImages,
            )
        is FindroidBoxSet ->
            CachedHomeItem(
                kind = KIND_BOX_SET,
                id = id.toString(),
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                images = cachedImages,
            )
        else ->
            CachedHomeItem(
                kind = KIND_FOLDER,
                id = id.toString(),
                name = name,
                originalTitle = originalTitle,
                overview = overview,
                played = played,
                favorite = favorite,
                canPlay = canPlay,
                canDownload = canDownload,
                runtimeTicks = runtimeTicks,
                playbackPositionTicks = playbackPositionTicks,
                unplayedItemCount = unplayedItemCount,
                images = cachedImages,
            )
    }
}

private fun FindroidImages.toCachedFindroidImages(): CachedFindroidImages =
    CachedFindroidImages(
        primary = primary?.toCached(),
        backdrop = backdrop?.toCached(),
        logo = logo?.toCached(),
        showPrimary = showPrimary?.toCached(),
        showBackdrop = showBackdrop?.toCached(),
        showLogo = showLogo?.toCached(),
    )

private fun FindroidImage.toCached(): CachedFindroidImage =
    CachedFindroidImage(uri = uri, blurHash = blurHash)

private fun CachedFindroidImages.toFindroidImages(): FindroidImages =
    FindroidImages(
        primary = primary?.toFindroidImage(),
        backdrop = backdrop?.toFindroidImage(),
        logo = logo?.toFindroidImage(),
        showPrimary = showPrimary?.toFindroidImage(),
        showBackdrop = showBackdrop?.toFindroidImage(),
        showLogo = showLogo?.toFindroidImage(),
    )

private fun CachedFindroidImage.toFindroidImage(): FindroidImage? {
    if (uri == null && blurHash == null) return null
    return FindroidImage(uri = uri, blurHash = blurHash)
}

private fun String?.toLocalDateTimeOrNull(): LocalDateTime? =
    this?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
