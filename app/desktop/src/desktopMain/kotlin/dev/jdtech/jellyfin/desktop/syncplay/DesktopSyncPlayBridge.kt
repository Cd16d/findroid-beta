package dev.jdtech.jellyfin.desktop.syncplay

import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.monotonicMillis
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerController
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.core.syncplay.SYNCPLAY_TICKS_PER_MS
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCommandEnvelope
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCorrectionMode
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayPlaybackAnchor
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeSync
import dev.jdtech.jellyfin.player.core.syncplay.toActiveQueueAnchor
import dev.jdtech.jellyfin.player.core.syncplay.toEpochMilliSystemDefault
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

/**
 * Connects the shared server-authoritative [SyncPlayManager] to a desktop [PlayerController].
 *
 * When a SyncPlay group is active, local play/pause/seek/track intents dispatch REST commands to
 * the server and the local player reacts strictly to incoming scheduled `SendCommand` and
 * `PlayQueueUpdate` events. Drift correction applies proportional speed-to-sync or hard
 * skip-to-sync according to [SyncPlayState.timingConfig].
 */
class DesktopSyncPlayBridge(
    private val controller: PlayerController,
    private val syncPlayManager: SyncPlayManager,
    private val timeSync: SyncPlayTimeSync,
    private val scope: CoroutineScope,
    private val onLoadGroupItem: (itemId: Uuid, startPositionMs: Long) -> Unit = { _, _ -> },
    private val onClosePlayer: () -> Unit = {},
) {
    private var currentAnchor: SyncPlayPlaybackAnchor? = null
    private var lastAppliedSyncSpeed: Float? = null
    private var lastSyncActionElapsedMs: Long = 0L
    private var lastSkipToSyncElapsedMs: Long = 0L
    private var hasReportedBuffering: Boolean = false
    private var hasReportedReadyForCurrentWaiting: Boolean = false
    private var lastObservedWaitingSeq: Long = 0L
    private var lastObservedGroupState: GroupStateType? = null
    private var wasSyncPlayActive: Boolean = false

    private var stateCollectJob: Job? = null
    private var commandCollectJob: Job? = null
    private var queueCollectJob: Job? = null
    private var playerStateCollectJob: Job? = null
    private var scheduledCommandJob: Job? = null
    private var bufferingDebounceJob: Job? = null
    private var driftLoopJob: Job? = null

    fun attach() {
        if (stateCollectJob?.isActive == true) return
        Logger.d(TAG, "Attaching DesktopSyncPlayBridge")
        syncPlayManager.setPlayerAttached(true)

        stateCollectJob = scope.launch {
            syncPlayManager.state.collect { state -> handleSyncPlayState(state) }
        }
        commandCollectJob = scope.launch {
            syncPlayManager.commands.collect { envelope -> handleSendCommand(envelope) }
        }
        queueCollectJob = scope.launch {
            syncPlayManager.queueUpdates.collect { update -> handlePlayQueueUpdate(update) }
        }
        playerStateCollectJob = scope.launch {
            controller.state.collect { playerState -> handlePlayerState(playerState) }
        }
    }

    fun detach() {
        Logger.d(TAG, "Detaching DesktopSyncPlayBridge")
        syncPlayManager.detachPlayer()
        stateCollectJob?.cancel()
        stateCollectJob = null
        commandCollectJob?.cancel()
        commandCollectJob = null
        queueCollectJob?.cancel()
        queueCollectJob = null
        playerStateCollectJob?.cancel()
        playerStateCollectJob = null
        cancelTaskJobs()
        resetSpeedIfOverridden()
        currentAnchor = null
        hasReportedBuffering = false
        hasReportedReadyForCurrentWaiting = false
        wasSyncPlayActive = false
        lastObservedGroupState = null
        lastObservedWaitingSeq = 0L
    }

    fun onUserPlay() {
        val state = syncPlayManager.state.value
        if (!state.isActive) {
            controller.play()
            return
        }
        scheduledCommandJob?.cancel()
        scope.launch {
            val playlistItemId = state.activePlaylistItemId
            val playerState = controller.state.value
            if (
                state.activeGroup?.state == GroupStateType.WAITING &&
                    playerState.status == PlaybackStatus.READY &&
                    playlistItemId != null
            ) {
                hasReportedBuffering = false
                hasReportedReadyForCurrentWaiting = true
                syncPlayManager.requestReady(
                    positionMs = playerState.positionMs,
                    isPlaying = false,
                    playlistItemId = playlistItemId,
                )
            }
            syncPlayManager.requestUnpause()
        }
    }

    fun onUserPause() {
        if (!syncPlayManager.state.value.isActive) {
            controller.pause()
            return
        }
        scheduledCommandJob?.cancel()
        scope.launch { syncPlayManager.requestPause() }
    }

    fun onUserTogglePlayPause() {
        val state = syncPlayManager.state.value
        if (!state.isActive) {
            controller.togglePlayPause()
            return
        }
        val groupState = state.activeGroup?.state
        val isPlaying = groupState == GroupStateType.PLAYING || controller.state.value.isPlaying
        if (isPlaying && groupState != GroupStateType.WAITING) {
            onUserPause()
        } else {
            onUserPlay()
        }
    }

    fun onUserSeek(positionMs: Long) {
        val clampedMs = positionMs.coerceAtLeast(0L)
        if (!syncPlayManager.state.value.isActive) {
            controller.seekTo(clampedMs)
            return
        }
        scheduledCommandJob?.cancel()
        scope.launch { syncPlayManager.requestSeek(clampedMs) }
    }

    fun onUserNextItem() {
        if (!syncPlayManager.state.value.isActive) return
        scope.launch { syncPlayManager.requestNextItem() }
    }

    fun onUserPreviousItem() {
        if (!syncPlayManager.state.value.isActive) return
        scope.launch { syncPlayManager.requestPreviousItem() }
    }

    private fun handleSyncPlayState(state: SyncPlayState) {
        val isActive = state.isActive
        val justEntered = !wasSyncPlayActive && isActive
        val justExited = wasSyncPlayActive && !isActive

        if (justEntered) {
            wasSyncPlayActive = true
            hasReportedBuffering = false
            hasReportedReadyForCurrentWaiting = false
            lastObservedWaitingSeq = 0L
            lastObservedGroupState = null
            lastSyncActionElapsedMs = monotonicMillis()
            val pendingUpdate = syncPlayManager.consumePendingPlayQueueUpdate()
            if (pendingUpdate != null) {
                handlePlayQueueUpdate(pendingUpdate)
            } else {
                state.activeGroupMedia?.let { media ->
                    currentAnchor =
                        SyncPlayPlaybackAnchor(
                            playlistItemId = media.playlistItemId,
                            positionMs = media.groupPositionMs,
                            serverUtcMs = media.anchorServerUtcMs,
                            isPlaying = media.isGroupPlaying,
                        )
                }
            }
            startDriftLoop()
        } else if (justExited) {
            wasSyncPlayActive = false
            cancelTaskJobs()
            resetSpeedIfOverridden()
            currentAnchor = null
            hasReportedBuffering = false
            hasReportedReadyForCurrentWaiting = false
            lastObservedGroupState = null
            lastObservedWaitingSeq = 0L
            return
        }

        if (!isActive) return
        val groupState = state.activeGroup?.state
        if (
            groupState == GroupStateType.WAITING &&
                (lastObservedGroupState != GroupStateType.WAITING ||
                    state.waitingStateSeq != lastObservedWaitingSeq)
        ) {
            lastObservedWaitingSeq = state.waitingStateSeq
            hasReportedReadyForCurrentWaiting = false
            resetSpeedIfOverridden()
            controller.pause()
            if (controller.state.value.status == PlaybackStatus.READY) {
                reportReadyIfNeeded(state, controller.state.value)
            }
        }
        lastObservedGroupState = groupState
    }

    private fun handlePlayQueueUpdate(update: PlayQueueUpdate) {
        scheduledCommandJob?.cancel()
        bufferingDebounceJob?.cancel()
        val anchor = update.toActiveQueueAnchor(SYNCPLAY_TICKS_PER_MS)
        if (anchor == null) {
            currentAnchor = null
            resetSpeedIfOverridden()
            controller.pause()
            return
        }
        currentAnchor =
            SyncPlayPlaybackAnchor(
                playlistItemId = anchor.playlistItemId,
                positionMs = anchor.startPositionMs,
                serverUtcMs = anchor.serverUtcMs,
                isPlaying = anchor.isPlaying,
            )
        hasReportedBuffering = false
        hasReportedReadyForCurrentWaiting = false
        lastSyncActionElapsedMs = monotonicMillis()

        val playerState = controller.state.value
        val activeItemId = playerState.currentRequest?.itemId
        val livePosMs =
            currentAnchor
                ?.computeLivePositionMsDouble(
                    nowServerUtcMs = timeSync.nowPlaybackServerUtcMsDouble(),
                    isGroupStatePlaying = anchor.isPlaying,
                )
                ?.roundToLong() ?: anchor.startPositionMs

        if (activeItemId != anchor.itemId) {
            Logger.i(TAG, "SyncPlay queue switched to item=${anchor.itemId} at ${livePosMs}ms")
            onLoadGroupItem(anchor.itemId, livePosMs)
        } else if (playerState.status == PlaybackStatus.READY) {
            reportReadyIfNeeded(syncPlayManager.state.value, playerState)
        }
    }

    private fun handleSendCommand(envelope: SyncPlayCommandEnvelope) {
        val command = envelope.command
        val whenMs = command.`when`.toEpochMilliSystemDefault()
        val delayMs = (whenMs - timeSync.nowPlaybackServerUtcMs()).coerceAtLeast(0L)
        val cmdPosMs = command.positionTicks?.div(SYNCPLAY_TICKS_PER_MS)?.coerceAtLeast(0L)
        val playlistItemId = command.playlistItemId.toKotlinUuid()

        scheduledCommandJob?.cancel()
        scheduledCommandJob = scope.launch {
            if (delayMs > MIN_SCHEDULE_DELAY_MS) {
                delay(delayMs.milliseconds)
            }
            executeScheduledCommand(command.command, playlistItemId, cmdPosMs, whenMs)
        }
    }

    private fun executeScheduledCommand(
        type: SendCommandType,
        playlistItemId: Uuid,
        cmdPosMs: Long?,
        whenMs: Long,
    ) {
        val playerState = controller.state.value
        val basePosMs = cmdPosMs ?: playerState.positionMs
        lastSyncActionElapsedMs = monotonicMillis()

        when (type) {
            SendCommandType.UNPAUSE -> {
                val anchor =
                    SyncPlayPlaybackAnchor(
                        playlistItemId = playlistItemId,
                        positionMs = basePosMs,
                        serverUtcMs = whenMs,
                        isPlaying = true,
                    )
                currentAnchor = anchor
                hasReportedBuffering = false
                val targetPosMs =
                    anchor
                        .computeLivePositionMsDouble(
                            nowServerUtcMs = timeSync.nowPlaybackServerUtcMsDouble(),
                            isGroupStatePlaying = true,
                        )
                        .roundToLong()
                if (abs(playerState.positionMs - targetPosMs) > COMMAND_SEEK_TOLERANCE_MS) {
                    controller.seekTo(targetPosMs)
                }
                controller.play()
                Logger.d(TAG, "Executed SyncPlay UNPAUSE at ${targetPosMs}ms")
            }
            SendCommandType.PAUSE -> {
                currentAnchor =
                    SyncPlayPlaybackAnchor(
                        playlistItemId = playlistItemId,
                        positionMs = basePosMs,
                        serverUtcMs = whenMs,
                        isPlaying = false,
                    )
                resetSpeedIfOverridden()
                controller.pause()
                if (
                    cmdPosMs != null &&
                        abs(playerState.positionMs - cmdPosMs) > COMMAND_SEEK_TOLERANCE_MS
                ) {
                    controller.seekTo(cmdPosMs)
                }
                Logger.d(TAG, "Executed SyncPlay PAUSE at ${basePosMs}ms")
            }
            SendCommandType.SEEK -> {
                val isGroupPlaying =
                    syncPlayManager.state.value.activeGroup?.state == GroupStateType.PLAYING
                currentAnchor =
                    SyncPlayPlaybackAnchor(
                        playlistItemId = playlistItemId,
                        positionMs = basePosMs,
                        serverUtcMs = whenMs,
                        isPlaying = isGroupPlaying,
                    )
                resetSpeedIfOverridden()
                controller.seekTo(basePosMs)
                if (!isGroupPlaying) {
                    controller.pause()
                }
                Logger.d(TAG, "Executed SyncPlay SEEK to ${basePosMs}ms (playing=$isGroupPlaying)")
            }
            SendCommandType.STOP -> {
                currentAnchor = null
                resetSpeedIfOverridden()
                controller.pause()
                Logger.d(TAG, "Executed SyncPlay STOP")
                onClosePlayer()
            }
        }
    }

    private fun handlePlayerState(playerState: PlayerState) {
        val state = syncPlayManager.state.value
        if (!state.isActive) return

        when (playerState.status) {
            PlaybackStatus.BUFFERING -> {
                if (hasReportedBuffering || bufferingDebounceJob?.isActive == true) return
                val playlistItemId = state.activePlaylistItemId ?: return
                bufferingDebounceJob = scope.launch {
                    delay(BUFFERING_DEBOUNCE_MS.milliseconds)
                    val latestSync = syncPlayManager.state.value
                    val latestPlayer = controller.state.value
                    if (
                        !latestSync.isActive ||
                            latestPlayer.status != PlaybackStatus.BUFFERING ||
                            hasReportedBuffering
                    ) {
                        return@launch
                    }
                    hasReportedBuffering = true
                    hasReportedReadyForCurrentWaiting = false
                    resetSpeedIfOverridden()
                    controller.pause()
                    syncPlayManager.requestBuffering(
                        positionMs = latestPlayer.positionMs,
                        isPlaying = false,
                        playlistItemId = latestSync.activePlaylistItemId ?: playlistItemId,
                    )
                }
            }
            PlaybackStatus.READY -> {
                bufferingDebounceJob?.cancel()
                bufferingDebounceJob = null
                if (
                    hasReportedBuffering ||
                        state.activeGroup?.state == GroupStateType.WAITING &&
                            !hasReportedReadyForCurrentWaiting
                ) {
                    reportReadyIfNeeded(state, playerState)
                }
            }
            else -> Unit
        }
    }

    private fun reportReadyIfNeeded(state: SyncPlayState, playerState: PlayerState) {
        val playlistItemId = state.activePlaylistItemId ?: return
        if (hasReportedReadyForCurrentWaiting && !hasReportedBuffering) return
        hasReportedBuffering = false
        hasReportedReadyForCurrentWaiting = true
        lastSyncActionElapsedMs = monotonicMillis()
        scope.launch {
            syncPlayManager.requestReady(
                positionMs = playerState.positionMs,
                isPlaying = false,
                playlistItemId = playlistItemId,
            )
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
        val syncState = syncPlayManager.state.value
        val playerState = controller.state.value
        val anchor = currentAnchor
        if (
            !syncState.isActive ||
                syncState.activeGroup?.state != GroupStateType.PLAYING ||
                !playerState.isPlaying ||
                anchor == null ||
                !anchor.isPlaying
        ) {
            return
        }

        val nowElapsed = monotonicMillis()
        if (nowElapsed - lastSyncActionElapsedMs < POST_ACTION_GRACE_MS) {
            return
        }

        val expectedMs =
            anchor.computeLivePositionMsDouble(
                nowServerUtcMs = timeSync.nowPlaybackServerUtcMsDouble(),
                isGroupStatePlaying = true,
            )
        val driftMs = playerState.positionMs.toDouble() - expectedMs
        val absDriftMs = abs(driftMs)
        val timing = syncState.timingConfig

        when {
            !timing.enableSyncCorrection -> {
                resetSpeedIfOverridden()
                syncPlayManager.updateDriftTelemetry(driftMs, SyncPlayCorrectionMode.NONE, 1.0f)
            }
            timing.enableSkipToSync &&
                absDriftMs >= timing.minDelaySkipToSyncMs &&
                nowElapsed - lastSkipToSyncElapsedMs >= SKIP_TO_SYNC_COOLDOWN_MS -> {
                resetSpeedIfOverridden()
                lastSkipToSyncElapsedMs = nowElapsed
                lastSyncActionElapsedMs = nowElapsed
                val targetPosMs = expectedMs.roundToLong().coerceAtLeast(0L)
                Logger.d(
                    TAG,
                    "SyncPlay skip-to-sync drift=${driftMs.roundToLong()}ms -> seeking to ${targetPosMs}ms",
                )
                controller.seekTo(targetPosMs)
                syncPlayManager.notifySkipToSync()
                syncPlayManager.updateDriftTelemetry(
                    driftMs,
                    SyncPlayCorrectionMode.SKIP_TO_SYNC,
                    1.0f,
                )
            }
            timing.enableSpeedToSync &&
                absDriftMs >= timing.minDelaySpeedToSyncMs &&
                absDriftMs <= timing.maxDelaySpeedToSyncMs -> {
                val durationMs = timing.speedToSyncDurationMs.coerceAtLeast(500L).toDouble()
                val rawSpeed = 1.0 - (driftMs / durationMs)
                val targetSpeed =
                    rawSpeed
                        .toFloat()
                        .coerceIn(
                            1.0f - timing.maxSpeedAdjustment,
                            1.0f + timing.maxSpeedAdjustment,
                        )
                val previous = lastAppliedSyncSpeed ?: 1.0f
                if (abs(targetSpeed - previous) >= MIN_SPEED_DELTA) {
                    lastAppliedSyncSpeed = targetSpeed
                    controller.setSpeed(targetSpeed)
                }
                syncPlayManager.updateDriftTelemetry(
                    driftMs,
                    SyncPlayCorrectionMode.SPEED_TO_SYNC,
                    lastAppliedSyncSpeed ?: targetSpeed,
                )
            }
            absDriftMs < timing.minDelaySpeedToSyncMs / 2.0 -> {
                resetSpeedIfOverridden()
                syncPlayManager.updateDriftTelemetry(driftMs, SyncPlayCorrectionMode.NONE, 1.0f)
            }
            else -> {
                syncPlayManager.updateDriftTelemetry(
                    driftMs,
                    if (lastAppliedSyncSpeed != null) {
                        SyncPlayCorrectionMode.SPEED_TO_SYNC
                    } else {
                        SyncPlayCorrectionMode.NONE
                    },
                    lastAppliedSyncSpeed ?: 1.0f,
                )
            }
        }
    }

    private fun resetSpeedIfOverridden() {
        if (lastAppliedSyncSpeed != null) {
            lastAppliedSyncSpeed = null
            controller.setSpeed(1.0f)
        }
    }

    private fun cancelTaskJobs() {
        scheduledCommandJob?.cancel()
        scheduledCommandJob = null
        bufferingDebounceJob?.cancel()
        bufferingDebounceJob = null
        driftLoopJob?.cancel()
        driftLoopJob = null
    }

    private companion object {
        const val TAG = "DesktopSyncPlayBridge"
        const val MIN_SCHEDULE_DELAY_MS = 15L
        const val COMMAND_SEEK_TOLERANCE_MS = 250L
        const val BUFFERING_DEBOUNCE_MS = 500L
        const val DRIFT_CHECK_INTERVAL_MS = 500L
        const val POST_ACTION_GRACE_MS = 2_000L
        const val SKIP_TO_SYNC_COOLDOWN_MS = 5_000L
        const val MIN_SPEED_DELTA = 0.01f
    }
}
