package dev.jdtech.jellyfin.player.core.syncplay

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.api.JellyfinWebSocketState
import dev.jdtech.jellyfin.di.ApplicationScope
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.player.core.R
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.NetworkConnectivity
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeoutException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.exception.ApiClientException
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.model.api.BufferRequestDto
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.GroupUpdate
import org.jellyfin.sdk.model.api.IgnoreWaitRequestDto
import org.jellyfin.sdk.model.api.JoinGroupRequestDto
import org.jellyfin.sdk.model.api.NewGroupRequestDto
import org.jellyfin.sdk.model.api.NextItemRequestDto
import org.jellyfin.sdk.model.api.PingRequestDto
import org.jellyfin.sdk.model.api.PlayQueueUpdate
import org.jellyfin.sdk.model.api.PlayRequestDto
import org.jellyfin.sdk.model.api.PlaybackRequestType
import org.jellyfin.sdk.model.api.PreviousItemRequestDto
import org.jellyfin.sdk.model.api.ReadyRequestDto
import org.jellyfin.sdk.model.api.SeekRequestDto
import org.jellyfin.sdk.model.api.SendCommand
import org.jellyfin.sdk.model.api.SendCommandType
import org.jellyfin.sdk.model.api.SetPlaylistItemRequestDto
import org.jellyfin.sdk.model.api.SyncPlayCommandMessage
import org.jellyfin.sdk.model.api.SyncPlayGroupDoesNotExistUpdate
import org.jellyfin.sdk.model.api.SyncPlayGroupJoinedUpdate
import org.jellyfin.sdk.model.api.SyncPlayGroupLeftUpdate
import org.jellyfin.sdk.model.api.SyncPlayGroupUpdateMessage
import org.jellyfin.sdk.model.api.SyncPlayLibraryAccessDeniedUpdate
import org.jellyfin.sdk.model.api.SyncPlayNotInGroupUpdate
import org.jellyfin.sdk.model.api.SyncPlayPlayQueueUpdate
import org.jellyfin.sdk.model.api.SyncPlayStateUpdate
import org.jellyfin.sdk.model.api.SyncPlayUserAccessType
import org.jellyfin.sdk.model.api.SyncPlayUserJoinedUpdate
import org.jellyfin.sdk.model.api.SyncPlayUserLeftUpdate
import timber.log.Timber

/**
 * Central SyncPlay state machine and WebSocket/REST coordinator modeled after `jellyfin-web`'s
 * `Manager`. Inbound WebSocket events are serialized through an actor [Channel] and outbound
 * playback commands are strictly server-authoritative.
 */
