package dev.jdtech.jellyfin.player.local.syncplay

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.player.core.syncplay.SYNCPLAY_TICKS_PER_MS
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCommandEnvelope
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCorrectionMode
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayPlaybackAnchor
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeSync
import dev.jdtech.jellyfin.player.core.syncplay.toActiveQueueAnchor
import dev.jdtech.jellyfin.player.core.syncplay.toEpochMilliSystemDefault
import dev.jdtech.jellyfin.player.local.mpv.MPVPlayer
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.PlayQueueUpdate
import org.jellyfin.sdk.model.api.SendCommandType
import timber.log.Timber

interface SyncPlayPlayerCallbacks {
    fun loadSyncPlayMediaItem(itemId: Uuid, startPositionMs: Long, autoPlay: Boolean)

    fun hasInitializedPlayback(): Boolean

    fun isTranscodingStream(): Boolean

    fun onSyncPlaySessionEntered()

    fun onSyncPlaySessionExited()

    fun onSyncPlayQueueChanged(hasPrevious: Boolean, hasNext: Boolean)
}

/**
 * ViewModel-scoped SyncPlay playback controller modeled after `jellyfin-web`'s `PlaybackCore`.
 * Playback mutations are strictly server-authoritative: user intents dispatch REST requests to
 * [SyncPlayManager] and the local [Player] only executes when the scheduled `SendCommand` or
 * `PlayQueueUpdate` arrives from the server.
 */
