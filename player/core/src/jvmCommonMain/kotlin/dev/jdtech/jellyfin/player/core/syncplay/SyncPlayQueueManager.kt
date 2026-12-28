package dev.jdtech.jellyfin.player.core.syncplay

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.PlayQueueUpdate
import org.jellyfin.sdk.model.api.SendCommand
import org.jellyfin.sdk.model.api.SendCommandType

/**
 * Manages SyncPlay shared queue projections and active item metadata resolution (mirroring
 * `jellyfin-web`'s `QueueCore`).
 */
class SyncPlayQueueManager
constructor(
    private val jellyfinApi: JellyfinApi,
    private val repository: JellyfinRepository,
    private val appScope: CoroutineScope,
) {
    data class ParsedQueueUpdate(
        val entries: List<SyncPlayQueueEntry>,
        val activeMedia: SyncPlayActiveGroupMedia?,
    )

    data class ActiveMediaDetails(
        val itemId: Uuid,
        val itemTitle: String?,
        val seriesName: String?,
        val seasonNumber: Int?,
        val episodeNumber: Int?,
        val year: Int?,
        val imageUrl: String?,
        val imageBlurHash: String?,
    )

    private val activeMediaCache = ConcurrentHashMap<Uuid, ActiveMediaDetails>()
    private val participantAvatarUrls = ConcurrentHashMap<String, String>()
    @Volatile private var adminAvatarsLoadedKey: Pair<String?, Uuid?>? = null

    private val jobLock = Any()
    private var titleResolveJob: Job? = null
    private var avatarResolveJob: Job? = null

    fun parsePlayQueueUpdate(
        update: PlayQueueUpdate,
        existingMedia: SyncPlayActiveGroupMedia?,
    ): ParsedQueueUpdate {
        val entries =
            update.playlist.map {
                SyncPlayQueueEntry(
                    itemId = it.itemId.toKotlinUuid(),
                    playlistItemId = it.playlistItemId.toKotlinUuid(),
                )
            }
        val anchor = update.toActiveQueueAnchor(SYNCPLAY_TICKS_PER_MS)
        val activeMedia =
            if (anchor != null) {
                val existingForItem = existingMedia?.takeIf { it.itemId == anchor.itemId }
                val cachedDetails = activeMediaCache[anchor.itemId]
                SyncPlayActiveGroupMedia(
                    itemId = anchor.itemId,
                    playlistItemId = anchor.playlistItemId,
                    itemTitle = existingForItem?.itemTitle ?: cachedDetails?.itemTitle,
                    seriesName = existingForItem?.seriesName ?: cachedDetails?.seriesName,
                    seasonNumber = existingForItem?.seasonNumber ?: cachedDetails?.seasonNumber,
                    episodeNumber = existingForItem?.episodeNumber ?: cachedDetails?.episodeNumber,
                    year = existingForItem?.year ?: cachedDetails?.year,
                    imageUrl = existingForItem?.imageUrl ?: cachedDetails?.imageUrl,
                    imageBlurHash = existingForItem?.imageBlurHash ?: cachedDetails?.imageBlurHash,
                    isGroupPlaying = anchor.isPlaying,
                    groupPositionMs = anchor.startPositionMs,
                    anchorServerUtcMs = anchor.serverUtcMs,
                )
            } else {
                null
            }
        return ParsedQueueUpdate(entries = entries, activeMedia = activeMedia)
    }

    fun applyCommandToActiveMedia(
        command: SendCommand,
        currentMedia: SyncPlayActiveGroupMedia?,
        nowServerMs: Long,
    ): SyncPlayActiveGroupMedia? {
        if (currentMedia == null) return null
        val whenMs = command.`when`.toEpochMilliSystemDefault()
        val cmdPosMs = command.positionTicks?.div(SYNCPLAY_TICKS_PER_MS)?.coerceAtLeast(0L)
        return when (command.command) {
            SendCommandType.UNPAUSE ->
                currentMedia.copy(
                    playlistItemId = command.playlistItemId.toKotlinUuid(),
                    groupPositionMs = cmdPosMs ?: currentMedia.computeLivePositionMs(nowServerMs),
                    anchorServerUtcMs = whenMs,
                    isGroupPlaying = true,
                )
            SendCommandType.PAUSE,
            SendCommandType.SEEK ->
                currentMedia.copy(
                    playlistItemId = command.playlistItemId.toKotlinUuid(),
                    groupPositionMs = cmdPosMs ?: currentMedia.computeLivePositionMs(nowServerMs),
                    anchorServerUtcMs = whenMs,
                    isGroupPlaying = false,
                )
            SendCommandType.STOP -> null
        }
    }

    fun applyGroupStateToActiveMedia(
        groupState: GroupStateType,
        currentMedia: SyncPlayActiveGroupMedia?,
        nowServerMs: Long,
    ): SyncPlayActiveGroupMedia? {
        return when (groupState) {
            GroupStateType.IDLE -> null
            GroupStateType.PAUSED,
            GroupStateType.WAITING ->
                currentMedia?.let { media ->
                    media.copy(
                        groupPositionMs = media.computeLivePositionMs(nowServerMs),
                        anchorServerUtcMs = nowServerMs,
                        isGroupPlaying = false,
                    )
                }
            GroupStateType.PLAYING -> currentMedia?.copy(isGroupPlaying = true)
        }
    }

    fun resolveActiveMediaDetails(
        itemId: Uuid,
        onResolved: (ActiveMediaDetails) -> Unit,
    ) {
        synchronized(jobLock) {
            titleResolveJob?.cancel()
            titleResolveJob = appScope.launch {
                val item =
                    try {
                        repository.getItem(itemId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Logger.d(
                            TAG,
                            "Failed to resolve metadata for SyncPlay item $itemId: ${e.message}",
                        )
                        null
                    }
                if (item != null) {
                    val episode = item as? FindroidEpisode
                    val movie = item as? FindroidMovie
                    val resolvedTitle = item.name.takeIf { it.isNotBlank() }
                    val seriesName = episode?.seriesName?.takeIf { it.isNotBlank() }
                    val seasonNumber = episode?.parentIndexNumber
                    val episodeNumber = episode?.indexNumber
                    val year = movie?.productionYear ?: episode?.premiereDate?.year
                    val resolvedImage =
                        if (episode != null) {
                            episode.images.primary
                                ?: episode.images.showBackdrop
                                ?: episode.images.backdrop
                                ?: episode.images.showPrimary
                        } else {
                            item.images.backdrop ?: item.images.primary
                        }
                    val details =
                        ActiveMediaDetails(
                            itemId = itemId,
                            itemTitle = resolvedTitle,
                            seriesName = seriesName,
                            seasonNumber = seasonNumber,
                            episodeNumber = episodeNumber,
                            year = year,
                            imageUrl = resolvedImage?.uri?.toString(),
                            imageBlurHash = resolvedImage?.blurHash,
                        )
                    activeMediaCache[itemId] = details
                    onResolved(details)
                }
            }
        }
    }

    suspend fun resolvePlaybackQueueForItem(
        itemId: Uuid,
        preloadedEpisodeIds: List<Uuid>? = null,
    ): Pair<List<Uuid>, Int> {
        if (!preloadedEpisodeIds.isNullOrEmpty()) {
            val idx = preloadedEpisodeIds.indexOf(itemId).takeIf { it >= 0 } ?: 0
            return preloadedEpisodeIds to idx
        }
        val item =
            try {
                repository.getItem(itemId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        if (item is FindroidEpisode) {
            val seasonEpisodes =
                try {
                    repository.getEpisodes(seriesId = item.seriesId, seasonId = item.seasonId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            val playableIds = seasonEpisodes.filter { !it.missing && it.canPlay }.map { it.id }
            val index = playableIds.indexOf(itemId)
            if (index >= 0) {
                return playableIds to index
            }
        }
        return listOf(itemId) to 0
    }

    fun cancelTitleResolution() {
        synchronized(jobLock) {
            titleResolveJob?.cancel()
            titleResolveJob = null
        }
    }

    fun buildUserAvatarUrl(userId: Uuid, primaryImageTag: String?): String? {
        if (primaryImageTag.isNullOrBlank()) return null
        val baseUrl = jellyfinApi.api.baseUrl?.takeIf { it.isNotBlank() } ?: return null
        val cleanBaseUrl = baseUrl.trimEnd('/')
        return "$cleanBaseUrl/Users/$userId/Images/Primary?tag=$primaryImageTag&maxWidth=128&maxHeight=128&quality=90"
    }

    fun cacheUserAvatar(username: String?, userId: Uuid, primaryImageTag: String?) {
        val key = username?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return
        val avatarUrl = buildUserAvatarUrl(userId = userId, primaryImageTag = primaryImageTag)
        if (avatarUrl != null) {
            participantAvatarUrls[key] = avatarUrl
        } else {
            participantAvatarUrls.remove(key)
        }
    }

    fun resolveAdminParticipantAvatarsIfNeeded(isAdmin: Boolean, onUpdated: () -> Unit) {
        if (!isAdmin) return
        val key = jellyfinApi.api.baseUrl to jellyfinApi.userId
        if (key.first.isNullOrBlank() || key.second == null || adminAvatarsLoadedKey == key) {
            return
        }
        synchronized(jobLock) {
            if (avatarResolveJob?.isActive == true) return
            avatarResolveJob = appScope.launch {
                try {
                    val users = jellyfinApi.userApi.getUsers().content
                    for (user in users) {
                        cacheUserAvatar(
                            username = user.name,
                            userId = user.id.toKotlinUuid(),
                            primaryImageTag = user.primaryImageTag,
                        )
                    }
                    adminAvatarsLoadedKey = key
                    onUpdated()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.d(
                        TAG,
                        "Failed to resolve SyncPlay admin participant avatars: ${e.message}",
                    )
                }
            }
        }
    }

    fun buildParticipantsList(
        rawParticipants: List<String>,
        selfName: String?,
    ): List<SyncPlayParticipant> =
        groupSyncPlayParticipants(
            rawParticipants = rawParticipants,
            currentUsername = selfName,
            avatarUrlProvider = { displayName -> participantAvatarUrls[displayName.lowercase()] },
        )

    fun clearSessionJobs() {
        synchronized(jobLock) {
            titleResolveJob?.cancel()
            titleResolveJob = null
            avatarResolveJob?.cancel()
            avatarResolveJob = null
        }
    }

    fun clearCaches() {
        clearSessionJobs()
        activeMediaCache.clear()
        participantAvatarUrls.clear()
        adminAvatarsLoadedKey = null
    }

    private companion object {
        const val TAG = "SyncPlayQueueManager"
    }
}