@Singleton
class SyncPlayManager
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val jellyfinApi: JellyfinApi,
    private val repository: JellyfinRepository,
    private val serverConnectionManager: ServerConnectionManager,
    private val networkConnectivity: NetworkConnectivity,
    private val timeSync: SyncPlayTimeSync,
    private val queueManager: SyncPlayQueueManager,
    private val appPreferences: AppPreferences,
    @param:ApplicationScope private val appScope: CoroutineScope,
) {
    private sealed interface InboundEvent {
        data class GroupUpdateEvent(val update: GroupUpdate) : InboundEvent

        data class CommandEvent(val command: SendCommand) : InboundEvent

        data class SocketStateChanged(val socketState: JellyfinWebSocketState) : InboundEvent
    }

    private sealed interface OutboundCommand {
        data class Playback(val type: SendCommandType, val positionMs: Long? = null) :
            OutboundCommand

        data class SetNewQueue(
            val itemIds: List<UUID>,
            val playingItemPosition: Int,
            val startPositionMs: Long,
        ) : OutboundCommand

        data class NextItem(val playlistItemId: UUID) : OutboundCommand

        data class PreviousItem(val playlistItemId: UUID) : OutboundCommand

        data class SetPlaylistItem(val playlistItemId: UUID) : OutboundCommand

        data class Buffering(
            val positionMs: Long,
            val isPlaying: Boolean,
            val playlistItemId: UUID,
        ) : OutboundCommand

        data class Ready(
            val positionMs: Long,
            val isPlaying: Boolean,
            val playlistItemId: UUID,
        ) : OutboundCommand
    }

    private val _state = MutableStateFlow(SyncPlayState())
    val state: StateFlow<SyncPlayState> = _state.asStateFlow()

    private val _telemetry = MutableStateFlow(SyncPlayTimeTelemetry())
    val telemetry: StateFlow<SyncPlayTimeTelemetry> = _telemetry.asStateFlow()

    private val _commands = MutableSharedFlow<SyncPlayCommandEnvelope>(extraBufferCapacity = 32)
    val commands: SharedFlow<SyncPlayCommandEnvelope> = _commands.asSharedFlow()

    private val _queueUpdates = MutableSharedFlow<PlayQueueUpdate>(extraBufferCapacity = 16)
    val queueUpdates: SharedFlow<PlayQueueUpdate> = _queueUpdates.asSharedFlow()

    private val _notifications = MutableSharedFlow<SyncPlayNotification>(extraBufferCapacity = 16)
    val notifications: SharedFlow<SyncPlayNotification> = _notifications.asSharedFlow()

    private val _navigationEvents =
        MutableSharedFlow<SyncPlayNavigationEvent>(extraBufferCapacity = 8)
    val navigationEvents: SharedFlow<SyncPlayNavigationEvent> = _navigationEvents.asSharedFlow()

    private val inboundChannel = Channel<InboundEvent>(Channel.UNLIMITED)
    private val outboundCommandChannel = Channel<OutboundCommand>(Channel.UNLIMITED)
    private val outboundScope =
        CoroutineScope(appScope.coroutineContext + SupervisorJob(appScope.coroutineContext[Job]))
    private val ignoreWaitMutex = Mutex()
    private val refreshGroupsLock = Mutex()
    private val recoveryMutex = Mutex()
    private val commandPendingLock = Any()

    private var activeRefreshJob: Deferred<List<GroupInfoDto>>? = null
    private var commandPendingJob: Job? = null
    private var recoveryRetryJob: Job? = null
    private var lastObservedServerId: String? = null
    private var wasOfflineState: Boolean = serverConnectionManager.state.value.isOffline
    private var previousSocketState: JellyfinWebSocketState = JellyfinWebSocketState.Disconnected()

    /**
     * Authoritative desired room ID persisted across transient network/WebSocket drops and cleared
     * only on explicit leave, user/server switch, or confirmed server-side room destruction (404).
     */
    @Volatile private var desiredGroupId: UUID? = null
    @Volatile private var isLeavingGroup: Boolean = false
    @Volatile private var isPlayerAttached: Boolean = false
    @Volatile private var isDetachedFromPlayback: Boolean = false
    @Volatile private var hasUserManuallyExitedPlayback: Boolean = false
    @Volatile private var suppressAutoOpenOnInitialQueueUpdate: Boolean = false
    @Volatile private var lastHandledQueuePlaylistItemId: UUID? = null
    @Volatile private var isAppBackgroundedFlag: Boolean = false
    @Volatile private var lastSentServerIgnoreWait: Boolean? = null
    @Volatile private var lastLocallyInitiatedQueueItemId: UUID? = null
    @Volatile private var lastLocallyInitiatedQueueAtElapsedMs: Long = 0L
    @Volatile private var lastLocalAction: Pair<SendCommandType, Long>? = null
    @Volatile private var lastGroupState: GroupStateType? = null
    @Volatile private var lastStateReason: PlaybackRequestType? = null
    @Volatile private var suppressNextUnpauseNotificationUntilMs: Long = 0L
    @Volatile private var currentUsername: String? = null
    @Volatile private var isCurrentUserAdmin: Boolean = false
    @Volatile private var capabilitiesPostedKey: Pair<String?, UUID?>? = null
    @Volatile private var activeUserId: UUID? = jellyfinApi.userId
    @Volatile private var pendingPlayQueueUpdate: PlayQueueUpdate? = null
    @Volatile private var lastNotInGroupRecoveryElapsedMs: Long = 0L
    @Volatile private var lastRecoverySucceededAtElapsedMs: Long = 0L
    @Volatile private var lastMissingQueueResyncElapsedMs: Long = 0L
    @Volatile private var lastMembershipProbeElapsedMs: Long = 0L
    @Volatile private var isRecoveryInFlight: Boolean = false
    @Volatile private var recoveryRetryAttempt: Int = 0
    @Volatile private var participantEventVersion: Long = 0L

    private val timingPreferenceKeys =
        setOf(
            appPreferences.syncPlayEnableSyncCorrection.backendName,
            appPreferences.syncPlayEnableSpeedToSync.backendName,
            appPreferences.syncPlayEnableSkipToSync.backendName,
            appPreferences.syncPlayMinDelaySpeedToSyncMs.backendName,
            appPreferences.syncPlayMaxDelaySpeedToSyncMs.backendName,
            appPreferences.syncPlayMinDelaySkipToSyncMs.backendName,
            appPreferences.syncPlaySpeedToSyncDurationMs.backendName,
            appPreferences.syncPlayMaxSpeedAdjustment.backendName,
            appPreferences.syncPlayExtraTimeOffsetMs.backendName,
        )

    // Keep a strong reference because SharedPreferences holds listeners in a WeakHashMap.
    private val preferenceChangeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey != null && changedKey in timingPreferenceKeys) {
                refreshTimingConfig()
            }
        }

    init {
        refreshTimingConfig()
        appPreferences.sharedPreferences.registerOnSharedPreferenceChangeListener(
            preferenceChangeListener,
        )
        jellyfinApi.addBeforeSessionSwitchHook { onBeforeUserOrServerSwitch() }

        appScope.launch {
            jellyfinApi.sessionChanges.collect {
                capabilitiesPostedKey = null
                isCurrentUserAdmin = false
                currentUsername = null
                queueManager.clearCaches()
                activeUserId = jellyfinApi.userId
                if (!serverConnectionManager.state.value.isOffline && hasValidCredentials()) {
                    refreshUserAccess()
                }
            }
        }

        appScope.launch {
            for (event in inboundChannel) {
                processInboundEvent(event)
            }
        }

        outboundScope.launch {
            for (command in outboundCommandChannel) {
                processOutboundCommand(command)
            }
        }

        appScope.launch {
            jellyfinApi.webSocket.messages.collect { message ->
                when (message) {
                    is SyncPlayGroupUpdateMessage ->
                        inboundChannel.trySend(InboundEvent.GroupUpdateEvent(message.data))
                    is SyncPlayCommandMessage ->
                        message.data?.let { command ->
                            inboundChannel.trySend(InboundEvent.CommandEvent(command))
                        }
                    else -> Unit
                }
            }
        }

        appScope.launch {
            jellyfinApi.webSocket.state.collect { wsState ->
                inboundChannel.trySend(InboundEvent.SocketStateChanged(wsState))
            }
        }

        appScope.launch {
            timeSync.telemetry.collect { timeTelemetry ->
                _telemetry.update { current ->
                    current.copy(
                        offsetMs = timeTelemetry.offsetMs,
                        rttMs = timeTelemetry.rttMs,
                        isCalibrated = timeTelemetry.isCalibrated,
                    )
                }
            }
        }

        appScope.launch {
            serverConnectionManager.state.collect { connectionState ->
                val previousServerId = lastObservedServerId
                lastObservedServerId = connectionState.activeServerId

                if (connectionState.isOffline) {
                    wasOfflineState = true
                    timeSync.stop()
                    jellyfinApi.webSocket.stop()
                    _state.update { current ->
                        current.copy(
                            isAvailable = false,
                            isCommandPending = false,
                            connectionStatus = SyncPlayConnectionStatus.DISCONNECTED,
                        )
                    }
                    return@collect
                }

                if (
                    previousServerId != null &&
                        connectionState.activeServerId != null &&
                        previousServerId != connectionState.activeServerId
                ) {
                    capabilitiesPostedKey = null
                    isCurrentUserAdmin = false
                    queueManager.clearCaches()
                    if (desiredGroupId != null || _state.value.isActive) {
                        leaveGroupBestEffort()
                    }
                }

                val cameBackOnline = wasOfflineState
                wasOfflineState = false

                _state.update { current ->
                    current.copy(
                        isAvailable = current.accessType != SyncPlayUserAccessType.NONE,
                    )
                }

                if (hasValidCredentials()) {
                    if (cameBackOnline) {
                        jellyfinApi.webSocket.reconnectNow("back_online")
                    } else {
                        jellyfinApi.webSocket.ensureStarted()
                    }
                }
            }
        }

        appScope.launch {
            networkConnectivity.observeNetworkChanges().collect {
                if (
                    !serverConnectionManager.state.value.isOffline &&
                        hasValidCredentials() &&
                        jellyfinApi.webSocket.state.value !is JellyfinWebSocketState.Connected
                ) {
                    jellyfinApi.webSocket.reconnectNow("network_changed")
                }
            }
        }
    }

    /** Updates and persists only the manual extra time offset in milliseconds. */
    fun updateExtraTimeOffsetMs(offsetMs: Long) {
        appPreferences.setValue(appPreferences.syncPlayExtraTimeOffsetMs, offsetMs)
        timeSync.setExtraTimeOffsetMs(offsetMs)
        _state.update { current ->
            current.copy(
                timingConfig = current.timingConfig.copy(extraTimeOffsetMs = offsetMs),
            )
        }
    }

    /** Ensures the persistent WebSocket and any active SyncPlay room recover when foregrounded. */
    fun onAppForegrounded() {
        if (serverConnectionManager.state.value.isOffline || !hasValidCredentials()) return
        if (
            jellyfinApi.webSocket.state.value !is JellyfinWebSocketState.Connected ||
                jellyfinApi.webSocket.isKeepAliveOverdue()
        ) {
            jellyfinApi.webSocket.reconnectNow("app_foregrounded")
        } else {
            jellyfinApi.webSocket.ensureStarted()
            jellyfinApi.webSocket.sendKeepAliveNow()
            val groupId = desiredGroupId
            if (groupId != null) {
                val needsRecovery =
                    _state.value.connectionStatus != SyncPlayConnectionStatus.CONNECTED ||
                        _state.value.activeGroup?.groupId != groupId
                appScope.launch {
                    if (needsRecovery) {
                        recoveryRetryAttempt = 0
                        recoverActiveSession(groupId, notifyOnSuccess = false)
                    } else {
                        refreshActiveGroup(probeMembership = true)
                    }
                }
            }
        }
    }

    /** Forces an immediate WebSocket reconnection and room recovery if a group is active. */
    fun reconnectNow() {
        if (serverConnectionManager.state.value.isOffline || !hasValidCredentials()) return
        recoveryRetryAttempt = 0
        if (desiredGroupId != null) {
            _state.update { it.copy(connectionStatus = SyncPlayConnectionStatus.RECONNECTING) }
        }
        jellyfinApi.webSocket.reconnectNow("user_requested")
        val groupId = desiredGroupId
        if (groupId != null) {
            appScope.launch { recoverActiveSession(groupId, notifyOnSuccess = true) }
        }
    }

    /** Marks whether a playback UI/ViewModel is currently attached to handle queue updates. */
    fun setPlayerAttached(attached: Boolean) {
        isPlayerAttached = attached
        if (attached) {
            isDetachedFromPlayback = false
            hasUserManuallyExitedPlayback = false
        }
        _state.update { it.copy(isPlayerAttached = attached) }
        if (attached && _state.value.isActive) {
            syncEffectiveIgnoreWaitAsync()
        }
    }

    /**
     * Cleanly detaches the local player when exiting playback while staying in the SyncPlay group.
     * Enables `IgnoreGroupWait` on the server so active participants are not stalled.
     */
    fun detachPlayer() {
        isPlayerAttached = false
        isAppBackgroundedFlag = false
        val currentState = _state.value
        if (currentState.isActive) {
            isDetachedFromPlayback = true
            hasUserManuallyExitedPlayback = true
            _state.update {
                it.copy(
                    isPlayerAttached = false,
                    isCommandPending = false,
                )
            }
            syncEffectiveIgnoreWaitAsync()
        } else {
            _state.update {
                it.copy(
                    isPlayerAttached = false,
                    isCommandPending = false,
                )
            }
        }
    }

    /** Tracks app background state while in SyncPlay so the group does not stall on `Waiting`. */
    fun setAppBackgrounded(backgrounded: Boolean) {
        if (!_state.value.isActive) {
            isAppBackgroundedFlag = false
            return
        }
        isAppBackgroundedFlag = backgrounded
        syncEffectiveIgnoreWaitAsync()
    }

    /** Launches or rejoins the active group stream at its live offset-compensated position. */
    fun rejoinActiveGroupStream() {
        val media = _state.value.activeGroupMedia ?: return
        hasUserManuallyExitedPlayback = false
        isDetachedFromPlayback = false
        syncEffectiveIgnoreWaitAsync()
        val livePositionMs = media.computeLivePositionMs(timeSync.nowPlaybackServerUtcMs())
        _navigationEvents.tryEmit(
            SyncPlayNavigationEvent.LaunchPlayer(
                itemId = media.itemId,
                startPositionMs = livePositionMs,
            ),
        )
    }

    /** Returns the live expected position in milliseconds for the active group item. */
    fun getLiveActiveGroupPositionMs(forItemId: UUID? = null): Long? {
        val media = _state.value.activeGroupMedia ?: return null
        if (forItemId != null && media.itemId != forItemId) return null
        return media.computeLivePositionMs(timeSync.nowPlaybackServerUtcMs())
    }

    /** Returns whether an attached player should start playing immediately upon initialization. */
    fun shouldAutoPlayOnAttach(): Boolean {
        val currentState = _state.value
        return currentState.activeGroupMedia?.isGroupPlaying == true &&
            currentState.activeGroup?.state == GroupStateType.PLAYING
    }

    /** Marks [itemId] as an in-flight local queue launch before async resolution begins. */
    fun markQueueStartInFlight(itemId: UUID) {
        lastLocallyInitiatedQueueItemId = itemId
        lastLocallyInitiatedQueueAtElapsedMs = SystemClock.elapsedRealtime()
    }

    /** Returns true if a local detail screen just initiated a queue launch for [itemId]. */
    fun isQueueStartInFlightFor(itemId: UUID): Boolean =
        lastLocallyInitiatedQueueItemId == itemId &&
            (SystemClock.elapsedRealtime() - lastLocallyInitiatedQueueAtElapsedMs) <
                LOCAL_QUEUE_LAUNCH_WINDOW_MS

    /**
     * Consumes the locally initiated queue auto-unpause flag for [itemId] if still within the
     * launch window and not cancelled by an explicit user pause/seek.
     */
    fun consumeInitiatedQueueAutoUnpause(itemId: UUID): Boolean {
        val matches = isQueueStartInFlightFor(itemId)
        if (matches) {
            lastLocallyInitiatedQueueItemId = null
        }
        return matches
    }

    /** Returns and clears the latest [PlayQueueUpdate] buffered before player attachment. */
    fun consumePendingPlayQueueUpdate(): PlayQueueUpdate? {
        val update = pendingPlayQueueUpdate
        pendingPlayQueueUpdate = null
        return update
    }

    /** Publishes live drift metrics from the playback bridge into [telemetry]. */
    fun updateDriftTelemetry(
        driftMs: Double,
        mode: SyncPlayCorrectionMode,
        playbackSpeed: Float = 1.0f,
    ) {
        _telemetry.update { current ->
            current.copy(
                driftMs = driftMs,
                playbackSpeed = playbackSpeed,
                correctionMode = mode,
            )
        }
    }

    /** Notifies player overlays that a hard Skip-to-Sync seek was executed. */
    fun notifySkipToSync() {
        _notifications.tryEmit(SyncPlayNotification.SkipToSync)
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    /** Refreshes the active user's SyncPlay permission policy and cleans up on user switches. */
    suspend fun refreshUserAccess(): SyncPlayUserAccessType {
        val currentUserId = jellyfinApi.userId
        if (activeUserId != null && currentUserId != null && activeUserId != currentUserId) {
            onBeforeUserOrServerSwitch()
            capabilitiesPostedKey = null
            isCurrentUserAdmin = false
            queueManager.clearCaches()
        }
        activeUserId = currentUserId

        if (serverConnectionManager.state.value.isOffline || currentUserId == null) {
            _state.update { it.copy(isAvailable = false) }
            return _state.value.accessType
        }

        if (hasValidCredentials()) {
            jellyfinApi.webSocket.ensureStarted()
        }

        return try {
            val user = fetchAndCacheCurrentUser()
            val access =
                user.policy?.syncPlayAccess ?: SyncPlayUserAccessType.CREATE_AND_JOIN_GROUPS
            _state.update { current ->
                current.copy(
                    accessType = access,
                    currentUsername = user.name,
                    participants =
                        queueManager.buildParticipantsList(
                            rawParticipants = current.activeGroup?.participants.orEmpty(),
                            selfName = user.name,
                        ),
                    isAvailable =
                        !serverConnectionManager.state.value.isOffline &&
                            access != SyncPlayUserAccessType.NONE,
                )
            }
            if (isCurrentUserAdmin && _state.value.isActive) {
                triggerAdminAvatarResolutionIfNeeded()
            }
            access
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to refresh SyncPlay user access policy")
            _state.value.accessType
        }
    }

    /** Fetches currently available SyncPlay rooms from the server with retry & deduplication. */
    suspend fun refreshAvailableGroups(): List<GroupInfoDto> {
        if (serverConnectionManager.state.value.isOffline) {
            _state.update { it.copy(availableGroups = emptyList(), isLoadingGroups = false) }
            return emptyList()
        }

        val job = refreshGroupsLock.withLock {
            val existing = activeRefreshJob
            if (existing != null && existing.isActive) {
                existing
            } else {
                val created = appScope.async {
                    _state.update { it.copy(isLoadingGroups = true, errorMessage = null) }
                    var lastError: Exception? = null
                    for (attempt in 0 until MAX_REQUEST_ATTEMPTS) {
                        if (serverConnectionManager.state.value.isOffline) {
                            _state.update {
                                it.copy(
                                    availableGroups = emptyList(),
                                    isLoadingGroups = false,
                                )
                            }
                            return@async emptyList()
                        }
                        try {
                            val versionBeforeRequest = participantEventVersion
                            val groups = jellyfinApi.syncPlayApi.syncPlayGetGroups().content
                            _state.update { current ->
                                val matchingGroup =
                                    current.activeGroup?.let { active ->
                                        groups.firstOrNull { it.groupId == active.groupId }
                                    }
                                if (matchingGroup != null) {
                                    val syncedGroup = matchingGroup.toSyncPlayGroup()
                                    val existingGroup = current.activeGroup
                                    val resolvedRawParticipants =
                                        if (participantEventVersion != versionBeforeRequest) {
                                            existingGroup.participants
                                        } else {
                                            reconcileSyncPlayParticipants(
                                                currentParticipants = existingGroup.participants,
                                                snapshotParticipants = syncedGroup.participants,
                                            )
                                        }
                                    val resolvedGroup =
                                        syncedGroup.copy(participants = resolvedRawParticipants)
                                    current.copy(
                                        availableGroups = groups,
                                        activeGroup = resolvedGroup,
                                        participants =
                                            queueManager.buildParticipantsList(
                                                rawParticipants = resolvedRawParticipants,
                                                selfName = currentUsername,
                                            ),
                                        isLoadingGroups = false,
                                        errorMessage = null,
                                    )
                                } else {
                                    current.copy(
                                        availableGroups = groups,
                                        isLoadingGroups = false,
                                        errorMessage = null,
                                    )
                                }
                            }
                            if (_state.value.isActive) {
                                triggerAdminAvatarResolutionIfNeeded()
                            }
                            return@async groups
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            lastError = e
                            if (
                                !isRetryableRequestError(e) || attempt == MAX_REQUEST_ATTEMPTS - 1
                            ) {
                                break
                            }
                            delay(REQUEST_RETRY_BACKOFF_MS[attempt].milliseconds)
                        }
                    }
                    Timber.e(lastError, "Failed to fetch SyncPlay groups")
                    val message =
                        lastError?.localizedMessage
                            ?: context.getString(R.string.syncplay_error_load_groups)
                    _state.update { it.copy(isLoadingGroups = false, errorMessage = message) }
                    _notifications.tryEmit(SyncPlayNotification.Error(message))
                    emptyList()
                }
                created.invokeOnCompletion {
                    appScope.launch {
                        refreshGroupsLock.withLock {
                            if (activeRefreshJob === created) {
                                activeRefreshJob = null
                            }
                        }
                    }
                }
                activeRefreshJob = created
                created
            }
        }

        return job.await()
    }

    /** Refreshes the active group's snapshot (e.g. participant roster) from the server. */
    suspend fun refreshActiveGroup(probeMembership: Boolean = true) {
        val groupId = _state.value.activeGroup?.groupId ?: return
        if (serverConnectionManager.state.value.isOffline) return
        try {
            val versionBeforeRequest = participantEventVersion
            val dto =
                try {
                    jellyfinApi.syncPlayApi.syncPlayGetGroup(groupId).content
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    jellyfinApi.syncPlayApi.syncPlayGetGroups().content.firstOrNull {
                        it.groupId == groupId
                    }
                } ?: return
            val syncedGroup = dto.toSyncPlayGroup()
            _state.update { current ->
                val existingGroup = current.activeGroup ?: return@update current
                if (existingGroup.groupId != groupId) return@update current
                val resolvedRawParticipants =
                    if (participantEventVersion != versionBeforeRequest) {
                        existingGroup.participants
                    } else {
                        reconcileSyncPlayParticipants(
                            currentParticipants = existingGroup.participants,
                            snapshotParticipants = syncedGroup.participants,
                        )
                    }
                val resolvedGroup = syncedGroup.copy(participants = resolvedRawParticipants)
                current.copy(
                    activeGroup = resolvedGroup,
                    participants =
                        queueManager.buildParticipantsList(
                            rawParticipants = resolvedRawParticipants,
                            selfName = currentUsername,
                        ),
                )
            }
            triggerAdminAvatarResolutionIfNeeded()
            if (syncedGroup.state != GroupStateType.IDLE && _state.value.activeGroupMedia == null) {
                resyncMissingPlayQueueIfNeeded(groupId)
            } else if (probeMembership) {
                probeGroupMembership(groupId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.d(e, "Failed to refresh SyncPlay group %s", groupId)
        }
    }

    /** Creates a new SyncPlay group after verifying the WebSocket is connected. */
    suspend fun createGroup(groupName: String): Result<GroupInfoDto> {
        val currentState = _state.value
        if (!currentState.canCreateGroup) {
            return Result.failure(
                IllegalStateException("User is not permitted to create SyncPlay groups"),
            )
        }
        isLeavingGroup = false

        return appScope
            .async {
                _state.update { it.copy(isBusy = true, errorMessage = null) }
                try {
                    ensureCapabilitiesPosted()
                    if (jellyfinApi.webSocket.isKeepAliveOverdue()) {
                        jellyfinApi.webSocket.reconnectNow("stale_socket_before_group_action")
                    }
                    val connected = jellyfinApi.webSocket.awaitConnected(SOCKET_CONNECT_WAIT_MS)
                    if (!connected) {
                        throw IOException(
                            context.getString(R.string.syncplay_error_websocket_connect),
                        )
                    }

                    val created =
                        jellyfinApi.syncPlayApi
                            .syncPlayCreateGroup(NewGroupRequestDto(groupName = groupName.trim()))
                            .content

                    desiredGroupId = created.groupId
                    resetTransientFlags()
                    isDetachedFromPlayback = !isPlayerAttached
                    _state.update { current ->
                        val resolvedGroup =
                            current.activeGroup?.takeIf { it.groupId == created.groupId }
                                ?: created.toSyncPlayGroup()
                        current.copy(
                            activeGroup = resolvedGroup,
                            connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                            participants =
                                queueManager.buildParticipantsList(
                                    rawParticipants = resolvedGroup.participants,
                                    selfName = currentUsername,
                                ),
                            isBusy = false,
                        )
                    }
                    if (!timeSync.telemetry.value.isCalibrated) {
                        timeSync.start(reportPingToServer = true)
                    }
                    if (!isPlayerAttached) {
                        syncEffectiveIgnoreWaitAsync()
                    }
                    triggerAdminAvatarResolutionIfNeeded()
                    Result.success(created)
                } catch (e: CancellationException) {
                    _state.update { it.copy(isBusy = false) }
                    throw e
                } catch (e: Exception) {
                    Timber.e(e, "Failed to create SyncPlay group")
                    val message =
                        e.localizedMessage
                            ?: context.getString(R.string.syncplay_error_create_group)
                    _state.update { it.copy(isBusy = false, errorMessage = message) }
                    _notifications.tryEmit(SyncPlayNotification.Error(message))
                    Result.failure(e)
                }
            }
            .await()
    }

    /** Joins an existing SyncPlay group after verifying the WebSocket is connected. */
    suspend fun joinGroup(groupId: UUID): Result<Unit> {
        val currentState = _state.value
        if (!currentState.canJoinGroup) {
            return Result.failure(IllegalStateException("SyncPlay is not available"))
        }
        isLeavingGroup = false

        return appScope
            .async {
                _state.update { it.copy(isBusy = true, errorMessage = null) }
                try {
                    ensureCapabilitiesPosted()
                    if (jellyfinApi.webSocket.isKeepAliveOverdue()) {
                        jellyfinApi.webSocket.reconnectNow("stale_socket_before_group_action")
                    }
                    val connected = jellyfinApi.webSocket.awaitConnected(SOCKET_CONNECT_WAIT_MS)
                    if (!connected) {
                        throw IOException(
                            context.getString(R.string.syncplay_error_websocket_connect),
                        )
                    }

                    desiredGroupId = groupId
                    jellyfinApi.syncPlayApi.syncPlayJoinGroup(
                        JoinGroupRequestDto(groupId = groupId),
                    )

                    val joinedViaWs =
                        withTimeoutOrNull(JOIN_STATE_WAIT_MS.milliseconds) {
                            _state.first { it.activeGroup?.groupId == groupId }
                        } != null

                    if (!joinedViaWs) {
                        val fallbackGroup =
                            jellyfinApi.syncPlayApi
                                .syncPlayGetGroup(groupId)
                                .content
                                .toSyncPlayGroup()
                        resetTransientFlags()
                        suppressAutoOpenOnInitialQueueUpdate =
                            fallbackGroup.state != GroupStateType.IDLE
                        isDetachedFromPlayback = !isPlayerAttached
                        _state.update { current ->
                            current.copy(
                                activeGroup = fallbackGroup,
                                connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                                participants =
                                    queueManager.buildParticipantsList(
                                        rawParticipants = fallbackGroup.participants,
                                        selfName = currentUsername,
                                    ),
                                isBusy = false,
                                errorMessage = null,
                            )
                        }
                        if (!timeSync.telemetry.value.isCalibrated) {
                            timeSync.start(reportPingToServer = true)
                        }
                        syncEffectiveIgnoreWaitAsync()
                        // REST join succeeded but no WebSocket GroupJoined frame arrived in time;
                        // recycle the socket so recovery re-subscribes to live group and PlayQueue
                        // updates.
                        jellyfinApi.webSocket.reconnectNow("join_ws_timeout")
                    } else {
                        _state.update { it.copy(isBusy = false) }
                    }
                    triggerAdminAvatarResolutionIfNeeded()
                    Result.success(Unit)
                } catch (e: CancellationException) {
                    _state.update { it.copy(isBusy = false) }
                    throw e
                } catch (e: Exception) {
                    Timber.e(e, "Failed to join SyncPlay group %s", groupId)
                    if (_state.value.activeGroup == null) {
                        desiredGroupId = null
                    }
                    val message =
                        e.localizedMessage ?: context.getString(R.string.syncplay_error_join_group)
                    _state.update { it.copy(isBusy = false, errorMessage = message) }
                    _notifications.tryEmit(SyncPlayNotification.Error(message))
                    Result.failure(e)
                }
            }
            .await()
    }

    /** Leaves the current SyncPlay group and resets local session state. */
    suspend fun leaveGroup(refreshGroupsAfter: Boolean = true) {
        val shouldNotifyServer =
            _state.value.isActive && !serverConnectionManager.state.value.isOffline
        isLeavingGroup = true
        desiredGroupId = null
        resetLocalSession(notifyLeft = false)
        appScope
            .async {
                try {
                    if (shouldNotifyServer) {
                        withTimeoutOrNull(BEST_EFFORT_LEAVE_TIMEOUT_MS.milliseconds) {
                            jellyfinApi.syncPlayApi.syncPlayLeaveGroup()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Failed to notify server when leaving SyncPlay group")
                } finally {
                    isLeavingGroup = false
                }
                if (
                    refreshGroupsAfter &&
                        !serverConnectionManager.state.value.isOffline &&
                        hasValidCredentials()
                ) {
                    refreshAvailableGroups()
                }
            }
            .await()
    }

    /** Best-effort leave hook used before switching accounts, servers, or initiating Cast. */
    suspend fun onBeforeUserOrServerSwitch() {
        if (desiredGroupId == null && !_state.value.isActive) return
        leaveGroupBestEffort()
    }

    suspend fun startPlaybackForItem(
        itemId: UUID,
        startPositionMs: Long = 0L,
        preloadedEpisodeIds: List<UUID>? = null,
    ) {
        if (!_state.value.isActive) return
        markQueueStartInFlight(itemId)
        val (itemIds, index) =
            queueManager.resolvePlaybackQueueForItem(
                itemId = itemId,
                preloadedEpisodeIds = preloadedEpisodeIds,
            )
        setNewQueue(
            itemIds = itemIds,
            playingItemPosition = index,
            startPositionMs = startPositionMs,
        )
    }

    suspend fun setNewQueue(
        itemIds: List<UUID>,
        playingItemPosition: Int = 0,
        startPositionMs: Long = 0L,
    ) {
        if (!_state.value.isActive || itemIds.isEmpty()) return
        lastLocallyInitiatedQueueItemId = itemIds.getOrNull(playingItemPosition)
        lastLocallyInitiatedQueueAtElapsedMs = SystemClock.elapsedRealtime()
        hasUserManuallyExitedPlayback = false
        isDetachedFromPlayback = false
        syncEffectiveIgnoreWaitAsync()
        outboundCommandChannel.send(
            OutboundCommand.SetNewQueue(
                itemIds = itemIds,
                playingItemPosition = playingItemPosition,
                startPositionMs = startPositionMs,
            ),
        )
    }

    suspend fun requestPause() {
        if (!_state.value.isActive) return
        lastLocallyInitiatedQueueItemId = null
        recordLocalActionHint(SendCommandType.PAUSE)
        markCommandPending()
        outboundCommandChannel.send(OutboundCommand.Playback(SendCommandType.PAUSE))
    }

    suspend fun requestUnpause() {
        if (!_state.value.isActive) return
        recordLocalActionHint(SendCommandType.UNPAUSE)
        markCommandPending()
        outboundCommandChannel.send(OutboundCommand.Playback(SendCommandType.UNPAUSE))
    }

    suspend fun requestSeek(positionMs: Long) {
        if (!_state.value.isActive) return
        lastLocallyInitiatedQueueItemId = null
        recordLocalActionHint(SendCommandType.SEEK)
        suppressNextUnpauseNotificationUntilMs =
            SystemClock.elapsedRealtime() + SEEK_UNPAUSE_SUPPRESS_WINDOW_MS
        markCommandPending()
        outboundCommandChannel.send(
            OutboundCommand.Playback(SendCommandType.SEEK, positionMs.coerceAtLeast(0L)),
        )
    }

    suspend fun requestNextItem(playlistItemId: UUID? = _state.value.activePlaylistItemId) {
        if (!_state.value.isActive || playlistItemId == null) return
        outboundCommandChannel.send(OutboundCommand.NextItem(playlistItemId))
    }

    suspend fun requestPreviousItem(playlistItemId: UUID? = _state.value.activePlaylistItemId) {
        if (!_state.value.isActive || playlistItemId == null) return
        outboundCommandChannel.send(OutboundCommand.PreviousItem(playlistItemId))
    }

    suspend fun requestSetPlaylistItem(playlistItemId: UUID) {
        if (!_state.value.isActive) return
        outboundCommandChannel.send(OutboundCommand.SetPlaylistItem(playlistItemId))
    }

    suspend fun requestBuffering(
        positionMs: Long,
        isPlaying: Boolean,
        playlistItemId: UUID,
    ) {
        if (!_state.value.isActive) return
        outboundCommandChannel.send(
            OutboundCommand.Buffering(
                positionMs = positionMs,
                isPlaying = isPlaying,
                playlistItemId = playlistItemId,
            ),
        )
    }

    suspend fun requestReady(
        positionMs: Long,
        isPlaying: Boolean,
        playlistItemId: UUID,
    ) {
        if (!_state.value.isActive) return
        outboundCommandChannel.send(
            OutboundCommand.Ready(
                positionMs = positionMs,
                isPlaying = isPlaying,
                playlistItemId = playlistItemId,
            ),
        )
    }

    private fun recordLocalActionHint(type: SendCommandType) {
        lastLocalAction = type to SystemClock.elapsedRealtime()
    }

    private fun consumeLocalActionHint(type: SendCommandType): Boolean {
        val hint = lastLocalAction ?: return false
        val isRecent =
            hint.first == type &&
                (SystemClock.elapsedRealtime() - hint.second) < LOCAL_ACTION_HINT_WINDOW_MS
        if (isRecent) {
            lastLocalAction = null
        }
        return isRecent
    }

    private fun markCommandPending() {
        synchronized(commandPendingLock) {
            commandPendingJob?.cancel()
            _state.update { it.copy(isCommandPending = true) }
            commandPendingJob = appScope.launch {
                delay(COMMAND_PENDING_SAFETY_TIMEOUT_MS.milliseconds)
                _state.update { it.copy(isCommandPending = false) }
            }
        }
    }

    private fun clearCommandPending() {
        synchronized(commandPendingLock) {
            commandPendingJob?.cancel()
            commandPendingJob = null
            if (_state.value.isCommandPending) {
                _state.update { it.copy(isCommandPending = false) }
            }
        }
    }

    private suspend fun processOutboundCommand(command: OutboundCommand) {
        if (!_state.value.isActive || serverConnectionManager.state.value.isOffline) {
            clearCommandPending()
            return
        }
        when (command) {
            is OutboundCommand.Playback -> {
                val sent =
                    executeSyncPlayRequest(command.type.name.lowercase()) {
                        when (command.type) {
                            SendCommandType.PAUSE -> jellyfinApi.syncPlayApi.syncPlayPause()
                            SendCommandType.UNPAUSE -> jellyfinApi.syncPlayApi.syncPlayUnpause()
                            SendCommandType.STOP -> jellyfinApi.syncPlayApi.syncPlayStop()
                            SendCommandType.SEEK ->
                                jellyfinApi.syncPlayApi.syncPlaySeek(
                                    SeekRequestDto(
                                        positionTicks =
                                            (command.positionMs ?: 0L).coerceAtLeast(0L) *
                                                SYNCPLAY_TICKS_PER_MS,
                                    ),
                                )
                        }
                    }
                if (!sent) {
                    clearCommandPending()
                }
            }
            is OutboundCommand.SetNewQueue -> {
                ensureCapabilitiesPosted()
                jellyfinApi.webSocket.awaitConnected(SOCKET_CONNECT_WAIT_MS)
                syncEffectiveIgnoreWaitNow()
                suspend fun sendQueue(): Boolean =
                    executeSyncPlayRequest("setNewQueue") {
                        jellyfinApi.syncPlayApi.syncPlaySetNewQueue(
                            PlayRequestDto(
                                playingQueue = command.itemIds,
                                playingItemPosition = command.playingItemPosition,
                                startPositionTicks =
                                    command.startPositionMs.coerceAtLeast(0L) *
                                        SYNCPLAY_TICKS_PER_MS,
                            ),
                        )
                    }
                val ok = sendQueue()
                if (!ok) {
                    val activeGroupId = desiredGroupId
                    if (activeGroupId != null && !serverConnectionManager.state.value.isOffline) {
                        recoverActiveSession(activeGroupId, notifyOnSuccess = false)
                        syncEffectiveIgnoreWaitNow()
                        if (!sendQueue()) {
                            clearCommandPending()
                        }
                    } else {
                        clearCommandPending()
                    }
                }
            }
            is OutboundCommand.NextItem -> {
                executeSyncPlayRequest("nextItem") {
                    jellyfinApi.syncPlayApi.syncPlayNextItem(
                        NextItemRequestDto(playlistItemId = command.playlistItemId),
                    )
                }
            }
            is OutboundCommand.PreviousItem -> {
                executeSyncPlayRequest("previousItem") {
                    jellyfinApi.syncPlayApi.syncPlayPreviousItem(
                        PreviousItemRequestDto(playlistItemId = command.playlistItemId),
                    )
                }
            }
            is OutboundCommand.SetPlaylistItem -> {
                executeSyncPlayRequest("setPlaylistItem") {
                    jellyfinApi.syncPlayApi.syncPlaySetPlaylistItem(
                        SetPlaylistItemRequestDto(playlistItemId = command.playlistItemId),
                    )
                }
            }
            is OutboundCommand.Buffering -> {
                executeSyncPlayRequest("buffering") {
                    jellyfinApi.syncPlayApi.syncPlayBuffering(
                        BufferRequestDto(
                            `when` = timeSync.nowServerDateTime(),
                            positionTicks =
                                command.positionMs.coerceAtLeast(0L) * SYNCPLAY_TICKS_PER_MS,
                            isPlaying = command.isPlaying,
                            playlistItemId = command.playlistItemId,
                        ),
                    )
                }
            }
            is OutboundCommand.Ready -> {
                if (isPlayerAttached && lastSentServerIgnoreWait != false) {
                    syncEffectiveIgnoreWaitNow()
                }
                executeSyncPlayRequest("ready") {
                    jellyfinApi.syncPlayApi.syncPlayReady(
                        ReadyRequestDto(
                            `when` = timeSync.nowServerDateTime(),
                            positionTicks =
                                command.positionMs.coerceAtLeast(0L) * SYNCPLAY_TICKS_PER_MS,
                            isPlaying = command.isPlaying,
                            playlistItemId = command.playlistItemId,
                        ),
                    )
                }
            }
        }
    }

    private suspend fun fetchAndCacheCurrentUser() =
        jellyfinApi.userApi.getCurrentUser().content.also { user ->
            currentUsername = user.name
            isCurrentUserAdmin = user.policy?.isAdministrator == true
            queueManager.cacheUserAvatar(
                username = user.name,
                userId = user.id,
                primaryImageTag = user.primaryImageTag,
            )
        }

    private suspend fun ensureCapabilitiesPosted(force: Boolean = false) {
        val key = jellyfinApi.api.baseUrl to jellyfinApi.userId
        if (currentUsername == null && jellyfinApi.userId != null) {
            val currentUser =
                try {
                    fetchAndCacheCurrentUser()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            if (currentUser != null) {
                _state.update { current ->
                    current.copy(
                        currentUsername = currentUser.name,
                        participants =
                            queueManager.buildParticipantsList(
                                rawParticipants = current.activeGroup?.participants.orEmpty(),
                                selfName = currentUser.name,
                            ),
                    )
                }
            }
        }
        if (!force && capabilitiesPostedKey == key) return
        try {
            repository.postCapabilities()
            capabilitiesPostedKey = key
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to post capabilities before SyncPlay session")
        }
    }

    private fun processInboundEvent(event: InboundEvent) {
        when (event) {
            is InboundEvent.GroupUpdateEvent -> handleGroupUpdate(event.update)
            is InboundEvent.CommandEvent -> handleCommandEvent(event.command)
            is InboundEvent.SocketStateChanged -> handleSocketStateChanged(event.socketState)
        }
    }

    private fun handleCommandEvent(command: SendCommand) {
        val activeGroupId = _state.value.activeGroup?.groupId ?: return
        if (command.groupId != activeGroupId) return

        clearCommandPending()

        val nowServerMs = timeSync.nowServerUtcMs()
        _state.update { current ->
            current.copy(
                activeGroupMedia =
                    queueManager.applyCommandToActiveMedia(
                        command = command,
                        currentMedia = current.activeGroupMedia,
                        nowServerMs = nowServerMs,
                    ),
            )
        }
        if (_state.value.activeGroupMedia == null) {
            resyncMissingPlayQueueIfNeeded(activeGroupId)
        }

        _commands.tryEmit(SyncPlayCommandEnvelope(command = command))

        val isLocalHint = consumeLocalActionHint(command.command)
        val nowElapsed = SystemClock.elapsedRealtime()
        val shouldSuppress =
            when {
                isLocalHint -> true
                command.command == SendCommandType.PAUSE &&
                    (lastGroupState == GroupStateType.WAITING ||
                        lastStateReason in WAITING_SUPPRESS_REASONS ||
                        nowElapsed < suppressNextUnpauseNotificationUntilMs) -> true
                command.command == SendCommandType.UNPAUSE &&
                    nowElapsed < suppressNextUnpauseNotificationUntilMs -> {
                    suppressNextUnpauseNotificationUntilMs = 0L
                    true
                }
                else -> false
            }

        if (!shouldSuppress) {
            _notifications.tryEmit(
                SyncPlayNotification.RemoteCommandReceived(command = command.command),
            )
        }
    }

    private fun handleSocketStateChanged(socketState: JellyfinWebSocketState) {
        val hasDesiredGroup = desiredGroupId != null
        val status =
            when (socketState) {
                is JellyfinWebSocketState.Connected -> SyncPlayConnectionStatus.CONNECTED
                is JellyfinWebSocketState.Connecting ->
                    if (hasDesiredGroup) {
                        SyncPlayConnectionStatus.RECONNECTING
                    } else {
                        SyncPlayConnectionStatus.CONNECTING
                    }
                is JellyfinWebSocketState.Disconnected ->
                    if (hasDesiredGroup && !serverConnectionManager.state.value.isOffline) {
                        SyncPlayConnectionStatus.RECONNECTING
                    } else {
                        SyncPlayConnectionStatus.DISCONNECTED
                    }
            }
        _state.update { it.copy(connectionStatus = status) }

        val wasDisconnected = previousSocketState !is JellyfinWebSocketState.Connected
        previousSocketState = socketState

        val groupToRecover = desiredGroupId
        if (
            wasDisconnected &&
                socketState is JellyfinWebSocketState.Connected &&
                groupToRecover != null
        ) {
            recoveryRetryAttempt = 0
            appScope.launch { recoverActiveSession(groupToRecover, notifyOnSuccess = true) }
        }
    }

    private suspend fun recoverActiveSession(groupId: UUID, notifyOnSuccess: Boolean) {
        recoveryMutex.withLock {
            if (desiredGroupId != groupId || serverConnectionManager.state.value.isOffline) {
                return@withLock
            }
            recoveryRetryJob?.cancel()
            recoveryRetryJob = null
            isRecoveryInFlight = true
            var shouldScheduleRetry = false
            try {
                _state.update { it.copy(connectionStatus = SyncPlayConnectionStatus.RECONNECTING) }
                ensureCapabilitiesPosted(force = true)

                val connected = jellyfinApi.webSocket.awaitConnected(SOCKET_CONNECT_WAIT_MS)
                if (!connected || desiredGroupId != groupId) {
                    shouldScheduleRetry =
                        desiredGroupId == groupId && !serverConnectionManager.state.value.isOffline
                    return@withLock
                }

                // Re-join ensures our newly reconnected WebSocket session is registered in the
                // server's group participant roster and triggers fresh PlayQueue/State updates.
                val versionBeforeRequest = participantEventVersion
                jellyfinApi.syncPlayApi.syncPlayJoinGroup(JoinGroupRequestDto(groupId = groupId))
                val refreshed = jellyfinApi.syncPlayApi.syncPlayGetGroup(groupId).content

                val syncedGroup = refreshed.toSyncPlayGroup()
                lastRecoverySucceededAtElapsedMs = SystemClock.elapsedRealtime()
                recoveryRetryAttempt = 0
                _state.update { current ->
                    if (desiredGroupId != groupId) return@update current
                    val existingGroup = current.activeGroup?.takeIf { it.groupId == groupId }
                    val resolvedRawParticipants =
                        when {
                            existingGroup == null -> syncedGroup.participants
                            participantEventVersion != versionBeforeRequest ->
                                existingGroup.participants
                            else ->
                                reconcileSyncPlayParticipants(
                                    currentParticipants = existingGroup.participants,
                                    snapshotParticipants = syncedGroup.participants,
                                )
                        }
                    val resolvedGroup = syncedGroup.copy(participants = resolvedRawParticipants)
                    current.copy(
                        activeGroup = resolvedGroup,
                        connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                        participants =
                            queueManager.buildParticipantsList(
                                rawParticipants = resolvedRawParticipants,
                                selfName = currentUsername,
                            ),
                        errorMessage = null,
                    )
                }
                timeSync.triggerFastResync()
                lastSentServerIgnoreWait = null
                syncEffectiveIgnoreWaitNow()
                triggerAdminAvatarResolutionIfNeeded()
                if (notifyOnSuccess) {
                    _notifications.tryEmit(SyncPlayNotification.Reconnected)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidStatusException) {
                if (e.status == 404 || e.status == 400) {
                    Timber.i(
                        "SyncPlay group %s no longer exists on server (HTTP %d)",
                        groupId,
                        e.status,
                    )
                    desiredGroupId = null
                    resetLocalSession(notifyLeft = false)
                    _notifications.tryEmit(SyncPlayNotification.GroupDoesNotExist)
                } else {
                    Timber.w(e, "SyncPlay recovery HTTP %d for group %s", e.status, groupId)
                    shouldScheduleRetry = e.status == 408 || e.status == 429 || e.status >= 500
                }
            } catch (e: Exception) {
                Timber.w(e, "Transient error recovering SyncPlay group %s", groupId)
                shouldScheduleRetry = true
            } finally {
                isRecoveryInFlight = false
            }

            if (
                shouldScheduleRetry &&
                    desiredGroupId == groupId &&
                    !serverConnectionManager.state.value.isOffline
            ) {
                if (recoveryRetryAttempt < RECOVERY_RETRY_BACKOFF_MS.size) {
                    val delayMs = RECOVERY_RETRY_BACKOFF_MS[recoveryRetryAttempt]
                    recoveryRetryAttempt++
                    recoveryRetryJob = appScope.launch {
                        delay(delayMs.milliseconds)
                        if (
                            desiredGroupId == groupId &&
                                !serverConnectionManager.state.value.isOffline
                        ) {
                            recoverActiveSession(groupId, notifyOnSuccess = notifyOnSuccess)
                        }
                    }
                } else {
                    _state.update {
                        it.copy(connectionStatus = SyncPlayConnectionStatus.DISCONNECTED)
                    }
                }
            }
        }
    }

    private fun handleGroupUpdate(update: GroupUpdate) {
        when (update) {
            is SyncPlayGroupJoinedUpdate -> {
                if (isLeavingGroup) return
                val group = update.data.toSyncPlayGroup()
                val isSameGroupRecovery = _state.value.activeGroup?.groupId == group.groupId
                desiredGroupId = group.groupId
                participantEventVersion++
                if (!isSameGroupRecovery) {
                    resetTransientFlags()
                    suppressAutoOpenOnInitialQueueUpdate = group.state != GroupStateType.IDLE
                }
                isDetachedFromPlayback = !isPlayerAttached
                _state.update { current ->
                    val existingGroup = current.activeGroup?.takeIf { it.groupId == group.groupId }
                    val resolvedRawParticipants =
                        if (existingGroup != null) {
                            reconcileSyncPlayParticipants(
                                currentParticipants = existingGroup.participants,
                                snapshotParticipants = group.participants,
                            )
                        } else {
                            group.participants
                        }
                    val resolvedGroup = group.copy(participants = resolvedRawParticipants)
                    current.copy(
                        activeGroup = resolvedGroup,
                        connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                        participants =
                            queueManager.buildParticipantsList(
                                rawParticipants = resolvedRawParticipants,
                                selfName = currentUsername,
                            ),
                        isBusy = false,
                        isCommandPending = false,
                        errorMessage = null,
                    )
                }
                if (isSameGroupRecovery && timeSync.telemetry.value.isCalibrated) {
                    timeSync.triggerFastResync()
                } else {
                    timeSync.start(reportPingToServer = true)
                }
                syncEffectiveIgnoreWaitAsync()
                triggerAdminAvatarResolutionIfNeeded()
            }
            is SyncPlayGroupLeftUpdate -> {
                val activeDesiredGroupId = desiredGroupId
                val currentGroupId = _state.value.activeGroup?.groupId
                if (activeDesiredGroupId != null && update.groupId != activeDesiredGroupId) {
                    return
                }
                if (update.groupId != currentGroupId && update.groupId != activeDesiredGroupId) {
                    return
                }
                desiredGroupId = null
                resetLocalSession(notifyLeft = true)
                if (!serverConnectionManager.state.value.isOffline && hasValidCredentials()) {
                    appScope.launch { refreshAvailableGroups() }
                }
            }
            is SyncPlayUserJoinedUpdate -> {
                val activeGroupId = _state.value.activeGroup?.groupId
                if (activeGroupId == null || activeGroupId != update.groupId) return
                participantEventVersion++
                val updatedState = _state.updateAndGet { current ->
                    val group = current.activeGroup ?: return@updateAndGet current
                    if (group.groupId != update.groupId) return@updateAndGet current
                    val updatedParticipants = group.participants + update.data
                    current.copy(
                        activeGroup = group.copy(participants = updatedParticipants),
                        participants =
                            queueManager.buildParticipantsList(
                                rawParticipants = updatedParticipants,
                                selfName = currentUsername,
                            ),
                    )
                }
                val updatedGroup = updatedState.activeGroup
                if (updatedGroup != null && updatedGroup.groupId == update.groupId) {
                    _notifications.tryEmit(SyncPlayNotification.UserJoined(update.data))
                    triggerAdminAvatarResolutionIfNeeded()
                    appScope.launch { refreshActiveGroup(probeMembership = false) }
                }
            }
            is SyncPlayUserLeftUpdate -> {
                val activeGroupId = _state.value.activeGroup?.groupId
                if (activeGroupId == null || activeGroupId != update.groupId) return
                participantEventVersion++
                val updatedState = _state.updateAndGet { current ->
                    val group = current.activeGroup ?: return@updateAndGet current
                    if (group.groupId != update.groupId) return@updateAndGet current
                    val indexToRemove =
                        group.participants.indexOfFirst {
                            it.equals(update.data, ignoreCase = true)
                        }
                    val updatedParticipants =
                        if (indexToRemove >= 0) {
                            group.participants.toMutableList().apply { removeAt(indexToRemove) }
                        } else {
                            group.participants
                        }
                    current.copy(
                        activeGroup = group.copy(participants = updatedParticipants),
                        participants =
                            queueManager.buildParticipantsList(
                                rawParticipants = updatedParticipants,
                                selfName = currentUsername,
                            ),
                    )
                }
                val updatedGroup = updatedState.activeGroup
                if (updatedGroup != null && updatedGroup.groupId == update.groupId) {
                    _notifications.tryEmit(SyncPlayNotification.UserLeft(update.data))
                    appScope.launch { refreshActiveGroup(probeMembership = false) }
                }
            }
            is SyncPlayStateUpdate -> {
                val activeGroupId = _state.value.activeGroup?.groupId
                if (activeGroupId == null || activeGroupId != update.groupId) return
                clearCommandPending()
                val nowServerMs = timeSync.nowServerUtcMs()
                lastGroupState = update.data.state
                lastStateReason = update.data.reason
                if (
                    update.data.state == GroupStateType.WAITING &&
                        update.data.reason in WAITING_SUPPRESS_REASONS
                ) {
                    suppressNextUnpauseNotificationUntilMs =
                        maxOf(
                            suppressNextUnpauseNotificationUntilMs,
                            SystemClock.elapsedRealtime() + WAITING_UNPAUSE_SUPPRESS_WINDOW_MS,
                        )
                }
                if (
                    update.data.state == GroupStateType.WAITING &&
                        (!isPlayerAttached || isAppBackgroundedFlag)
                ) {
                    if (
                        !isPlayerAttached &&
                            _state.value.activeMediaItemId?.let { isQueueStartInFlightFor(it) } !=
                                true
                    ) {
                        isDetachedFromPlayback = true
                    }
                    lastSentServerIgnoreWait = null
                    syncEffectiveIgnoreWaitAsync()
                }
                if (update.data.state == GroupStateType.IDLE) {
                    pendingPlayQueueUpdate = null
                    suppressAutoOpenOnInitialQueueUpdate = false
                    lastHandledQueuePlaylistItemId = null
                }
                _state.update { current ->
                    val group = current.activeGroup ?: return@update current
                    if (group.groupId != update.groupId) return@update current
                    val updatedMedia =
                        queueManager.applyGroupStateToActiveMedia(
                            groupState = update.data.state,
                            currentMedia = current.activeGroupMedia,
                            nowServerMs = nowServerMs,
                        )
                    current.copy(
                        activeGroup = group.copy(state = update.data.state),
                        waitingStateSeq =
                            if (update.data.state == GroupStateType.WAITING) {
                                current.waitingStateSeq + 1L
                            } else {
                                current.waitingStateSeq
                            },
                        activeGroupMedia = updatedMedia,
                    )
                }
                if (
                    update.data.state != GroupStateType.IDLE &&
                        _state.value.activeGroupMedia == null
                ) {
                    resyncMissingPlayQueueIfNeeded(activeGroupId)
                }
            }
            is SyncPlayPlayQueueUpdate -> {
                val activeGroupId = _state.value.activeGroup?.groupId
                if (activeGroupId == null || activeGroupId != update.groupId) return
                clearCommandPending()
                val queueUpdate = update.data
                val previousMedia = _state.value.activeGroupMedia
                val parsed =
                    queueManager.parsePlayQueueUpdate(
                        update = queueUpdate,
                        existingMedia = previousMedia,
                    )
                val updatedState = _state.updateAndGet { current ->
                    val group = current.activeGroup ?: return@updateAndGet current
                    if (group.groupId != update.groupId) return@updateAndGet current
                    val resolvedGroupState =
                        if (parsed.activeMedia != null && group.state == GroupStateType.IDLE) {
                            if (queueUpdate.isPlaying) {
                                GroupStateType.PLAYING
                            } else {
                                GroupStateType.WAITING
                            }
                        } else {
                            group.state
                        }
                    current.copy(
                        activeGroup =
                            if (resolvedGroupState != group.state) {
                                group.copy(state = resolvedGroupState)
                            } else {
                                group
                            },
                        queue = parsed.entries,
                        playingItemIndex = queueUpdate.playingItemIndex,
                        shuffleMode = queueUpdate.shuffleMode,
                        repeatMode = queueUpdate.repeatMode,
                        activeGroupMedia = parsed.activeMedia,
                    )
                }
                if (updatedState.activeGroup?.groupId != update.groupId) return
                if (
                    parsed.activeMedia != null &&
                        (lastGroupState == null || lastGroupState == GroupStateType.IDLE)
                ) {
                    lastGroupState = updatedState.activeGroup?.state
                }
                val activeMedia = parsed.activeMedia
                if (
                    activeMedia != null &&
                        (activeMedia.itemTitle == null || activeMedia.imageUrl == null)
                ) {
                    queueManager.resolveActiveMediaDetails(activeMedia.itemId) { details ->
                        _state.update { current ->
                            val media = current.activeGroupMedia ?: return@update current
                            if (media.itemId != details.itemId) return@update current
                            current.copy(
                                activeGroupMedia =
                                    media.copy(
                                        itemTitle = details.itemTitle ?: media.itemTitle,
                                        seriesName = details.seriesName,
                                        seasonNumber = details.seasonNumber,
                                        episodeNumber = details.episodeNumber,
                                        year = details.year,
                                        imageUrl = details.imageUrl,
                                        imageBlurHash = details.imageBlurHash,
                                    ),
                            )
                        }
                    }
                } else if (activeMedia == null) {
                    queueManager.cancelTitleResolution()
                }
                val isLocalStartInFlight =
                    activeMedia != null && isQueueStartInFlightFor(activeMedia.itemId)
                if (activeMedia == null) {
                    suppressAutoOpenOnInitialQueueUpdate = false
                    lastHandledQueuePlaylistItemId = null
                } else {
                    val wasSuppressedOnJoin = suppressAutoOpenOnInitialQueueUpdate
                    suppressAutoOpenOnInitialQueueUpdate = false
                    val isNewActiveQueueItem =
                        previousMedia?.playlistItemId != activeMedia.playlistItemId &&
                            lastHandledQueuePlaylistItemId != activeMedia.playlistItemId
                    lastHandledQueuePlaylistItemId = activeMedia.playlistItemId
                    if (
                        !isPlayerAttached &&
                            !isLocalStartInFlight &&
                            !wasSuppressedOnJoin &&
                            !hasUserManuallyExitedPlayback &&
                            !isRecoveryInFlight &&
                            isNewActiveQueueItem &&
                            appPreferences.getValue(appPreferences.syncPlayAutoOpenPlayer)
                    ) {
                        _navigationEvents.tryEmit(
                            SyncPlayNavigationEvent.LaunchPlayer(
                                itemId = activeMedia.itemId,
                                startPositionMs =
                                    activeMedia.computeLivePositionMs(
                                        timeSync.nowPlaybackServerUtcMs(),
                                    ),
                            ),
                        )
                    }
                }
                if (!isPlayerAttached) {
                    pendingPlayQueueUpdate = queueUpdate
                    if (!isLocalStartInFlight && !isDetachedFromPlayback) {
                        isDetachedFromPlayback = true
                        syncEffectiveIgnoreWaitAsync()
                    }
                }
                _queueUpdates.tryEmit(queueUpdate)
            }
            is SyncPlayNotInGroupUpdate -> {
                val groupId = desiredGroupId
                val now = SystemClock.elapsedRealtime()
                when {
                    groupId == null -> resetLocalSession(notifyLeft = false)
                    isRecoveryInFlight ||
                        (lastRecoverySucceededAtElapsedMs > 0L &&
                            now - lastRecoverySucceededAtElapsedMs <
                                POST_RECOVERY_NOT_IN_GROUP_GRACE_MS) -> Unit
                    serverConnectionManager.state.value.isOffline ->
                        _state.update {
                            it.copy(connectionStatus = SyncPlayConnectionStatus.DISCONNECTED)
                        }
                    lastNotInGroupRecoveryElapsedMs == 0L ||
                        now - lastNotInGroupRecoveryElapsedMs >
                            NOT_IN_GROUP_RECOVERY_COOLDOWN_MS -> {
                        lastNotInGroupRecoveryElapsedMs = now
                        appScope.launch { recoverActiveSession(groupId, notifyOnSuccess = false) }
                    }
                    else -> {
                        desiredGroupId = null
                        resetLocalSession(notifyLeft = false)
                    }
                }
            }
            is SyncPlayGroupDoesNotExistUpdate -> {
                desiredGroupId = null
                resetLocalSession(notifyLeft = false)
                _notifications.tryEmit(SyncPlayNotification.GroupDoesNotExist)
                if (!serverConnectionManager.state.value.isOffline && hasValidCredentials()) {
                    appScope.launch { refreshAvailableGroups() }
                }
            }
            is SyncPlayLibraryAccessDeniedUpdate -> {
                _notifications.tryEmit(SyncPlayNotification.LibraryAccessDenied)
            }
        }
    }

    private suspend fun leaveGroupBestEffort() {
        withTimeoutOrNull(BEST_EFFORT_LEAVE_TIMEOUT_MS.milliseconds) {
            leaveGroup(refreshGroupsAfter = false)
        }
            ?: run {
                desiredGroupId = null
                resetLocalSession(notifyLeft = false)
            }
    }

    private fun resetLocalSession(notifyLeft: Boolean) {
        desiredGroupId = null
        participantEventVersion++
        recoveryRetryJob?.cancel()
        recoveryRetryJob = null
        recoveryRetryAttempt = 0
        timeSync.stop()
        queueManager.clearSessionJobs()
        clearCommandPending()
        pendingPlayQueueUpdate = null
        resetTransientFlags()
        _telemetry.value =
            SyncPlayTimeTelemetry(offsetMs = _state.value.timingConfig.extraTimeOffsetMs.toDouble())
        _state.update { current ->
            current.copy(
                activeGroup = null,
                connectionStatus =
                    when (jellyfinApi.webSocket.state.value) {
                        is JellyfinWebSocketState.Connected -> SyncPlayConnectionStatus.CONNECTED
                        is JellyfinWebSocketState.Connecting -> SyncPlayConnectionStatus.CONNECTING
                        is JellyfinWebSocketState.Disconnected ->
                            SyncPlayConnectionStatus.DISCONNECTED
                    },
                isBusy = false,
                isCommandPending = false,
                queue = emptyList(),
                playingItemIndex = -1,
                waitingStateSeq = 0L,
                activeGroupMedia = null,
                participants = emptyList(),
            )
        }
        if (notifyLeft) {
            _notifications.tryEmit(SyncPlayNotification.GroupLeft)
        }
    }

    private fun resetTransientFlags() {
        isDetachedFromPlayback = false
        hasUserManuallyExitedPlayback = false
        suppressAutoOpenOnInitialQueueUpdate = false
        lastHandledQueuePlaylistItemId = null
        isAppBackgroundedFlag = false
        lastSentServerIgnoreWait = null
        lastLocallyInitiatedQueueItemId = null
        lastLocallyInitiatedQueueAtElapsedMs = 0L
        lastLocalAction = null
        lastGroupState = null
        lastStateReason = null
        suppressNextUnpauseNotificationUntilMs = 0L
        lastNotInGroupRecoveryElapsedMs = 0L
        lastRecoverySucceededAtElapsedMs = 0L
        lastMissingQueueResyncElapsedMs = 0L
        lastMembershipProbeElapsedMs = 0L
    }

    private fun refreshTimingConfig() {
        val config =
            SyncPlayTimingConfig(
                enableSyncCorrection =
                    appPreferences.getValue(appPreferences.syncPlayEnableSyncCorrection),
                enableSpeedToSync =
                    appPreferences.getValue(appPreferences.syncPlayEnableSpeedToSync),
                enableSkipToSync = appPreferences.getValue(appPreferences.syncPlayEnableSkipToSync),
                minDelaySpeedToSyncMs =
                    appPreferences.getValue(appPreferences.syncPlayMinDelaySpeedToSyncMs),
                maxDelaySpeedToSyncMs =
                    appPreferences.getValue(appPreferences.syncPlayMaxDelaySpeedToSyncMs),
                minDelaySkipToSyncMs =
                    appPreferences.getValue(appPreferences.syncPlayMinDelaySkipToSyncMs),
                speedToSyncDurationMs =
                    appPreferences.getValue(appPreferences.syncPlaySpeedToSyncDurationMs),
                maxSpeedAdjustment =
                    appPreferences.getValue(appPreferences.syncPlayMaxSpeedAdjustment),
                extraTimeOffsetMs =
                    appPreferences.getValue(appPreferences.syncPlayExtraTimeOffsetMs),
            )
        timeSync.setExtraTimeOffsetMs(config.extraTimeOffsetMs)
        _state.update { it.copy(timingConfig = config) }
    }

    private fun hasValidCredentials(): Boolean =
        !jellyfinApi.api.baseUrl.isNullOrBlank() &&
            !jellyfinApi.api.accessToken.isNullOrBlank() &&
            jellyfinApi.userId != null

    private fun computeEffectiveIgnoreWait(): Boolean =
        isDetachedFromPlayback || isAppBackgroundedFlag

    private suspend fun syncEffectiveIgnoreWaitNow() {
        ignoreWaitMutex.withLock {
            if (!_state.value.isActive || serverConnectionManager.state.value.isOffline) {
                return@withLock
            }
            val desired = computeEffectiveIgnoreWait()
            if (desired == lastSentServerIgnoreWait) return@withLock
            val succeeded =
                executeSyncPlayRequest("setIgnoreWait($desired)") {
                    jellyfinApi.syncPlayApi.syncPlaySetIgnoreWait(
                        IgnoreWaitRequestDto(ignoreWait = desired),
                    )
                }
            if (succeeded) {
                lastSentServerIgnoreWait = desired
            }
        }
    }

    private fun syncEffectiveIgnoreWaitAsync() {
        appScope.launch { syncEffectiveIgnoreWaitNow() }
    }

    private fun resyncMissingPlayQueueIfNeeded(groupId: UUID) {
        if (desiredGroupId != groupId || isRecoveryInFlight) return
        if (serverConnectionManager.state.value.isOffline) return
        val current = _state.value
        val activeGroup = current.activeGroup ?: return
        if (activeGroup.groupId != groupId) return
        if (activeGroup.state == GroupStateType.IDLE || current.activeGroupMedia != null) return

        val now = SystemClock.elapsedRealtime()
        if (
            lastMissingQueueResyncElapsedMs > 0L &&
                now - lastMissingQueueResyncElapsedMs < MISSING_QUEUE_RESYNC_COOLDOWN_MS
        ) {
            return
        }
        lastMissingQueueResyncElapsedMs = now

        appScope.launch {
            if (desiredGroupId != groupId || serverConnectionManager.state.value.isOffline) {
                return@launch
            }
            try {
                jellyfinApi.syncPlayApi.syncPlayJoinGroup(JoinGroupRequestDto(groupId = groupId))
                if (!isPlayerAttached || isAppBackgroundedFlag) {
                    lastSentServerIgnoreWait = null
                    syncEffectiveIgnoreWaitNow()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidStatusException) {
                if (e.status == 404 || e.status == 400) {
                    desiredGroupId = null
                    resetLocalSession(notifyLeft = false)
                    _notifications.tryEmit(SyncPlayNotification.GroupDoesNotExist)
                } else {
                    Timber.d(
                        e,
                        "Failed to resync missing SyncPlay play queue for group %s (HTTP %d)",
                        groupId,
                        e.status,
                    )
                }
            } catch (e: Exception) {
                Timber.d(e, "Failed to resync missing SyncPlay play queue for group %s", groupId)
            }
        }
    }

    private fun probeGroupMembership(groupId: UUID) {
        if (desiredGroupId != groupId || isRecoveryInFlight) return
        if (serverConnectionManager.state.value.isOffline) return
        val now = SystemClock.elapsedRealtime()
        if (
            lastMembershipProbeElapsedMs > 0L &&
                now - lastMembershipProbeElapsedMs < MEMBERSHIP_PROBE_COOLDOWN_MS
        ) {
            return
        }
        lastMembershipProbeElapsedMs = now

        appScope.launch {
            if (desiredGroupId != groupId || serverConnectionManager.state.value.isOffline) {
                return@launch
            }
            try {
                val pingMs = (timeSync.telemetry.value.rttMs / 2L).coerceAtLeast(0L)
                jellyfinApi.syncPlayApi.syncPlayPing(PingRequestDto(ping = pingMs))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.d(e, "Failed to probe SyncPlay membership for group %s", groupId)
            }
        }
    }

    private suspend inline fun executeSyncPlayRequest(
        operationName: String,
        crossinline block: suspend () -> Unit,
    ): Boolean {
        for (attempt in 0 until MAX_REQUEST_ATTEMPTS) {
            if (!_state.value.isActive || serverConnectionManager.state.value.isOffline) {
                return false
            }
            try {
                block()
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidStatusException) {
                if (!isRetryableRequestError(e) || attempt == MAX_REQUEST_ATTEMPTS - 1) {
                    Timber.w(e, "SyncPlay %s failed with HTTP %d", operationName, e.status)
                    return false
                }
            } catch (e: Exception) {
                if (!isRetryableRequestError(e) || attempt == MAX_REQUEST_ATTEMPTS - 1) {
                    Timber.w(e, "SyncPlay %s request failed", operationName)
                    return false
                }
            }
            delay(REQUEST_RETRY_BACKOFF_MS[attempt].milliseconds)
        }
        return false
    }

    private fun isRetryableRequestError(e: Exception): Boolean =
        when (e) {
            is InvalidStatusException -> e.status == 408 || e.status == 429 || e.status >= 500
            is IOException,
            is TimeoutException,
            is ApiClientException -> true
            else -> false
        }

    private fun triggerAdminAvatarResolutionIfNeeded() {
        queueManager.resolveAdminParticipantAvatarsIfNeeded(isAdmin = isCurrentUserAdmin) {
            _state.update { current ->
                val group = current.activeGroup ?: return@update current
                current.copy(
                    participants =
                        queueManager.buildParticipantsList(
                            rawParticipants = group.participants,
                            selfName = currentUsername,
                        ),
                )
            }
        }
    }

    private fun GroupInfoDto.toSyncPlayGroup(): SyncPlayGroup =
        SyncPlayGroup(
            groupId = groupId,
            groupName = groupName,
            state = state,
            participants = participants,
        )

    companion object {
        private const val SOCKET_CONNECT_WAIT_MS = 6_000L
        private const val JOIN_STATE_WAIT_MS = 1_500L
        private const val BEST_EFFORT_LEAVE_TIMEOUT_MS = 1_500L
        private const val LOCAL_QUEUE_LAUNCH_WINDOW_MS = 12_000L
        private const val LOCAL_ACTION_HINT_WINDOW_MS = 1_500L
        private const val SEEK_UNPAUSE_SUPPRESS_WINDOW_MS = 6_000L
        private const val WAITING_UNPAUSE_SUPPRESS_WINDOW_MS = 15_000L
        private val WAITING_SUPPRESS_REASONS =
            setOf(
                PlaybackRequestType.BUFFER,
                PlaybackRequestType.SEEK,
                PlaybackRequestType.PLAY,
                PlaybackRequestType.QUEUE,
                PlaybackRequestType.SET_PLAYLIST_ITEM,
                PlaybackRequestType.NEXT_ITEM,
                PlaybackRequestType.PREVIOUS_ITEM,
                PlaybackRequestType.READY,
            )
        private const val COMMAND_PENDING_SAFETY_TIMEOUT_MS = 3_500L
        private const val NOT_IN_GROUP_RECOVERY_COOLDOWN_MS = 10_000L
        private const val POST_RECOVERY_NOT_IN_GROUP_GRACE_MS = 2_500L
        private const val MISSING_QUEUE_RESYNC_COOLDOWN_MS = 5_000L
        private const val MEMBERSHIP_PROBE_COOLDOWN_MS = 3_000L
        private const val MAX_REQUEST_ATTEMPTS = 3
        private val REQUEST_RETRY_BACKOFF_MS = longArrayOf(150L, 350L)
        private val RECOVERY_RETRY_BACKOFF_MS = longArrayOf(1_500L, 4_000L, 8_000L)
    }
}
