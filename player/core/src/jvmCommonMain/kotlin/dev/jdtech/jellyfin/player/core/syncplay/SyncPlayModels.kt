package dev.jdtech.jellyfin.player.core.syncplay

import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.settings.domain.Constants
import kotlin.math.roundToLong
import kotlin.uuid.Uuid
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.GroupRepeatMode
import org.jellyfin.sdk.model.api.GroupShuffleMode
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.PlayQueueUpdate
import org.jellyfin.sdk.model.api.SendCommand
import org.jellyfin.sdk.model.api.SendCommandType
import org.jellyfin.sdk.model.api.SyncPlayUserAccessType

enum class SyncPlayCorrectionMode {
    NONE,
    SPEED_TO_SYNC,
    SKIP_TO_SYNC,
}

enum class SyncPlayConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

data class SyncPlayQueueEntry(
    val itemId: Uuid,
    val playlistItemId: Uuid,
)

data class SyncPlayQueueAnchor(
    val itemId: Uuid,
    val playlistItemId: Uuid,
    val startPositionMs: Long,
    val serverUtcMs: Long,
    val isPlaying: Boolean,
)

const val SYNCPLAY_TICKS_PER_MS = 10_000L

/** Computes the live offset-compensated playback position in milliseconds. */
fun computeSyncPlayLivePositionMsDouble(
    basePositionMs: Long,
    anchorServerUtcMs: Long,
    isPlaying: Boolean,
    nowServerUtcMs: Double,
): Double {
    val elapsedMs =
        if (isPlaying && anchorServerUtcMs > 0L) {
            (nowServerUtcMs - anchorServerUtcMs.toDouble()).coerceAtLeast(0.0)
        } else {
            0.0
        }
    return (basePositionMs.toDouble() + elapsedMs).coerceAtLeast(0.0)
}

fun PlayQueueUpdate.toActiveQueueAnchor(
    ticksPerMs: Long = SYNCPLAY_TICKS_PER_MS,
): SyncPlayQueueAnchor? {
    val activeItem = playlist.getOrNull(playingItemIndex) ?: return null
    return SyncPlayQueueAnchor(
        itemId = activeItem.itemId.toKotlinUuid(),
        playlistItemId = activeItem.playlistItemId.toKotlinUuid(),
        startPositionMs = (startPositionTicks / ticksPerMs).coerceAtLeast(0L),
        serverUtcMs = lastUpdate.toEpochMilliSystemDefault(),
        isPlaying = isPlaying,
    )
}

data class SyncPlayPlaybackAnchor(
    val playlistItemId: Uuid,
    val positionMs: Long,
    val serverUtcMs: Long,
    val isPlaying: Boolean,
) {
    fun computeLivePositionMsDouble(
        nowServerUtcMs: Double,
        isGroupStatePlaying: Boolean = true,
    ): Double =
        computeSyncPlayLivePositionMsDouble(
            basePositionMs = positionMs,
            anchorServerUtcMs = serverUtcMs,
            isPlaying = isPlaying && isGroupStatePlaying,
            nowServerUtcMs = nowServerUtcMs,
        )
}

data class SyncPlayTimingConfig(
    val enableSyncCorrection: Boolean = Constants.SYNCPLAY_DEFAULT_ENABLE_SYNC_CORRECTION,
    val enableSpeedToSync: Boolean = Constants.SYNCPLAY_DEFAULT_ENABLE_SPEED_TO_SYNC,
    val enableSkipToSync: Boolean = Constants.SYNCPLAY_DEFAULT_ENABLE_SKIP_TO_SYNC,
    val minDelaySpeedToSyncMs: Long = Constants.SYNCPLAY_DEFAULT_MIN_DELAY_SPEED_TO_SYNC_MS,
    val maxDelaySpeedToSyncMs: Long = Constants.SYNCPLAY_DEFAULT_MAX_DELAY_SPEED_TO_SYNC_MS,
    val minDelaySkipToSyncMs: Long = Constants.SYNCPLAY_DEFAULT_MIN_DELAY_SKIP_TO_SYNC_MS,
    val speedToSyncDurationMs: Long = Constants.SYNCPLAY_DEFAULT_SPEED_TO_SYNC_DURATION_MS,
    val maxSpeedAdjustment: Float = Constants.SYNCPLAY_DEFAULT_MAX_SPEED_ADJUSTMENT,
    val extraTimeOffsetMs: Long = Constants.SYNCPLAY_DEFAULT_EXTRA_TIME_OFFSET_MS,
)

