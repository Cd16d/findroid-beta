package dev.jdtech.jellyfin.player.core.syncplay

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.di.ApplicationScope
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.player.core.presentation.syncplay.groupSyncPlayParticipants
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.PlayQueueUpdate
import org.jellyfin.sdk.model.api.SendCommand
import org.jellyfin.sdk.model.api.SendCommandType
import timber.log.Timber

/**
 * Manages SyncPlay shared queue projections and active item metadata resolution (mirroring
 * `jellyfin-web`'s `QueueCore`).
 */
@Singleton
class SyncPlayQueueManager
@Inject
constructor(
    private val jellyfinApi: JellyfinApi,
    private val repository: JellyfinRepository,
    @param:ApplicationScope private val appScope: CoroutineScope,
) {
    data class ParsedQueueUpdate(
        val entries: List<SyncPlayQueueEntry>,
        val activeMedia: SyncPlayActiveGroupMedia?,
    )

    data class ActiveMediaDetails(
        val itemId: UUID,
        val itemTitle: String?,
        val seriesName: String?,
        val seasonNumber: Int?,
        val episodeNumber: Int?,
        val year: Int?,
        val imageUrl: String?,
    )

    private val activeMediaCache = ConcurrentHashMap<UUID, ActiveMediaDetails>()
    private val participantAvatarUrls = ConcurrentHashMap<String, String>()
    @Volatile private var adminAvatarsLoadedKey: Pair<String?, UUID?>? = null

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
                    itemId = it.itemId,
                    playlistItemId = it.playlistItemId,
                )
            }
        val activeEntry = entries.getOrNull(update.playingItemIndex)
        val startPosMs = (update.startPositionTicks / TICKS_PER_MS).coerceAtLeast(0L)
        val updateServerUtcMs = update.lastUpdate.toEpochMilliSystemDefault()
        val activeMedia =
            if (activeEntry != null) {
                val existingForItem = existingMedia?.takeIf { it.itemId == activeEntry.itemId }
                val cachedDetails = activeMediaCache[activeEntry.itemId]
                SyncPlayActiveGroupMedia(
                    itemId = activeEntry.itemId,
                    playlistItemId = activeEntry.playlistItemId,
                    itemTitle = existingForItem?.itemTitle ?: cachedDetails?.itemTitle,
                    seriesName = existingForItem?.seriesName ?: cachedDetails?.seriesName,
                    seasonNumber = existingForItem?.seasonNumber ?: cachedDetails?.seasonNumber,
                    episodeNumber = existingForItem?.episodeNumber ?: cachedDetails?.episodeNumber,
                    year = existingForItem?.year ?: cachedDetails?.year,
                    imageUrl = existingForItem?.imageUrl ?: cachedDetails?.imageUrl,
                    isGroupPlaying = update.isPlaying,
                    groupPositionMs = startPosMs,
                    anchorServerUtcMs = updateServerUtcMs,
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
        val cmdPosMs = command.positionTicks?.div(TICKS_PER_MS)?.coerceAtLeast(0L)
        return when (command.command) {
            SendCommandType.UNPAUSE ->
                currentMedia.copy(
                    playlistItemId = command.playlistItemId,
                    groupPositionMs = cmdPosMs ?: currentMedia.computeLivePositionMs(nowServerMs),
                    anchorServerUtcMs = whenMs,
                    isGroupPlaying = true,
                )
            SendCommandType.PAUSE,
            SendCommandType.SEEK ->
                currentMedia.copy(
                    playlistItemId = command.playlistItemId,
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
            GroupStateType.PAUSED ->
                currentMedia?.let { media ->
                    media.copy(
                        groupPositionMs = media.computeLivePositionMs(nowServerMs),
                        anchorServerUtcMs = nowServerMs,
                        isGroupPlaying = false,
                    )
                }
            GroupStateType.PLAYING -> currentMedia?.copy(isGroupPlaying = true)
            GroupStateType.WAITING -> currentMedia
        }
    }

    fun resolveActiveMediaDetails(
        itemId: UUID,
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
                        Timber.d(e, "Failed to resolve metadata for SyncPlay item %s", itemId)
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
                    val imageUrl =
                        if (episode != null) {
                            (episode.images.primary?.uri
                                    ?: episode.images.showBackdrop?.uri
                                    ?: episode.images.backdrop?.uri
                                    ?: episode.images.showPrimary?.uri)
                                ?.toString()
                        } else {
                            (item.images.backdrop?.uri ?: item.images.primary?.uri)?.toString()
                        }
                    val details =
                        ActiveMediaDetails(
                            itemId = itemId,
                            itemTitle = resolvedTitle,
                            seriesName = seriesName,
                            seasonNumber = seasonNumber,
                            episodeNumber = episodeNumber,
                            year = year,
                            imageUrl = imageUrl,
                        )
                    activeMediaCache[itemId] = details
                    onResolved(details)
                }
            }
        }
    }

    suspend fun resolvePlaybackQueueForItem(
        itemId: UUID,
        preloadedEpisodeIds: List<UUID>? = null,
    ): Pair<List<UUID>, Int> {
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

    fun buildUserAvatarUrl(userId: UUID, primaryImageTag: String?): String? {
        if (primaryImageTag.isNullOrBlank()) return null
        val baseUrl = jellyfinApi.api.baseUrl?.takeIf { it.isNotBlank() } ?: return null
        val cleanBaseUrl = baseUrl.trimEnd('/')
        return "$cleanBaseUrl/Users/$userId/Images/Primary?tag=$primaryImageTag&maxWidth=128&maxHeight=128&quality=90"
    }

    fun cacheUserAvatar(username: String?, userId: UUID, primaryImageTag: String?) {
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
                            userId = user.id,
                            primaryImageTag = user.primaryImageTag,
                        )
                    }
                    adminAvatarsLoadedKey = key
                    onUpdated()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.d(e, "Failed to resolve SyncPlay admin participant avatars")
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

    companion object {
        private const val TICKS_PER_MS = 10_000L
    }
}