@OptIn(UnstableApi::class)
class SyncPlayPlaybackBridge(
    private val player: Player,
    private val syncPlayManager: SyncPlayManager,
    private val timeSync: SyncPlayTimeSync,
    private val scope: CoroutineScope,
    private val callbacks: SyncPlayPlayerCallbacks,
) {
    @Volatile
    var isSyncSpeedOverrideActive: Boolean = false
        private set

    private var currentAnchor: SyncPlayPlaybackAnchor? = null
    private var lastCommandEmittedAtMs: Long = 0L
    private var lastQueueUpdateServerUtcMs: Long = 0L
    private var currentCorrectionMode: SyncPlayCorrectionMode = SyncPlayCorrectionMode.NONE
    private var lastAppliedSyncSpeed: Float? = null
    private var lastSkipToSyncElapsedMs: Long = 0L
    private var lastSyncActionElapsedMs: Long = 0L
    private var lastSyncActionGraceMs: Long = POST_SEEK_GRACE_MS
    private var transcodeGraceExpiryElapsedMs: Long = 0L
    private var pipBufferingGraceExpiryElapsedMs: Long = 0L
    private var activeDriftSeekExpiryElapsedMs: Long = 0L
    private var isLocalStreamReloadPreparing: Boolean = false
    private var isLocalStreamSwapPendingReady: Boolean = false
    private val isLocalStreamReloading: Boolean
        get() = isLocalStreamReloadPreparing || isLocalStreamSwapPendingReady

    private var isSkipToSyncSeekInFlight: Boolean = false
    private var isUserScrubbing: Boolean = false
    private var hasReportedBuffering: Boolean = false
    private var awaitingInitialReadyForItem: Uuid? = null
    private var hasReportedReadyForCurrentWaiting: Boolean = false
    private var lastObservedWaitingSeq: Long = 0L
    private var wasSyncPlayActive: Boolean = false
    private var lastObservedGroupState: GroupStateType? = null
    private var pausedForBackgroundInSyncPlay: Boolean = false
    private var pausedForAudioFocusLossInSyncPlay: Boolean = false
    private var pendingDebouncedSeekTargetMs: Long? = null
    private var pendingAutoUnpauseItemId: Uuid? = null

    private var stateCollectJob: Job? = null
    private var commandCollectJob: Job? = null
    private var queueCollectJob: Job? = null
    private var scheduledCommandJob: Job? = null
    private var driftLoopJob: Job? = null
    private var bufferingDebounceJob: Job? = null
    private var seekDebounceJob: Job? = null
    private var readyFallbackJob: Job? = null
    private var reloadResumeFallbackJob: Job? = null
    private var skipSeekTimeoutJob: Job? = null
    private var waitingReadyWatchdogJob: Job? = null
    private var readyBufferWaitJob: Job? = null

    fun start() {
        if (stateCollectJob?.isActive == true) return
        syncPlayManager.setPlayerAttached(true)

        stateCollectJob = scope.launch {
            syncPlayManager.state.collect { state -> handleStateUpdate(state) }
        }
        commandCollectJob = scope.launch {
            syncPlayManager.commands.collect { envelope -> handleSendCommand(envelope) }
        }
        queueCollectJob = scope.launch {
            syncPlayManager.queueUpdates.collect { queueUpdate ->
                handlePlayQueueUpdate(queueUpdate)
            }
        }
    }

    fun release() {
        syncPlayManager.detachPlayer()
        stateCollectJob?.cancel()
        stateCollectJob = null
        commandCollectJob?.cancel()
        commandCollectJob = null
        queueCollectJob?.cancel()
        queueCollectJob = null
        cancelPlaybackTaskJobs()
        currentAnchor = null
        isLocalStreamReloadPreparing = false
        isLocalStreamSwapPendingReady = false
        lastCommandEmittedAtMs = 0L
        lastQueueUpdateServerUtcMs = 0L
        transcodeGraceExpiryElapsedMs = 0L
        pipBufferingGraceExpiryElapsedMs = 0L
        lastObservedWaitingSeq = 0L
        lastAppliedSyncSpeed = null
        isSyncSpeedOverrideActive = false
        wasSyncPlayActive = false
        pendingAutoUnpauseItemId = null
    }

    fun onPipTransitionStarted() {
        if (!syncPlayManager.state.value.isActive) return
        pipBufferingGraceExpiryElapsedMs = SystemClock.elapsedRealtime() + PIP_BUFFERING_GRACE_MS
        bufferingDebounceJob?.cancel()
    }

    fun prepareForGroupItemAttach(itemId: Uuid) {
        val state = syncPlayManager.state.value
        val activeMedia = state.activeGroupMedia?.takeIf { it.itemId == itemId } ?: return
        currentAnchor =
            SyncPlayPlaybackAnchor(
                playlistItemId = activeMedia.playlistItemId,
                positionMs = activeMedia.groupPositionMs,
                serverUtcMs = activeMedia.anchorServerUtcMs,
                isPlaying = activeMedia.isGroupPlaying,
            )
        lastCommandEmittedAtMs = 0L
        awaitingInitialReadyForItem = activeMedia.playlistItemId
        hasReportedReadyForCurrentWaiting = false
        hasReportedBuffering = false
        isSkipToSyncSeekInFlight = false
        skipSeekTimeoutJob?.cancel()
        lastSyncActionElapsedMs = SystemClock.elapsedRealtime()
    }

    fun isWaitingForReloadReady(): Boolean = isLocalStreamReloading || hasReportedBuffering

    fun onPositionDiscontinuity(reason: Int) {
        if (isSkipToSyncSeekInFlight && reason == Player.DISCONTINUITY_REASON_SEEK) {
            isSkipToSyncSeekInFlight = false
            skipSeekTimeoutJob?.cancel()
            lastSyncActionElapsedMs = SystemClock.elapsedRealtime()
            lastSyncActionGraceMs = POST_SEEK_GRACE_MS
        }
    }

    fun onPlaybackStateChanged(playbackState: Int) {
        val state = syncPlayManager.state.value
        if (!state.isActive) return

        when (playbackState) {
            Player.STATE_BUFFERING -> {
                val nowElapsed = SystemClock.elapsedRealtime()
                val remainingSuppressionMs =
                    (activeDriftSeekExpiryElapsedMs - nowElapsed).coerceAtLeast(0L)
                val remainingPipGraceMs =
                    (pipBufferingGraceExpiryElapsedMs - nowElapsed).coerceAtLeast(0L)
                if (
                    isLocalStreamReloading ||
                        pausedForBackgroundInSyncPlay ||
                        hasReportedBuffering ||
                        !isLoadedMediaMatchingActiveSyncItem(state)
                ) {
                    return
                }
                val playlistItemId = state.activePlaylistItemId ?: return
                readyBufferWaitJob?.cancel()
                readyBufferWaitJob = null
                val baseBufferingDebounceMs =
                    if (callbacks.isTranscodingStream()) {
                        TRANSCODE_BUFFERING_REPORT_DEBOUNCE_MS
                    } else {
                        BUFFERING_REPORT_DEBOUNCE_MS
                    }
                val debounceDelayMs =
                    maxOf(
                        baseBufferingDebounceMs,
                        remainingSuppressionMs,
                        remainingPipGraceMs,
                        if (isSkipToSyncSeekInFlight) SKIP_BUFFERING_REPORT_DELAY_MS else 0L,
                    )
                bufferingDebounceJob?.cancel()
                bufferingDebounceJob = scope.launch {
                    delay(debounceDelayMs.milliseconds)
                    val latestState = syncPlayManager.state.value
                    if (
                        player.playbackState != Player.STATE_BUFFERING ||
                            !latestState.isActive ||
                            isLocalStreamReloading ||
                            pausedForBackgroundInSyncPlay
                    ) {
                        return@launch
                    }
                    hasReportedBuffering = true
                    hasReportedReadyForCurrentWaiting = false
                    resetInternalSpeedToNormal()
                    if (player.isPlaying || player.playWhenReady) {
                        player.pause()
                    }
                    val latestPlaylistItemId = latestState.activePlaylistItemId ?: playlistItemId
                    val currentPos = safePlayerPositionMs()
                    val reportPosMs =
                        if (currentPos == 0L && (currentAnchor?.positionMs ?: 0L) > 0L) {
                            getLiveExpectedPositionMs() ?: currentPos
                        } else {
                            currentPos
                        }
                    Timber.d(
                        "SyncPlay: sending Buffering posMs=%d isPlaying=false playlistItemId=%s groupState=%s",
                        reportPosMs,
                        latestPlaylistItemId,
                        latestState.activeGroup?.state,
                    )
                    syncPlayManager.requestBuffering(
                        positionMs = reportPosMs,
                        isPlaying = false,
                        playlistItemId = latestPlaylistItemId,
                    )
                }
            }
            Player.STATE_READY -> {
                bufferingDebounceJob?.cancel()
                val hadPendingSeekOrReady =
                    isSkipToSyncSeekInFlight ||
                        hasReportedBuffering ||
                        awaitingInitialReadyForItem != null
                if (isSkipToSyncSeekInFlight) {
                    isSkipToSyncSeekInFlight = false
                    skipSeekTimeoutJob?.cancel()
                }
                if (hadPendingSeekOrReady) {
                    lastSyncActionElapsedMs = SystemClock.elapsedRealtime()
                    lastSyncActionGraceMs = POST_SEEK_GRACE_MS
                }
                if (isLocalStreamReloadPreparing) {
                    return
                }
                if (isLocalStreamSwapPendingReady) {
                    if (
                        callbacks.isTranscodingStream() &&
                            (hasReportedBuffering ||
                                state.activeGroup?.state == GroupStateType.WAITING) &&
                            !hasSufficientTranscodeBuffer()
                    ) {
                        scheduleTranscodeBufferWaitThen { completeLocalStreamSwapReady() }
                    } else {
                        completeLocalStreamSwapReady()
                    }
                } else {
                    if (
                        callbacks.isTranscodingStream() &&
                            (hasReportedBuffering ||
                                state.activeGroup?.state == GroupStateType.WAITING ||
                                awaitingInitialReadyForItem == state.activePlaylistItemId) &&
                            !hasSufficientTranscodeBuffer()
                    ) {
                        scheduleTranscodeBufferWaitThen {
                            reportReadyIfNeeded(syncPlayManager.state.value)
                        }
                    } else {
                        reportReadyIfNeeded(state)
                    }
                }
            }
        }
    }

    fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!syncPlayManager.state.value.isActive) {
            pausedForAudioFocusLossInSyncPlay = false
            return
        }
        if (playWhenReady && pausedForAudioFocusLossInSyncPlay) {
            pausedForAudioFocusLossInSyncPlay = false
            catchUpToLiveAnchorIfPlaying()
            if (shouldBePlaying() && !player.isPlaying) {
                player.play()
            }
        } else if (
            !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
        ) {
            pausedForAudioFocusLossInSyncPlay = true
        }
    }

    fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        if (!syncPlayManager.state.value.isActive) {
            pausedForAudioFocusLossInSyncPlay = false
            return
        }
        if (
            playbackSuppressionReason ==
                Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS
        ) {
            pausedForAudioFocusLossInSyncPlay = true
        } else if (
            playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
                pausedForAudioFocusLossInSyncPlay
        ) {
            pausedForAudioFocusLossInSyncPlay = false
            catchUpToLiveAnchorIfPlaying()
            if (shouldBePlaying() && !player.isPlaying) {
                player.play()
            }
        }
    }

    fun onIsPlayingChanged(isPlaying: Boolean) {
        if (!syncPlayManager.state.value.isActive) {
            pausedForAudioFocusLossInSyncPlay = false
            return
        }
        if (isPlaying && pausedForAudioFocusLossInSyncPlay) {
            pausedForAudioFocusLossInSyncPlay = false
            catchUpToLiveAnchorIfPlaying()
            if (shouldBePlaying() && !player.isPlaying) {
                player.play()
            }
        }
    }

    /**
     * Suspends drift correction and notifies the group while a local quality/audio stream reload
     * prepares so SkipToSync never relaunches transcoding.
     */
    fun onLocalStreamReloadStarted(positionMs: Long = safePlayerPositionMs()) {
        val state = syncPlayManager.state.value
        if (!state.isActive) return
        isLocalStreamReloadPreparing = true
        isLocalStreamSwapPendingReady = false
        isSkipToSyncSeekInFlight = false
        skipSeekTimeoutJob?.cancel()
        bufferingDebounceJob?.cancel()
        scheduledCommandJob?.cancel()
        readyFallbackJob?.cancel()
        reloadResumeFallbackJob?.cancel()
        readyBufferWaitJob?.cancel()
        readyBufferWaitJob = null
        resetInternalSpeedToNormal()

        if (!pausedForBackgroundInSyncPlay) {
            resetInternalSpeedToNormal()
            player.pause()
            val playlistItemId = state.activePlaylistItemId
            if (playlistItemId != null) {
                hasReportedBuffering = true
                hasReportedReadyForCurrentWaiting = false
                lastSyncActionElapsedMs = SystemClock.elapsedRealtime()
                lastSyncActionGraceMs = POST_SEEK_GRACE_MS
                val reportPosMs = positionMs.coerceAtLeast(0L)
                Timber.d(
                    "SyncPlay: sending Buffering (stream reload) posMs=%d isPlaying=false playlistItemId=%s",
                    reportPosMs,
                    playlistItemId,
                )
                scope.launch {
                    syncPlayManager.requestBuffering(
                        positionMs = reportPosMs,
                        isPlaying = false,
                        playlistItemId = playlistItemId,
                    )
                }
            }
        }
    }

    fun onLocalStreamSwapDispatched() {
        if (!syncPlayManager.state.value.isActive) return
        isLocalStreamReloadPreparing = false
        isLocalStreamSwapPendingReady = true
    }

    fun onLocalStreamReloadAborted() {
        isLocalStreamReloadPreparing = false
        isLocalStreamSwapPendingReady = false
        if (hasReportedBuffering) {
            reportReadyIfNeeded(syncPlayManager.state.value)
        }
    }

    fun getLiveExpectedPositionMs(): Long? {
        val state = syncPlayManager.state.value
        if (!state.isActive) return null
        val anchor = currentAnchor ?: return null
        val isGroupPlaying = state.activeGroup?.state == GroupStateType.PLAYING
        return anchor
            .computeLivePositionMsDouble(
                nowServerUtcMs = timeSync.nowPlaybackServerUtcMsDouble(),
                isGroupStatePlaying = isGroupPlaying,
            )
            .roundToLong()
    }

    fun getReloadTargetPositionMs(fallbackPosMs: Long): Long {
        val state = syncPlayManager.state.value
        if (!state.isActive) return fallbackPosMs
        if (state.activeGroup?.state == GroupStateType.WAITING) {
            return currentAnchor?.positionMs ?: fallbackPosMs
        }
        return getLiveExpectedPositionMs() ?: fallbackPosMs
    }

    fun shouldBePlaying(): Boolean {
        val state = syncPlayManager.state.value
        if (!state.isActive) return player.playWhenReady
        return !pausedForBackgroundInSyncPlay &&
            !isLocalStreamReloading &&
            awaitingInitialReadyForItem == null &&
            !hasReportedBuffering &&
            currentAnchor?.isPlaying == true &&
            state.activeGroup?.state == GroupStateType.PLAYING
    }

    /**
     * Server-authoritative play intent: dispatches `/SyncPlay/Unpause` and awaits server command.
     */
    fun onUserPlay() {
        val state = syncPlayManager.state.value
        if (!state.isActive) {
            player.play()
            return
        }
        scheduledCommandJob?.cancel()
        reloadResumeFallbackJob?.cancel()
        readyBufferWaitJob?.cancel()
        readyBufferWaitJob = null
        scope.launch {
            val playlistItemId = state.activePlaylistItemId
            if (
                state.activeGroup?.state == GroupStateType.WAITING &&
                    player.playbackState == Player.STATE_READY &&
                    !isLocalStreamReloading &&
                    !pausedForBackgroundInSyncPlay &&
                    playlistItemId != null &&
                    isLoadedMediaMatchingActiveSyncItem(state)
            ) {
                hasReportedBuffering = false
                if (awaitingInitialReadyForItem == playlistItemId) {
                    awaitingInitialReadyForItem = null
                }
                hasReportedReadyForCurrentWaiting = true
                val rawPosMs = safePlayerPositionMs()
                val anchor = currentAnchor
                val readyPosMs =
                    if (
                        callbacks.isTranscodingStream() &&
                            anchor != null &&
                            abs(rawPosMs - anchor.positionMs) <=
                                TRANSCODE_READY_POSITION_TOLERANCE_MS
                    ) {
                        anchor.positionMs
                    } else {
                        rawPosMs
                    }
                syncPlayManager.requestReady(
                    positionMs = readyPosMs,
                    isPlaying = false,
                    playlistItemId = playlistItemId,
                )
            }
            syncPlayManager.requestUnpause()
        }
    }

    /**
     * Server-authoritative pause intent: dispatches `/SyncPlay/Pause` and awaits server command.
     */
    fun onUserPause() {
        val state = syncPlayManager.state.value
        if (!state.isActive) {
            player.pause()
            return
        }
        pendingAutoUnpauseItemId = null
        scheduledCommandJob?.cancel()
        reloadResumeFallbackJob?.cancel()
        readyBufferWaitJob?.cancel()
        readyBufferWaitJob = null
        scope.launch { syncPlayManager.requestPause() }
    }

    fun onUserScrubbingChanged(scrubbing: Boolean) {
        isUserScrubbing = scrubbing
        if (scrubbing && syncPlayManager.state.value.isActive) {
            resetInternalSpeedToNormal()
        }
    }

    /** Server-authoritative seek intent: dispatches `/SyncPlay/Seek` and awaits server command. */
    fun onUserSeekImmediate(positionMs: Long) {
        pendingAutoUnpauseItemId = null
        seekDebounceJob?.cancel()
        scheduledCommandJob?.cancel()
        readyFallbackJob?.cancel()
        reloadResumeFallbackJob?.cancel()
        readyBufferWaitJob?.cancel()
        readyBufferWaitJob = null
        pendingDebouncedSeekTargetMs = null
        val clampedMs = positionMs.coerceAtLeast(0L)
        if (!syncPlayManager.state.value.isActive) {
            seekPlayerExact(clampedMs)
            return
        }
        scope.launch { syncPlayManager.requestSeek(clampedMs) }
    }

    /**
     * Debounces rapid relative double-tap seeks into a single server-authoritative
     * `/SyncPlay/Seek`.
     */
    fun onUserSeekDebounced(positionMs: Long) {
        val clampedMs = positionMs.coerceAtLeast(0L)
        if (!syncPlayManager.state.value.isActive) {
            seekPlayerExact(clampedMs)
            return
        }
        pendingAutoUnpauseItemId = null
        pendingDebouncedSeekTargetMs = clampedMs
        seekDebounceJob?.cancel()
        seekDebounceJob = scope.launch {
            delay(DOUBLE_TAP_SEEK_DEBOUNCE_MS.milliseconds)
            val targetMs = pendingDebouncedSeekTargetMs ?: return@launch
            pendingDebouncedSeekTargetMs = null
            syncPlayManager.requestSeek(targetMs)
        }
    }

    fun getEffectiveSeekBasePositionMs(): Long =
        pendingDebouncedSeekTargetMs ?: safePlayerPositionMs()

    fun onActivityBackgrounded() {
        if (!syncPlayManager.state.value.isActive) return
        pausedForBackgroundInSyncPlay = true
        scheduledCommandJob?.cancel()
        reloadResumeFallbackJob?.cancel()
        resetInternalSpeedToNormal()
        player.pause()
        syncPlayManager.setAppBackgrounded(true)
    }

    fun onActivityForegrounded() {
        if (!pausedForBackgroundInSyncPlay) return
        pausedForBackgroundInSyncPlay = false
        syncPlayManager.onAppForegrounded()
        syncPlayManager.setAppBackgrounded(false)
        if (syncPlayManager.state.value.isActive) {
            syncNow()
        }
    }

    private fun syncNow() {
        val state = syncPlayManager.state.value
        if (!state.isActive) return
        val expectedPosMs =
            getLiveExpectedPositionMs() ?: syncPlayManager.getLiveActiveGroupPositionMs() ?: return
        resetInternalSpeedToNormal()
        val nowElapsed = SystemClock.elapsedRealtime()
        lastSyncActionElapsedMs = nowElapsed
        if (abs(safePlayerPositionMs() - expectedPosMs) > SYNC_NOW_SEEK_TOLERANCE_MS) {
            lastSyncActionGraceMs = POST_SEEK_GRACE_MS
            activeDriftSeekExpiryElapsedMs = nowElapsed + DRIFT_SEEK_SUPPRESSION_WINDOW_MS
            seekPlayerExact(expectedPosMs)
        } else {
            lastSyncActionGraceMs = POST_UNPAUSE_NO_SEEK_GRACE_MS
        }
        val shouldPlay =
            !pausedForBackgroundInSyncPlay &&
                !isLocalStreamReloading &&
                currentAnchor?.isPlaying == true &&
                state.activeGroup?.state == GroupStateType.PLAYING
        if (shouldPlay) {
            player.play()
        } else {
            player.pause()
        }
    }

    private fun handleStateUpdate(state: SyncPlayState) {
        val isActive = state.isActive
        val justEntered = !wasSyncPlayActive && isActive
        val justExited = wasSyncPlayActive && !isActive
        val newGroupState = state.activeGroup?.state

        if (justEntered) {
            wasSyncPlayActive = true
            lastCommandEmittedAtMs = 0L
            lastQueueUpdateServerUtcMs = 0L
            currentAnchor = null
            hasReportedBuffering = false
            isSkipToSyncSeekInFlight = false
            isLocalStreamReloadPreparing = false
            isLocalStreamSwapPendingReady = false
            transcodeGraceExpiryElapsedMs = 0L
            pipBufferingGraceExpiryElapsedMs = 0L
            isUserScrubbing = false
            pendingDebouncedSeekTargetMs = null
            currentCorrectionMode = SyncPlayCorrectionMode.NONE
            lastAppliedSyncSpeed = null
            skipSeekTimeoutJob?.cancel()
            awaitingInitialReadyForItem = state.activePlaylistItemId
            hasReportedReadyForCurrentWaiting = false
            lastObservedWaitingSeq = 0L
            pausedForBackgroundInSyncPlay = false
            pausedForAudioFocusLossInSyncPlay = false
            lastObservedGroupState = null
            pendingAutoUnpauseItemId = null
            callbacks.onSyncPlaySessionEntered()
            startDriftLoop()

            val pendingUpdate = syncPlayManager.consumePendingPlayQueueUpdate()
            val media = state.activeGroupMedia
            val playerAlreadyInitialized =
                player.currentMediaItem != null || callbacks.hasInitializedPlayback()
            if (pendingUpdate != null) {
                if (playerAlreadyInitialized) {
                    handlePlayQueueUpdate(pendingUpdate)
                } else {
                    // PlayerScreen will invoke initializePlayer() on initial mount; seed anchor
                    // state without triggering a duplicate pre-mount load.
                    val activeEntry =
                        pendingUpdate.playlist.getOrNull(pendingUpdate.playingItemIndex)
                    if (activeEntry != null) {
                        currentAnchor =
                            SyncPlayPlaybackAnchor(
                                playlistItemId = activeEntry.playlistItemId.toKotlinUuid(),
                                positionMs =
                                    (pendingUpdate.startPositionTicks / SYNCPLAY_TICKS_PER_MS)
                                        .coerceAtLeast(0L),
                                serverUtcMs = pendingUpdate.lastUpdate.toEpochMilliSystemDefault(),
                                isPlaying = pendingUpdate.isPlaying,
                            )
                        awaitingInitialReadyForItem = activeEntry.playlistItemId.toKotlinUuid()
                        lastSyncActionElapsedMs = SystemClock.elapsedRealtime()
                        lastSyncActionGraceMs = POST_SEEK_GRACE_MS
                    }
                }
            } else if (media != null) {
                currentAnchor =
                    SyncPlayPlaybackAnchor(
                        playlistItemId = media.playlistItemId,
                        positionMs = media.groupPositionMs,
                        serverUtcMs = media.anchorServerUtcMs,
                        isPlaying = media.isGroupPlaying,
                    )
                if (
                    playerAlreadyInitialized &&
                        player.currentMediaItem?.mediaId != media.itemId.toString()
                ) {
                    val livePosMs = media.computeLivePositionMs(timeSync.nowPlaybackServerUtcMs())
                    awaitingInitialReadyForItem = media.playlistItemId
                    // Keep newly loaded media paused until Ready -> SendCommand(UNPAUSE)
                    // delivers the authoritative synchronized group anchor.
                    callbacks.loadSyncPlayMediaItem(media.itemId, livePosMs, autoPlay = false)
                } else {
                    awaitingInitialReadyForItem = media.playlistItemId
                    if (player.playbackState == Player.STATE_READY) {
                        reportReadyIfNeeded(state)
                    }
                }
            }
        } else if (justExited) {
            wasSyncPlayActive = false
            lastObservedGroupState = null
            cancelPlaybackTaskJobs()
            currentAnchor = null
            lastCommandEmittedAtMs = 0L
            lastQueueUpdateServerUtcMs = 0L
            currentCorrectionMode = SyncPlayCorrectionMode.NONE
            lastAppliedSyncSpeed = null
            isLocalStreamReloadPreparing = false
            isLocalStreamSwapPendingReady = false
            transcodeGraceExpiryElapsedMs = 0L
            pipBufferingGraceExpiryElapsedMs = 0L
            isSkipToSyncSeekInFlight = false
            isUserScrubbing = false
            hasReportedBuffering = false
            awaitingInitialReadyForItem = null
            hasReportedReadyForCurrentWaiting = false
            lastObservedWaitingSeq = 0L
            pausedForBackgroundInSyncPlay = false
            pausedForAudioFocusLossInSyncPlay = false
            pendingDebouncedSeekTargetMs = null
            pendingAutoUnpauseItemId = null
            isSyncSpeedOverrideActive = false
            callbacks.onSyncPlaySessionExited()
            return
        }

        if (!isActive) return

        val hasPrevious = state.playingItemIndex > 0
        val hasNext = state.playingItemIndex in 0 until (state.queue.size - 1)
        callbacks.onSyncPlayQueueChanged(hasPrevious = hasPrevious, hasNext = hasNext)

        if (
            newGroupState == GroupStateType.WAITING &&
                (lastObservedGroupState != GroupStateType.WAITING ||
                    state.waitingStateSeq != lastObservedWaitingSeq)
        ) {
            lastObservedWaitingSeq = state.waitingStateSeq
            hasReportedReadyForCurrentWaiting = false
            resetInternalSpeedToNormal()
            if (
                !pausedForBackgroundInSyncPlay &&
                    !isLocalStreamReloading &&
                    (player.isPlaying || player.playWhenReady)
            ) {
                Timber.d("SyncPlay: pausing local player while group enters WAITING")
                player.pause()
            }
            if (
                player.playbackState == Player.STATE_READY &&
                    !isLocalStreamReloading &&
                    readyBufferWaitJob?.isActive != true &&
                    isLoadedMediaMatchingActiveSyncItem(state)
            ) {
                reportReadyIfNeeded(state)
            }
            startWaitingReadyWatchdog()
        } else if (newGroupState != GroupStateType.WAITING) {
            waitingReadyWatchdogJob?.cancel()
            waitingReadyWatchdogJob = null
        }
        val autoUnpauseTarget = pendingAutoUnpauseItemId
        if (autoUnpauseTarget != null) {
            when {
                newGroupState == GroupStateType.PAUSED &&
                    state.activeMediaItemId == autoUnpauseTarget -> {
                    pendingAutoUnpauseItemId = null
                    scope.launch { syncPlayManager.requestUnpause() }
                }
                newGroupState == GroupStateType.PLAYING ||
                    newGroupState == GroupStateType.IDLE ||
                    state.activeMediaItemId != autoUnpauseTarget -> {
                    pendingAutoUnpauseItemId = null
                }
            }
        }
        lastObservedGroupState = newGroupState
    }

    private fun handlePlayQueueUpdate(update: PlayQueueUpdate) {
        scheduledCommandJob?.cancel()
        readyFallbackJob?.cancel()
        bufferingDebounceJob?.cancel()
        seekDebounceJob?.cancel()
        reloadResumeFallbackJob?.cancel()
        skipSeekTimeoutJob?.cancel()
        readyBufferWaitJob?.cancel()
        readyBufferWaitJob = null
        pendingDebouncedSeekTargetMs = null
        pendingAutoUnpauseItemId = null
        isSkipToSyncSeekInFlight = false

        val anchor = update.toActiveQueueAnchor()
        if (anchor == null) {
            currentAnchor = null
            resetInternalSpeedToNormal()
            player.pause()
            return
        }

        val startPosMs = anchor.startPositionMs
        val updateServerUtcMs = anchor.serverUtcMs
        lastQueueUpdateServerUtcMs = maxOf(lastQueueUpdateServerUtcMs, updateServerUtcMs)
        val elapsedMs =
            if (update.isPlaying) {
                (timeSync.nowPlaybackServerUtcMs() - updateServerUtcMs).coerceAtLeast(0L)
            } else {
                0L
            }
        val targetPosMs = (startPosMs + elapsedMs).coerceAtLeast(0L)

        currentAnchor =
            SyncPlayPlaybackAnchor(
                playlistItemId = anchor.playlistItemId,
                positionMs = startPosMs,
                serverUtcMs = updateServerUtcMs,
                isPlaying = update.isPlaying,
            )
        awaitingInitialReadyForItem = anchor.playlistItemId
        hasReportedReadyForCurrentWaiting = false
        hasReportedBuffering = false
        val nowElapsed = SystemClock.elapsedRealtime()
        lastSyncActionElapsedMs = nowElapsed
        lastSyncActionGraceMs = POST_SEEK_GRACE_MS
        resetInternalSpeedToNormal()

        val state = syncPlayManager.state.value
        val groupState = state.activeGroup?.state
        if (pausedForBackgroundInSyncPlay) {
            return
        }
        if (
            isLocalStreamReloading && player.currentMediaItem?.mediaId == anchor.itemId.toString()
        ) {
            return
        }

        val shouldPlay = update.isPlaying && groupState == GroupStateType.PLAYING

        if (player.currentMediaItem?.mediaId == anchor.itemId.toString()) {
            if (abs(safePlayerPositionMs() - targetPosMs) > SAME_ITEM_SEEK_TOLERANCE_MS) {
                activeDriftSeekExpiryElapsedMs = nowElapsed + DRIFT_SEEK_SUPPRESSION_WINDOW_MS
                seekPlayerExact(targetPosMs)
            }
            if (shouldPlay) {
                player.play()
            } else if (!update.isPlaying || groupState == GroupStateType.WAITING) {
                player.pause()
            }
            if (player.playbackState == Player.STATE_READY && !isLocalStreamReloading) {
                reportReadyIfNeeded(syncPlayManager.state.value)
            }
        } else {
            // Keep newly loaded item paused until Ready -> SendCommand(UNPAUSE) aligns start.
            callbacks.loadSyncPlayMediaItem(
                itemId = anchor.itemId,
                startPositionMs = targetPosMs,
                autoPlay = false,
            )
        }
    }

    private fun handleSendCommand(envelope: SyncPlayCommandEnvelope) {
        val command = envelope.command
        val state = syncPlayManager.state.value
        val activeGroupId = state.activeGroup?.groupId ?: return
        if (command.groupId.toKotlinUuid() != activeGroupId) return

        val emittedAtMs = command.emittedAt.toEpochMilliSystemDefault()
        val activePlaylistItemId = state.activePlaylistItemId
        if (
            command.command != SendCommandType.STOP &&
                activePlaylistItemId != null &&
                command.playlistItemId.toKotlinUuid() != activePlaylistItemId
        ) {
            val isInQueue =
                state.queue.any { it.playlistItemId == command.playlistItemId.toKotlinUuid() }
            val isOlderThanActiveQueue =
                lastQueueUpdateServerUtcMs > 0L &&
                    emittedAtMs < lastQueueUpdateServerUtcMs - STALE_COMMAND_TOLERANCE_MS
            if (!isInQueue || isOlderThanActiveQueue) {
                return
            }
        }

        if (emittedAtMs < lastCommandEmittedAtMs - STALE_COMMAND_TOLERANCE_MS) {
            Timber.d(
                "Ignoring stale SyncPlay command %s (%d < %d)",
                command.command,
                emittedAtMs,
                lastCommandEmittedAtMs,
            )
            return
        }
        lastCommandEmittedAtMs = maxOf(lastCommandEmittedAtMs, emittedAtMs)

        val whenServerMs = command.`when`.toEpochMilliSystemDefault()
        val delayMs = whenServerMs - timeSync.nowPlaybackServerUtcMs()
        val basePosMs = command.positionTicks?.div(SYNCPLAY_TICKS_PER_MS)?.coerceAtLeast(0L)
        val currentPosMs = safePlayerPositionMs()
        val nowElapsed = SystemClock.elapsedRealtime()

        scheduledCommandJob?.cancel()
        readyFallbackJob?.cancel()
        reloadResumeFallbackJob?.cancel()
        resetInternalSpeedToNormal()

        Timber.d(
            "SyncPlay: SendCommand type=%s delayMs=%d targetPosMs=%s currentPosMs=%d",
            command.command,
            delayMs,
            basePosMs,
            currentPosMs,
        )

        when (command.command) {
            SendCommandType.UNPAUSE -> {
                hasReportedBuffering = false
                hasReportedReadyForCurrentWaiting = false
                if (awaitingInitialReadyForItem == command.playlistItemId.toKotlinUuid()) {
                    awaitingInitialReadyForItem = null
                }
                val anchorPosMs = basePosMs ?: currentPosMs
                currentAnchor =
                    SyncPlayPlaybackAnchor(
                        playlistItemId = command.playlistItemId.toKotlinUuid(),
                        positionMs = anchorPosMs,
                        serverUtcMs = whenServerMs,
                        isPlaying = true,
                    )
                lastSyncActionElapsedMs = nowElapsed
                if (pausedForBackgroundInSyncPlay || isLocalStreamReloading) {
                    return
                }

                val isTranscoding = callbacks.isTranscodingStream()
                val preUnpauseToleranceMs =
                    if (isTranscoding) {
                        TRANSCODE_COMMAND_SEEK_TOLERANCE_MS
                    } else {
                        PRE_UNPAUSE_SEEK_TOLERANCE_MS
                    }
                val lateCommandToleranceMs =
                    if (isTranscoding) {
                        TRANSCODE_COMMAND_SEEK_TOLERANCE_MS
                    } else {
                        LATE_COMMAND_SEEK_TOLERANCE_MS
                    }

                if (delayMs in SCHEDULE_MIN_DELAY_MS..SCHEDULE_MAX_UNPAUSE_DELAY_MS) {
                    val preUnpauseTargetMs = basePosMs?.takeIf {
                        abs(currentPosMs - it) > preUnpauseToleranceMs
                    }
                    val didSeekPreUnpause = preUnpauseTargetMs != null
                    if (preUnpauseTargetMs != null) {
                        if (player.isPlaying) {
                            player.pause()
                        }
                        activeDriftSeekExpiryElapsedMs =
                            SystemClock.elapsedRealtime() + DRIFT_SEEK_SUPPRESSION_WINDOW_MS
                        seekPlayerExact(preUnpauseTargetMs)
                    }
                    scheduledCommandJob = scope.launch {
                        val remainingMs =
                            (whenServerMs - timeSync.nowPlaybackServerUtcMs()).coerceAtLeast(0L)
                        if (remainingMs > 0L) {
                            delay(remainingMs.milliseconds)
                        }
                        val latest = syncPlayManager.state.value
                        if (
                            !pausedForBackgroundInSyncPlay &&
                                !isLocalStreamReloading &&
                                latest.isActive
                        ) {
                            lastSyncActionElapsedMs = SystemClock.elapsedRealtime()
                            lastSyncActionGraceMs =
                                if (didSeekPreUnpause) {
                                    POST_SEEK_GRACE_MS
                                } else {
                                    POST_UNPAUSE_NO_SEEK_GRACE_MS
                                }
                            player.play()
                        }
                    }
                } else {
                    val lateMs = if (delayMs < 0L) -delayMs else 0L
                    val compensatedPosMs = (anchorPosMs + lateMs).coerceAtLeast(0L)
                    val didSeekLate = abs(currentPosMs - compensatedPosMs) > lateCommandToleranceMs
                    if (didSeekLate) {
                        activeDriftSeekExpiryElapsedMs =
                            SystemClock.elapsedRealtime() + DRIFT_SEEK_SUPPRESSION_WINDOW_MS
                        seekPlayerExact(compensatedPosMs)
                    }
                    lastSyncActionElapsedMs = SystemClock.elapsedRealtime()
                    lastSyncActionGraceMs =
                        if (didSeekLate) {
                            POST_SEEK_GRACE_MS
                        } else {
                            POST_UNPAUSE_NO_SEEK_GRACE_MS
                        }
                    player.play()
                }
            }
            SendCommandType.PAUSE -> {
                val anchorPosMs = basePosMs ?: currentPosMs
                currentAnchor =
                    SyncPlayPlaybackAnchor(
                        playlistItemId = command.playlistItemId.toKotlinUuid(),
                        positionMs = anchorPosMs,
                        serverUtcMs = whenServerMs,
                        isPlaying = false,
                    )
                lastSyncActionElapsedMs = nowElapsed
                lastSyncActionGraceMs = POST_SEEK_GRACE_MS
                if (pausedForBackgroundInSyncPlay || isLocalStreamReloading) return

                if (delayMs in SCHEDULE_MIN_DELAY_MS..SCHEDULE_MAX_PAUSE_DELAY_MS) {
                    scheduledCommandJob = scope.launch {
                        val remainingMs =
                            (whenServerMs - timeSync.nowPlaybackServerUtcMs()).coerceAtLeast(0L)
                        if (remainingMs > 0L) {
                            delay(remainingMs.milliseconds)
                        }
                        val latest = syncPlayManager.state.value
                        if (
                            latest.isActive &&
                                !pausedForBackgroundInSyncPlay &&
                                !isLocalStreamReloading
                        ) {
                            applyLocalPauseAndAlign(basePosMs)
                        }
                    }
                } else {
                    applyLocalPauseAndAlign(basePosMs)
                }
            }
            SendCommandType.SEEK -> {
                val targetPosMs = basePosMs ?: currentPosMs
                currentAnchor =
                    SyncPlayPlaybackAnchor(
                        playlistItemId = command.playlistItemId.toKotlinUuid(),
                        positionMs = targetPosMs,
                        serverUtcMs = whenServerMs,
                        isPlaying = false,
                    )
                if (pausedForBackgroundInSyncPlay || isLocalStreamReloading) return

                player.pause()
                awaitingInitialReadyForItem = command.playlistItemId.toKotlinUuid()
                hasReportedReadyForCurrentWaiting = false
                lastSyncActionElapsedMs = nowElapsed
                lastSyncActionGraceMs = POST_SEEK_GRACE_MS
                val seekNoopToleranceMs =
                    if (callbacks.isTranscodingStream()) {
                        TRANSCODE_SEEK_NOOP_TOLERANCE_MS
                    } else {
                        DIRECT_PLAY_SEEK_NOOP_TOLERANCE_MS
                    }
                if (abs(currentPosMs - targetPosMs) <= seekNoopToleranceMs) {
                    if (player.playbackState == Player.STATE_READY) {
                        reportReadyIfNeeded(state, force = true)
                    } else {
                        scheduleSeekReadyFallback()
                    }
                } else {
                    activeDriftSeekExpiryElapsedMs = nowElapsed + DRIFT_SEEK_SUPPRESSION_WINDOW_MS
                    seekPlayerExact(targetPosMs)
                    scheduleSeekReadyFallback()
                }
            }
            SendCommandType.STOP -> {
                currentAnchor = null
                hasReportedBuffering = false
                hasReportedReadyForCurrentWaiting = false
                awaitingInitialReadyForItem = null
                lastSyncActionElapsedMs = nowElapsed
                player.pause()
            }
        }
    }

    private fun scheduleSeekReadyFallback() {
        readyFallbackJob?.cancel()
        readyFallbackJob = scope.launch {
            delay(SEEK_READY_FALLBACK_DELAY_MS.milliseconds)
            val latestState = syncPlayManager.state.value
            if (
                latestState.isActive &&
                    !pausedForBackgroundInSyncPlay &&
                    player.playbackState == Player.STATE_READY &&
                    !isLocalStreamReloading &&
                    readyBufferWaitJob?.isActive != true
            ) {
                reportReadyIfNeeded(latestState)
            }
        }
    }

    private fun applyLocalPauseAndAlign(targetPosMs: Long?) {
        lastSyncActionElapsedMs = SystemClock.elapsedRealtime()
        lastSyncActionGraceMs = POST_SEEK_GRACE_MS
        player.pause()
        val alignToleranceMs =
            if (callbacks.isTranscodingStream()) {
                TRANSCODE_COMMAND_SEEK_TOLERANCE_MS
            } else {
                LATE_COMMAND_SEEK_TOLERANCE_MS
            }
        if (targetPosMs != null && abs(safePlayerPositionMs() - targetPosMs) > alignToleranceMs) {
            activeDriftSeekExpiryElapsedMs =
                SystemClock.elapsedRealtime() + DRIFT_SEEK_SUPPRESSION_WINDOW_MS
            seekPlayerExact(targetPosMs)
        }
    }

    private fun startDriftLoop() {
        driftLoopJob?.cancel()
        driftLoopJob = scope.launch {
            while (isActive) {
                delay(DRIFT_CHECK_INTERVAL_MS.milliseconds)
                evaluateDrift()
            }
        }
    }

    private fun evaluateDrift() {
        val state = syncPlayManager.state.value
        val anchor = currentAnchor
        if (
            !state.isActive ||
                anchor == null ||
                !anchor.isPlaying ||
                state.activeGroup?.state != GroupStateType.PLAYING ||
                !player.isPlaying ||
                player.playbackState != Player.STATE_READY ||
                isUserScrubbing ||
                pendingDebouncedSeekTargetMs != null ||
                isLocalStreamReloading ||
                hasReportedBuffering ||
                isSkipToSyncSeekInFlight ||
                pausedForBackgroundInSyncPlay
        ) {
            if (isSyncSpeedOverrideActive && !isUserScrubbing) {
                resetInternalSpeedToNormal()
            }
            if (currentCorrectionMode != SyncPlayCorrectionMode.NONE) {
                currentCorrectionMode = SyncPlayCorrectionMode.NONE
                syncPlayManager.updateDriftTelemetry(
                    driftMs = 0.0,
                    mode = SyncPlayCorrectionMode.NONE,
                    playbackSpeed = 1.0f,
                )
            }
            return
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val isTranscoding = callbacks.isTranscodingStream()
        if (nowElapsed < transcodeGraceExpiryElapsedMs) {
            return
        }
        val effectiveGraceMs =
            if (isTranscoding) {
                maxOf(lastSyncActionGraceMs, TRANSCODE_POST_SEEK_GRACE_MS)
            } else {
                lastSyncActionGraceMs
            }
        if (nowElapsed - lastSyncActionElapsedMs < effectiveGraceMs) {
            return
        }

        val actualPosMs = player.currentPosition
        if (actualPosMs < 0L) return

        // Match Jellyfin Web: expectedPos - actualPos (positive = behind server -> speed > 1.0x).
        val expectedPosMsDouble =
            anchor.computeLivePositionMsDouble(
                nowServerUtcMs = timeSync.nowPlaybackServerUtcMsDouble(),
                isGroupStatePlaying = true,
            )
        val timeDiffMs = expectedPosMsDouble - actualPosMs.toDouble()
        val absDiffMs = abs(timeDiffMs)

        val config = state.timingConfig
        if (!config.enableSyncCorrection) {
            resetInternalSpeedToNormal()
            currentCorrectionMode = SyncPlayCorrectionMode.NONE
            syncPlayManager.updateDriftTelemetry(
                driftMs = timeDiffMs,
                mode = SyncPlayCorrectionMode.NONE,
                playbackSpeed = 1.0f,
            )
            return
        }

        val minDelaySpeedMs = config.minDelaySpeedToSyncMs.coerceAtLeast(5L).toDouble()
        val maxDelaySpeedMs =
            config.maxDelaySpeedToSyncMs
                .coerceAtLeast(config.minDelaySpeedToSyncMs.coerceAtLeast(5L))
                .toDouble()
        val minDelaySkipMs = config.minDelaySkipToSyncMs.coerceAtLeast(100L).toDouble()
        val effectiveMaxDelaySpeedMs =
            if (isTranscoding) {
                maxOf(maxDelaySpeedMs, TRANSCODE_MIN_SKIP_THRESHOLD_MS)
            } else {
                maxDelaySpeedMs
            }
        val effectiveMinDelaySkipMs =
            if (isTranscoding) {
                maxOf(minDelaySkipMs, TRANSCODE_MIN_SKIP_THRESHOLD_MS)
            } else {
                minDelaySkipMs
            }
        val deadbandExitMs = (minDelaySpeedMs * 0.3).coerceIn(2.5, 10.0)
        val maxSpeedDelta = config.maxSpeedAdjustment.coerceIn(0.01f, 0.5f)
        val speedDurationMs = config.speedToSyncDurationMs.coerceAtLeast(250L).toDouble()

        if (config.enableSpeedToSync) {
            val enterOrStayInDeadband =
                if (currentCorrectionMode == SyncPlayCorrectionMode.SPEED_TO_SYNC) {
                    absDiffMs < deadbandExitMs
                } else {
                    absDiffMs < minDelaySpeedMs
                }

            when {
                enterOrStayInDeadband -> {
                    resetInternalSpeedToNormal()
                    currentCorrectionMode = SyncPlayCorrectionMode.NONE
                    syncPlayManager.updateDriftTelemetry(
                        driftMs = timeDiffMs,
                        mode = SyncPlayCorrectionMode.NONE,
                        playbackSpeed = 1.0f,
                    )
                }
                absDiffMs <= effectiveMaxDelaySpeedMs -> {
                    val targetSpeed =
                        (1.0 + timeDiffMs / speedDurationMs)
                            .toFloat()
                            .coerceIn(1f - maxSpeedDelta, 1f + maxSpeedDelta)
                    applyInternalSyncSpeed(targetSpeed)
                    currentCorrectionMode = SyncPlayCorrectionMode.SPEED_TO_SYNC
                    syncPlayManager.updateDriftTelemetry(
                        driftMs = timeDiffMs,
                        mode = SyncPlayCorrectionMode.SPEED_TO_SYNC,
                        playbackSpeed = targetSpeed,
                    )
                }
                config.enableSkipToSync -> {
                    performSkipToSync(
                        expectedPosMs = expectedPosMsDouble.roundToLong(),
                        driftMs = timeDiffMs,
                        nowElapsed = nowElapsed,
                    )
                }
                else -> {
                    resetInternalSpeedToNormal()
                    currentCorrectionMode = SyncPlayCorrectionMode.NONE
                    syncPlayManager.updateDriftTelemetry(
                        driftMs = timeDiffMs,
                        mode = SyncPlayCorrectionMode.NONE,
                        playbackSpeed = 1.0f,
                    )
                }
            }
        } else {
            resetInternalSpeedToNormal()
            if (config.enableSkipToSync && absDiffMs >= effectiveMinDelaySkipMs) {
                performSkipToSync(
                    expectedPosMs = expectedPosMsDouble.roundToLong(),
                    driftMs = timeDiffMs,
                    nowElapsed = nowElapsed,
                )
            } else {
                currentCorrectionMode = SyncPlayCorrectionMode.NONE
                syncPlayManager.updateDriftTelemetry(
                    driftMs = timeDiffMs,
                    mode = SyncPlayCorrectionMode.NONE,
                    playbackSpeed = 1.0f,
                )
            }
        }
    }

    private fun performSkipToSync(expectedPosMs: Long, driftMs: Double, nowElapsed: Long) {
        resetInternalSpeedToNormal()
        currentCorrectionMode = SyncPlayCorrectionMode.SKIP_TO_SYNC
        syncPlayManager.updateDriftTelemetry(
            driftMs = driftMs,
            mode = SyncPlayCorrectionMode.SKIP_TO_SYNC,
            playbackSpeed = 1.0f,
        )

        val cooldownMs =
            if (callbacks.isTranscodingStream()) {
                MIN_SKIP_COOLDOWN_TRANSCODE_MS
            } else {
                MIN_SKIP_COOLDOWN_MS
            }
        if (nowElapsed - lastSkipToSyncElapsedMs >= cooldownMs) {
            val seekLatencyMs =
                if (callbacks.isTranscodingStream()) {
                    SEEK_LATENCY_TRANSCODE_MS
                } else {
                    SEEK_LATENCY_DIRECT_PLAY_MS
                }
            val targetPosMs = (expectedPosMs + seekLatencyMs).coerceAtLeast(0L)
            isSkipToSyncSeekInFlight = true
            skipSeekTimeoutJob?.cancel()
            skipSeekTimeoutJob = scope.launch {
                delay(SKIP_SEEK_SAFETY_TIMEOUT_MS.milliseconds)
                isSkipToSyncSeekInFlight = false
            }
            lastSkipToSyncElapsedMs = nowElapsed
            lastSyncActionElapsedMs = nowElapsed
            lastSyncActionGraceMs = POST_SEEK_GRACE_MS
            activeDriftSeekExpiryElapsedMs = nowElapsed + DRIFT_SEEK_SUPPRESSION_WINDOW_MS
            seekPlayerExact(targetPosMs)
            syncPlayManager.notifySkipToSync()
        }
    }

    private fun catchUpToLiveAnchorIfPlaying() {
        val state = syncPlayManager.state.value
        if (!state.isActive || pausedForBackgroundInSyncPlay) return
        val expectedPosMs = getLiveExpectedPositionMs() ?: return
        val shouldPlay =
            currentAnchor?.isPlaying == true && state.activeGroup?.state == GroupStateType.PLAYING
        if (abs(safePlayerPositionMs() - expectedPosMs) > LATE_COMMAND_SEEK_TOLERANCE_MS) {
            val nowElapsed = SystemClock.elapsedRealtime()
            lastSyncActionElapsedMs = nowElapsed
            lastSyncActionGraceMs = POST_SEEK_GRACE_MS
            activeDriftSeekExpiryElapsedMs = nowElapsed + DRIFT_SEEK_SUPPRESSION_WINDOW_MS
            seekPlayerExact(expectedPosMs)
        }
        if (shouldPlay && !player.isPlaying) {
            player.play()
        }
    }

    private fun hasSufficientTranscodeBuffer(): Boolean {
        val bufferedMs = player.totalBufferedDuration.coerceAtLeast(0L)
        if (bufferedMs >= TRANSCODE_MIN_READY_BUFFER_MS) return true
        val durationMs = player.duration
        if (durationMs > 0L) {
            val remainingToEndMs = (durationMs - safePlayerPositionMs()).coerceAtLeast(0L)
            if (
                remainingToEndMs <= TRANSCODE_MIN_READY_BUFFER_MS + 1_000L && bufferedMs >= 1_000L
            ) {
                return true
            }
        }
        return false
    }

    private fun scheduleTranscodeBufferWaitThen(onReady: () -> Unit) {
        readyBufferWaitJob?.cancel()
        readyBufferWaitJob = scope.launch {
            val startElapsed = SystemClock.elapsedRealtime()
            while (isActive) {
                val latest = syncPlayManager.state.value
                if (
                    !latest.isActive ||
                        pausedForBackgroundInSyncPlay ||
                        player.playbackState != Player.STATE_READY
                ) {
                    readyBufferWaitJob = null
                    return@launch
                }
                val timedOut =
                    SystemClock.elapsedRealtime() - startElapsed >=
                        TRANSCODE_READY_BUFFER_WAIT_TIMEOUT_MS
                if (hasSufficientTranscodeBuffer() || timedOut) {
                    readyBufferWaitJob = null
                    onReady()
                    return@launch
                }
                delay(TRANSCODE_BUFFER_POLL_INTERVAL_MS.milliseconds)
            }
        }
    }

    private fun completeLocalStreamSwapReady() {
        isLocalStreamSwapPendingReady = false
        val readyElapsed = SystemClock.elapsedRealtime()
        lastSyncActionElapsedMs = readyElapsed
        lastSyncActionGraceMs = POST_SEEK_GRACE_MS
        if (callbacks.isTranscodingStream()) {
            transcodeGraceExpiryElapsedMs = readyElapsed + TRANSCODE_POST_RELOAD_GRACE_MS
        }
        val latest = syncPlayManager.state.value
        if (
            latest.activeGroup?.state == GroupStateType.PLAYING && currentAnchor?.isPlaying == true
        ) {
            if (hasReportedBuffering) {
                reportReadyIfNeeded(latest)
            }
            catchUpToLiveAnchorIfPlaying()
        } else if (hasReportedBuffering || latest.activeGroup?.state == GroupStateType.WAITING) {
            reportReadyIfNeeded(latest)
            reloadResumeFallbackJob?.cancel()
            reloadResumeFallbackJob = scope.launch {
                delay(RELOAD_RESUME_FALLBACK_DELAY_MS.milliseconds)
                val latestAfterDelay = syncPlayManager.state.value
                if (
                    latestAfterDelay.isActive &&
                        !pausedForBackgroundInSyncPlay &&
                        latestAfterDelay.activeGroup?.state == GroupStateType.PLAYING &&
                        currentAnchor?.isPlaying == true &&
                        player.playbackState == Player.STATE_READY &&
                        !player.isPlaying
                ) {
                    player.play()
                }
            }
        } else {
            catchUpToLiveAnchorIfPlaying()
        }
    }

    private fun reportReadyIfNeeded(state: SyncPlayState, force: Boolean = false) {
        if (!state.isActive || isLocalStreamReloading || pausedForBackgroundInSyncPlay) {
            return
        }
        if (!force && readyBufferWaitJob?.isActive == true) return
        if (player.playbackState != Player.STATE_READY) return
        if (!isLoadedMediaMatchingActiveSyncItem(state)) return
        val playlistItemId = state.activePlaylistItemId ?: return
        val isWaiting = state.activeGroup?.state == GroupStateType.WAITING
        val needsReady =
            force ||
                hasReportedBuffering ||
                awaitingInitialReadyForItem == playlistItemId ||
                (isWaiting && !hasReportedReadyForCurrentWaiting)
        if (!needsReady) return

        val isInitialReady = awaitingInitialReadyForItem == playlistItemId
        val wasBuffering = hasReportedBuffering
        hasReportedBuffering = false
        if (isInitialReady) {
            awaitingInitialReadyForItem = null
        }
        hasReportedReadyForCurrentWaiting = true

        if ((isWaiting || wasBuffering) && (player.isPlaying || player.playWhenReady)) {
            resetInternalSpeedToNormal()
            player.pause()
        }

        // Report paused while waiting, buffering, or locally paused so Jellyfin's
        // WaitingGroupState broadcasts Unpause to AllGroup instead of AllExceptCurrentSession.
        val isPlayingForReport =
            if (isWaiting || wasBuffering || !player.isPlaying) {
                false
            } else {
                true
            }
        val rawPosMs = safePlayerPositionMs()
        val anchor = currentAnchor
        val posMs =
            if (
                isWaiting &&
                    callbacks.isTranscodingStream() &&
                    anchor != null &&
                    abs(rawPosMs - anchor.positionMs) <= TRANSCODE_READY_POSITION_TOLERANCE_MS
            ) {
                anchor.positionMs
            } else {
                rawPosMs
            }
        Timber.d(
            "SyncPlay: sending Ready posMs=%d isPlaying=%b isWaiting=%b isInitialReady=%b wasBuffering=%b playlistItemId=%s",
            posMs,
            isPlayingForReport,
            isWaiting,
            isInitialReady,
            wasBuffering,
            playlistItemId,
        )
        scope.launch {
            syncPlayManager.requestReady(
                positionMs = posMs,
                isPlaying = isPlayingForReport,
                playlistItemId = playlistItemId,
            )
            maybeTriggerInitiatedQueueAutoUnpause(state)
        }
    }

    private suspend fun maybeTriggerInitiatedQueueAutoUnpause(state: SyncPlayState) {
        val activeItemId = state.activeMediaItemId ?: return
        if (!syncPlayManager.consumeInitiatedQueueAutoUnpause(activeItemId)) return
        when (state.activeGroup?.state) {
            GroupStateType.PAUSED -> syncPlayManager.requestUnpause()
            GroupStateType.WAITING -> pendingAutoUnpauseItemId = activeItemId
            else -> Unit
        }
    }

    private fun startWaitingReadyWatchdog() {
        waitingReadyWatchdogJob?.cancel()
        waitingReadyWatchdogJob = scope.launch {
            repeat(MAX_WAITING_READY_RETRIES) {
                delay(WAITING_READY_RETRY_INTERVAL_MS.milliseconds)
                val latest = syncPlayManager.state.value
                if (!latest.isActive || latest.activeGroup?.state != GroupStateType.WAITING) {
                    return@launch
                }
                if (
                    player.playbackState == Player.STATE_READY &&
                        !isLocalStreamReloading &&
                        readyBufferWaitJob?.isActive != true &&
                        !pausedForBackgroundInSyncPlay &&
                        isLoadedMediaMatchingActiveSyncItem(latest)
                ) {
                    reportReadyIfNeeded(latest, force = true)
                }
            }
        }
    }

    private fun applyInternalSyncSpeed(speed: Float) {
        isSyncSpeedOverrideActive = true
        val currentTarget = lastAppliedSyncSpeed ?: player.playbackParameters.speed
        if (abs(currentTarget - speed) > SPEED_EPSILON) {
            lastAppliedSyncSpeed = speed
            player.setPlaybackSpeed(speed)
        }
    }

    private fun resetInternalSpeedToNormal() {
        val currentTarget = lastAppliedSyncSpeed ?: player.playbackParameters.speed
        if (
            isSyncSpeedOverrideActive ||
                abs(currentTarget - 1f) > SPEED_EPSILON ||
                abs(player.playbackParameters.speed - 1f) > SPEED_EPSILON
        ) {
            isSyncSpeedOverrideActive = true
            lastAppliedSyncSpeed = 1f
            player.setPlaybackSpeed(1f)
        }
        isSyncSpeedOverrideActive = false
        if (currentCorrectionMode == SyncPlayCorrectionMode.SPEED_TO_SYNC) {
            currentCorrectionMode = SyncPlayCorrectionMode.NONE
        }
    }

    private fun seekPlayerExact(positionMs: Long) {
        val clampedMs = positionMs.coerceAtLeast(0L)
        when (player) {
            is MPVPlayer -> player.seekToExact(clampedMs)
            is ExoPlayer -> {
                player.setSeekParameters(SeekParameters.EXACT)
                player.seekTo(clampedMs)
            }
            else -> player.seekTo(clampedMs)
        }
    }

    private fun safePlayerPositionMs(): Long {
        val pos = player.currentPosition
        return if (pos < 0L) 0L else pos
    }

    private fun isLoadedMediaMatchingActiveSyncItem(state: SyncPlayState): Boolean {
        val activeMediaId = state.activeMediaItemId?.toString() ?: return false
        return player.currentMediaItem?.mediaId == activeMediaId
    }

    private fun cancelPlaybackTaskJobs() {
        scheduledCommandJob?.cancel()
        scheduledCommandJob = null
        driftLoopJob?.cancel()
        driftLoopJob = null
        bufferingDebounceJob?.cancel()
        bufferingDebounceJob = null
        seekDebounceJob?.cancel()
        seekDebounceJob = null
        readyFallbackJob?.cancel()
        readyFallbackJob = null
        reloadResumeFallbackJob?.cancel()
        reloadResumeFallbackJob = null
        skipSeekTimeoutJob?.cancel()
        skipSeekTimeoutJob = null
        waitingReadyWatchdogJob?.cancel()
        waitingReadyWatchdogJob = null
        readyBufferWaitJob?.cancel()
        readyBufferWaitJob = null
    }

    companion object {
        private const val SCHEDULE_MIN_DELAY_MS = 16L
        private const val SCHEDULE_MAX_UNPAUSE_DELAY_MS = 10_000L
        private const val SCHEDULE_MAX_PAUSE_DELAY_MS = 1_000L
        private const val STALE_COMMAND_TOLERANCE_MS = 50L
        private const val PRE_UNPAUSE_SEEK_TOLERANCE_MS = 250L
        private const val LATE_COMMAND_SEEK_TOLERANCE_MS = 250L
        private const val TRANSCODE_COMMAND_SEEK_TOLERANCE_MS = 1_500L
        private const val DIRECT_PLAY_SEEK_NOOP_TOLERANCE_MS = 150L
        private const val TRANSCODE_SEEK_NOOP_TOLERANCE_MS = 3_500L
        private const val TRANSCODE_READY_POSITION_TOLERANCE_MS = 3_500L
        private const val SAME_ITEM_SEEK_TOLERANCE_MS = 500L
        private const val SYNC_NOW_SEEK_TOLERANCE_MS = 150L

        private const val DRIFT_CHECK_INTERVAL_MS = 200L
        private const val POST_SEEK_GRACE_MS = 1_500L
        private const val POST_UNPAUSE_NO_SEEK_GRACE_MS = 400L
        private const val TRANSCODE_POST_SEEK_GRACE_MS = 2_500L
        private const val TRANSCODE_POST_RELOAD_GRACE_MS = 3_000L
        private const val TRANSCODE_MIN_SKIP_THRESHOLD_MS = 2_500.0
        private const val MIN_SKIP_COOLDOWN_MS = 3_000L
        private const val MIN_SKIP_COOLDOWN_TRANSCODE_MS = 6_000L
        private const val SKIP_SEEK_SAFETY_TIMEOUT_MS = 2_500L
        private const val SEEK_LATENCY_DIRECT_PLAY_MS = 150L
        private const val SEEK_LATENCY_TRANSCODE_MS = 300L
        private const val DRIFT_SEEK_SUPPRESSION_WINDOW_MS = 800L

        private const val BUFFERING_REPORT_DEBOUNCE_MS = 400L
        private const val TRANSCODE_BUFFERING_REPORT_DEBOUNCE_MS = 1_200L
        private const val TRANSCODE_MIN_READY_BUFFER_MS = 5_000L
        private const val TRANSCODE_READY_BUFFER_WAIT_TIMEOUT_MS = 6_000L
        private const val TRANSCODE_BUFFER_POLL_INTERVAL_MS = 200L
        private const val SKIP_BUFFERING_REPORT_DELAY_MS = 900L
        private const val PIP_BUFFERING_GRACE_MS = 1_200L
        private const val DOUBLE_TAP_SEEK_DEBOUNCE_MS = 350L
        private const val SEEK_READY_FALLBACK_DELAY_MS = 150L
        private const val RELOAD_RESUME_FALLBACK_DELAY_MS = 1_800L
        private const val WAITING_READY_RETRY_INTERVAL_MS = 4_000L
        private const val MAX_WAITING_READY_RETRIES = 4
        private const val SPEED_EPSILON = 0.0015f
    }
}