data class SyncPlayActiveGroupMedia(
    val itemId: Uuid,
    val playlistItemId: Uuid,
    val itemTitle: String? = null,
    val seriesName: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val year: Int? = null,
    val imageUrl: String? = null,
    val imageBlurHash: String? = null,
    val isGroupPlaying: Boolean = false,
    val groupPositionMs: Long = 0L,
    val anchorServerUtcMs: Long = 0L,
) {
    /** Computes the live offset-compensated group playback position at [nowServerUtcMs]. */
    fun computeLivePositionMs(nowServerUtcMs: Long): Long =
        computeSyncPlayLivePositionMsDouble(
                basePositionMs = groupPositionMs,
                anchorServerUtcMs = anchorServerUtcMs,
                isPlaying = isGroupPlaying,
                nowServerUtcMs = nowServerUtcMs.toDouble(),
            )
            .roundToLong()
}

data class SyncPlayParticipant(
    val username: String,
    val isCurrentUser: Boolean = false,
    val sessionCount: Int = 1,
    val avatarUrl: String? = null,
)

/**
 * Deduplicates raw SyncPlay session usernames case-insensitively while preserving first-seen
 * display casing and counting multiple concurrent sessions per user.
 */
fun groupSyncPlayParticipants(
    rawParticipants: List<String>,
    currentUsername: String? = null,
    avatarUrlProvider: (String) -> String? = { null },
): List<SyncPlayParticipant> {
    if (rawParticipants.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<String, Pair<String, Int>>()
    for (rawName in rawParticipants) {
        val key = rawName.lowercase()
        val existing = grouped[key]
        if (existing == null) {
            grouped[key] = rawName to 1
        } else {
            grouped[key] = existing.first to (existing.second + 1)
        }
    }
    return grouped.values.map { (displayName, count) ->
        SyncPlayParticipant(
            username = displayName,
            isCurrentUser =
                currentUsername != null && displayName.equals(currentUsername, ignoreCase = true),
            sessionCount = count,
            avatarUrl = avatarUrlProvider(displayName),
        )
    }
}

/**
 * Reconciles a REST group participant snapshot with the locally tracked raw session list.
 *
 * Jellyfin's REST endpoints (`syncPlayGetGroup` / `syncPlayGetGroups`) may return deduplicated
 * usernames whereas WebSocket `UserJoined` / `UserLeft` events report per-session joins/leaves.
 * When [snapshotParticipants] already contains case-insensitive duplicates, it is treated as
 * authoritative; otherwise, local multi-session counts are preserved for users still present in
 * [snapshotParticipants] while additions and departures are applied from the snapshot.
 */
fun reconcileSyncPlayParticipants(
    currentParticipants: List<String>,
    snapshotParticipants: List<String>,
): List<String> {
    if (snapshotParticipants.isEmpty()) return emptyList()
    val hasDuplicates =
        snapshotParticipants.size > snapshotParticipants.map { it.lowercase() }.toSet().size
    if (hasDuplicates) return snapshotParticipants

    val currentCounts = HashMap<String, Int>()
    for (name in currentParticipants) {
        val key = name.lowercase()
        currentCounts[key] = (currentCounts[key] ?: 0) + 1
    }

    val result = ArrayList<String>(maxOf(currentParticipants.size, snapshotParticipants.size))
    for (name in snapshotParticipants) {
        val count = (currentCounts[name.lowercase()] ?: 1).coerceAtLeast(1)
        repeat(count) { result.add(name) }
    }
    return result
}

data class SyncPlayCommandEnvelope(
    val command: SendCommand,
)

data class SyncPlayTimeTelemetry(
    val offsetMs: Double = 0.0,
    val rttMs: Long = 0L,
    val driftMs: Double = 0.0,
    val playbackSpeed: Float = 1.0f,
    val correctionMode: SyncPlayCorrectionMode = SyncPlayCorrectionMode.NONE,
    val isCalibrated: Boolean = false,
)

data class SyncPlayGroup(
    val groupId: Uuid,
    val groupName: String,
    val state: GroupStateType,
    val participants: List<String>,
)

data class SyncPlayState(
    val isAvailable: Boolean = true,
    val accessType: SyncPlayUserAccessType = SyncPlayUserAccessType.CREATE_AND_JOIN_GROUPS,
    val connectionStatus: SyncPlayConnectionStatus = SyncPlayConnectionStatus.DISCONNECTED,
    val activeGroup: SyncPlayGroup? = null,
    val availableGroups: List<GroupInfoDto> = emptyList(),
    val isLoadingGroups: Boolean = false,
    val isBusy: Boolean = false,
    val isCommandPending: Boolean = false,
    val queue: List<SyncPlayQueueEntry> = emptyList(),
    val playingItemIndex: Int = -1,
    val shuffleMode: GroupShuffleMode = GroupShuffleMode.SORTED,
    val repeatMode: GroupRepeatMode = GroupRepeatMode.REPEAT_NONE,
    val isPlayerAttached: Boolean = false,
    val waitingStateSeq: Long = 0L,
    val activeGroupMedia: SyncPlayActiveGroupMedia? = null,
    val participants: List<SyncPlayParticipant> = emptyList(),
    val currentUsername: String? = null,
    val timingConfig: SyncPlayTimingConfig = SyncPlayTimingConfig(),
    val errorMessage: String? = null,
) {
    val isActive: Boolean
        get() = activeGroup != null

    val activePlaylistItemId: Uuid?
        get() = queue.getOrNull(playingItemIndex)?.playlistItemId

    val activeMediaItemId: Uuid?
        get() = queue.getOrNull(playingItemIndex)?.itemId

    val canCreateGroup: Boolean
        get() = isAvailable && accessType == SyncPlayUserAccessType.CREATE_AND_JOIN_GROUPS

    val canJoinGroup: Boolean
        get() = isAvailable && accessType != SyncPlayUserAccessType.NONE

    val totalSessionCount: Int
        get() =
            participants.sumOf { it.sessionCount }.takeIf { it > 0 }
                ?: (activeGroup?.participants?.size ?: 0)
}

sealed interface SyncPlayNotification {
    data class UserJoined(val username: String) : SyncPlayNotification

    data class UserLeft(val username: String) : SyncPlayNotification

    data class RemoteCommandReceived(
        val command: SendCommandType,
    ) : SyncPlayNotification

    data object Reconnected : SyncPlayNotification

    data object GroupLeft : SyncPlayNotification

    data object GroupDoesNotExist : SyncPlayNotification

    data object LibraryAccessDenied : SyncPlayNotification

    data object SkipToSync : SyncPlayNotification

    data class Error(val message: String) : SyncPlayNotification
}

sealed interface SyncPlayNavigationEvent {
    data class LaunchPlayer(
        val itemId: Uuid,
        val startPositionMs: Long,
    ) : SyncPlayNavigationEvent
}

interface SyncPlayErrorMessages {
    val loadGroupsError: String
    val createGroupError: String
    val joinGroupError: String
    val websocketConnectError: String
}

object DefaultSyncPlayErrorMessages : SyncPlayErrorMessages {
    override val loadGroupsError: String = "Failed to load SyncPlay groups"
    override val createGroupError: String = "Failed to create SyncPlay group"
    override val joinGroupError: String = "Failed to join SyncPlay group"
    override val websocketConnectError: String = "Unable to connect to SyncPlay WebSocket"
}
