package dev.jdtech.jellyfin.player.core.domain

import androidx.media3.common.C
import dev.jdtech.jellyfin.core.presentation.downloader.DownloadQueue
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.repository.JellyfinRepository
import kotlin.uuid.Uuid
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

/**
 * Centralized manager for reporting playback events to the Jellyfin server. Ensures consistent data
 * formatting and error handling across different player implementations.
 */
class PlaybackManager(
    private val repository: JellyfinRepository,
    private val downloadQueue: Lazy<DownloadQueue>,
) {
    private val sessionMutex = Mutex()
    @Volatile private var activeItemId: Uuid? = null
    @Volatile private var activeMediaSourceId: String? = null
    @Volatile private var activePlaySessionId: String? = null
    @Volatile private var activePlayMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY
    @Volatile private var isSessionActive: Boolean = false

    val isReporting: Boolean
        get() = isSessionActive

    val currentItemId: Uuid?
        get() = activeItemId

    val currentPlaySessionId: String?
        get() = activePlaySessionId

    val currentPlayMethod: FindroidPlayMethod
        get() = activePlayMethod

    /**
     * Starts a new managed playback session. If an existing session for another item is running, it
     * is reported as stopped before starting the new session (when valid previous duration is
     * available).
     */
    suspend fun startSession(
        itemId: Uuid,
        positionMs: Long? = null,
        playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY,
        mediaSourceId: String? = null,
        playSessionId: String? = null,
        previousDurationMs: Long? = null,
        previousPositionMs: Long? = null,
    ) {
        sessionMutex.withLock {
            if (isSessionActive && activeItemId == itemId) {
                playSessionId?.let { activePlaySessionId = it }
                mediaSourceId?.let { activeMediaSourceId = it }
                activePlayMethod = playMethod
                return@withLock
            }

            if (isSessionActive && activeItemId != null) {
                val previousItemId = activeItemId!!
                val previousMediaSource = activeMediaSourceId
                val previousSessionId = activePlaySessionId
                isSessionActive = false
                activeItemId = null
                activeMediaSourceId = null
                activePlaySessionId = null

                if (
                    previousDurationMs != null &&
                        previousDurationMs != C.TIME_UNSET &&
                        previousDurationMs > 0L
                ) {
                    reportStop(
                        itemId = previousItemId,
                        positionMs = previousPositionMs?.coerceAtLeast(0L) ?: 0L,
                        durationMs = previousDurationMs,
                        mediaSourceId = previousMediaSource,
                        playSessionId = previousSessionId,
                    )
                }
            }

            activeItemId = itemId
            activeMediaSourceId = mediaSourceId
            activePlaySessionId = playSessionId
            activePlayMethod = playMethod
            isSessionActive = true

            reportStart(
                itemId = itemId,
                positionMs = positionMs,
                playMethod = playMethod,
                mediaSourceId = mediaSourceId,
                playSessionId = playSessionId,
            )
        }
    }

    /** Reports periodic progress using active session parameters. */
    suspend fun reportProgress(
        positionMs: Long,
        isPaused: Boolean,
        playSessionId: String? = null,
        expectedItemId: Uuid? = null,
        volumeLevel: Int? = null,
        isMuted: Boolean = false,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
    ) {
        sessionMutex.withLock {
            val itemId = activeItemId ?: return@withLock
            if (!isSessionActive) return@withLock
            if (expectedItemId != null && itemId != expectedItemId) return@withLock
            val effectivePlaySessionId = playSessionId ?: activePlaySessionId
            if (playSessionId != null && playSessionId != activePlaySessionId) {
                activePlaySessionId = playSessionId
            }
            reportProgress(
                itemId = itemId,
                positionMs = positionMs,
                isPaused = isPaused,
                playMethod = activePlayMethod,
                mediaSourceId = activeMediaSourceId,
                playSessionId = effectivePlaySessionId,
                volumeLevel = volumeLevel,
                isMuted = isMuted,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
            )
        }
    }

    /** Stops the active playback session and resets session tracking. */
    suspend fun stopSession(
        positionMs: Long,
        durationMs: Long,
        expectedItemId: Uuid? = null,
    ): Boolean {
        return sessionMutex.withLock {
            val itemId = activeItemId ?: return@withLock false
            if (!isSessionActive) return@withLock false
            if (expectedItemId != null && itemId != expectedItemId) return@withLock false
            val mediaSource = activeMediaSourceId
            val sessionId = activePlaySessionId
            isSessionActive = false
            activeItemId = null
            activeMediaSourceId = null
            activePlaySessionId = null

            reportStop(
                itemId = itemId,
                positionMs = positionMs,
                durationMs = durationMs,
                mediaSourceId = mediaSource,
                playSessionId = sessionId,
            )
            true
        }
    }

    fun updateActivePlayMethod(playMethod: FindroidPlayMethod) {
        activePlayMethod = playMethod
    }

    fun updateActiveSessionParameters(
        playSessionId: String?,
        mediaSourceId: String? = null,
        playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY,
        itemId: Uuid? = null,
    ) {
        if (itemId != null && activeItemId != itemId) return
        activePlaySessionId = playSessionId
        mediaSourceId?.let { activeMediaSourceId = it }
        activePlayMethod = playMethod
    }

    /**
     * Stops a specific stream/transcode session on the server to terminate background FFmpeg jobs
     * without triggering watched status or auto-delete side effects.
     */
    suspend fun stopStreamSession(
        itemId: Uuid,
        positionMs: Long,
        mediaSourceId: String? = null,
        playSessionId: String? = null,
    ) {
        if (playSessionId.isNullOrEmpty()) return
        try {
            repository.postPlaybackStop(
                itemId = itemId,
                positionTicks = positionMs.coerceAtLeast(0L) * 10000L,
                playedPercentage = 0,
                mediaSourceId = mediaSourceId,
                playSessionId = playSessionId,
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to stop stream session: $playSessionId")
        }
    }

    /**
     * Handles switching stream sessions (e.g. transcode reload on audio track or quality switch).
     * If the playSessionId has changed, stops the old session on the server to terminate its FFmpeg
     * transcode job, then starts the new session with the updated parameters.
     */
    suspend fun switchStreamSession(
        itemId: Uuid,
        positionMs: Long,
        newPlaySessionId: String?,
        newMediaSourceId: String?,
        newPlayMethod: FindroidPlayMethod,
        oldPlaySessionId: String? = activePlaySessionId,
        oldMediaSourceId: String? = activeMediaSourceId,
    ) {
        sessionMutex.withLock {
            if (oldPlaySessionId != null && oldPlaySessionId != newPlaySessionId) {
                stopStreamSession(
                    itemId = itemId,
                    positionMs = positionMs,
                    mediaSourceId = oldMediaSourceId,
                    playSessionId = oldPlaySessionId,
                )
            }

            activeItemId = itemId
            activePlaySessionId = newPlaySessionId
            activeMediaSourceId = newMediaSourceId
            activePlayMethod = newPlayMethod
            isSessionActive = true

            reportStart(
                itemId = itemId,
                positionMs = positionMs,
                playMethod = newPlayMethod,
                mediaSourceId = newMediaSourceId,
                playSessionId = newPlaySessionId,
            )
        }
    }

    /**
     * Reports that playback has started for a specific item.
     *
     * @param itemId The UUID of the item being played.
     * @param positionMs The starting playback position in milliseconds.
     * @param playMethod The [PlayMethod] used for playback (defaults to [PlayMethod.DIRECT_PLAY]).
     * @param mediaSourceId The ID of the media source (defaults to null).
     * @param playSessionId The ID of the play session (defaults to null).
     */
    suspend fun reportStart(
        itemId: Uuid,
        positionMs: Long? = null,
        playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY,
        mediaSourceId: String? = null,
        playSessionId: String? = null,
    ) {
        try {
            repository.postPlaybackStart(
                itemId = itemId,
                positionTicks =
                    positionMs?.let {
                        it * 10000
                    }, // Convert ms to ticks (1 tick = 100 nanoseconds)
                playMethod = playMethod,
                mediaSourceId = mediaSourceId,
                playSessionId = playSessionId,
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to report playback start for item: $itemId")
        }
    }

    /**
     * Reports the current playback progress (position and pause state).
     *
     * @param itemId The UUID of the item being played.
     * @param positionMs The current playback position in milliseconds. Must be non-negative.
     * @param isPaused Whether the playback is currently paused (defaults to false).
     * @param playMethod The [PlayMethod] used for playback (defaults to [PlayMethod.DIRECT_PLAY]).
     * @param mediaSourceId The ID of the media source (defaults to null).
     * @param playSessionId The ID of the play session (defaults to null).
     */
    suspend fun reportProgress(
        itemId: Uuid,
        positionMs: Long,
        isPaused: Boolean = false,
        playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY,
        mediaSourceId: String? = null,
        playSessionId: String? = null,
        volumeLevel: Int? = null,
        isMuted: Boolean = false,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
    ) {
        if (positionMs < 0) {
            Timber.w(
                "Skipping playback progress report for item $itemId: invalid positionMs: $positionMs",
            )
            return
        }
        try {
            repository.postPlaybackProgress(
                itemId = itemId,
                positionTicks =
                    positionMs * 10000, // Convert ms to ticks (1 tick = 100 nanoseconds)
                isPaused = isPaused,
                playMethod = playMethod,
                mediaSourceId = mediaSourceId,
                playSessionId = playSessionId,
                volumeLevel = volumeLevel,
                isMuted = isMuted,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to report playback progress for item: $itemId")
        }
    }

    /**
     * Reports that playback has stopped. Calculates the played percentage based on current position
     * and total duration.
     *
     * @param itemId The UUID of the item being played.
     * @param positionMs The final playback position in milliseconds. Must be non-negative.
     * @param durationMs The total duration of the item in milliseconds. Must be greater than 0.
     * @param mediaSourceId The ID of the media source (defaults to null).
     * @param playSessionId The ID of the play session (defaults to null).
     */
    suspend fun reportStop(
        itemId: Uuid,
        positionMs: Long,
        durationMs: Long,
        mediaSourceId: String? = null,
        playSessionId: String? = null,
    ) {
        if (positionMs < 0) {
            Timber.w(
                "Skipping playback progress report for item $itemId: invalid positionMs: $positionMs",
            )
            return
        }
        if (durationMs == C.TIME_UNSET || durationMs <= 0L) {
            Timber.w("Skipping playback stop report for item ${itemId}: invalid duration.")
            return
        }

        val positionTicks = positionMs * 10000 // Convert ms to ticks (1 tick = 100 nanoseconds)
        val playedPercentage =
            (positionMs.toFloat() / durationMs.toFloat() * 100).toInt().coerceIn(0, 100)

        try {
            repository.postPlaybackStop(
                itemId = itemId,
                positionTicks = positionTicks,
                playedPercentage = playedPercentage,
                mediaSourceId = mediaSourceId,
                playSessionId = playSessionId,
            )
        } catch (e: Exception) {
            Timber.e(e, "Failed to report playback stop for item: $itemId")
        }

        if (playedPercentage >= 90) {
            try {
                downloadQueue.value.checkAutoDeleteWatched(itemId)
            } catch (e: Exception) {
                Timber.e(e, "Failed to trigger auto delete for watched item: $itemId")
            }
            try {
                downloadQueue.value.checkSmartDownloadOnWatched(itemId)
            } catch (e: Exception) {
                Timber.e(e, "Failed to trigger smart download for watched item: $itemId")
            }
        }

        try {
            downloadQueue.value.scheduleUserDataSync()
        } catch (e: Exception) {
            Timber.e(e, "Failed to schedule user data sync for item: $itemId")
        }
    }
}
