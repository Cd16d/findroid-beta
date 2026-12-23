package dev.jdtech.jellyfin.player.cast

import android.content.Context
import android.os.SystemClock
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.api.JellyfinWebSocketState
import dev.jdtech.jellyfin.models.toDomain
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.player.cast.models.CastConnectionState
import dev.jdtech.jellyfin.player.cast.models.CastMediaItem
import dev.jdtech.jellyfin.player.cast.models.CastPlaybackStatus
import dev.jdtech.jellyfin.player.cast.models.CastPlayerState
import dev.jdtech.jellyfin.player.cast.models.JellyfinSessionDevice
import dev.jdtech.jellyfin.player.core.domain.PlaylistManager
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.Track
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.DeviceUtils
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.GeneralCommand
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.SessionInfoDto
import org.jellyfin.sdk.model.api.SessionsMessage
import org.jellyfin.sdk.model.api.SessionsStartMessage
import org.jellyfin.sdk.model.api.SessionsStopMessage
import timber.log.Timber

/**
 * Discovers active remote-controllable Jellyfin sessions and orchestrates remote playback and
 * navigation commands via Jellyfin's REST + WebSocket Sessions API.
 */
class JellyfinSessionController
constructor(
    private val context: Context,
    private val jellyfinApi: JellyfinApi,
    private val playlistManager: PlaylistManager,
    private val serverConnectionManager: ServerConnectionManager,
    private val remoteReceiver: JellyfinRemoteReceiver,
    private val appPreferences: AppPreferences,
) {
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _availableDevices = MutableStateFlow<List<JellyfinSessionDevice>>(emptyList())
    val availableDevices: StateFlow<List<JellyfinSessionDevice>> = _availableDevices.asStateFlow()

    private val _connectedDevice = MutableStateFlow<JellyfinSessionDevice?>(null)
    val connectedDevice: StateFlow<JellyfinSessionDevice?> = _connectedDevice.asStateFlow()

    private val _connectionState = MutableStateFlow(CastConnectionState.DISCONNECTED)
    val connectionState: StateFlow<CastConnectionState> = _connectionState.asStateFlow()

    private val _currentItem = MutableStateFlow<CastMediaItem?>(null)
    val currentItem: StateFlow<CastMediaItem?> = _currentItem.asStateFlow()

    private val _playerState = MutableStateFlow(CastPlayerState())
    val playerState: StateFlow<CastPlayerState> = _playerState.asStateFlow()

    private val _playbackInfoData = MutableStateFlow<PlaybackInfoData?>(null)
    val playbackInfoData: StateFlow<PlaybackInfoData?> = _playbackInfoData.asStateFlow()

    private val latestSessions = LinkedHashMap<String, SessionInfoDto>()
    private val resolvedOwnDeviceIds = ConcurrentHashMap.newKeySet<String>()
    private val resolvedOwnSessionIds = ConcurrentHashMap.newKeySet<String>()

    @Volatile private var isSheetVisible: Boolean = false
    @Volatile private var connectedSessionId: String? = null
    @Volatile private var hydratedItemId: Uuid? = null
    @Volatile private var lastSessionsMessageElapsedMs: Long = 0L
    @Volatile private var lastSeekElapsedMs: Long = 0L
    @Volatile private var lastVolumeChangeElapsedMs: Long = 0L
    @Volatile private var pendingVolumePercent: Int? = null
    @Volatile private var lastMuteChangeElapsedMs: Long = 0L
    @Volatile private var pendingMutedState: Boolean? = null
    @Volatile private var lastAudioChangeElapsedMs: Long = 0L
    @Volatile private var pendingAudioStreamIndex: Int? = null
    @Volatile private var lastSubtitleChangeElapsedMs: Long = 0L
    @Volatile private var pendingSubtitleStreamIndex: Int? = null
    @Volatile private var missingSessionStreak: Int = 0
    @Volatile private var resolvedForToken: String? = null
    @Volatile private var lastRawSessions: List<SessionInfoDto> = emptyList()

    private var subscriptionJob: Job? = null
    private var hydrationJob: Job? = null
    private var tickerJob: Job? = null
    private var playJob: Job? = null
    private var resolveOwnIdsJob: Job? = null

    init {
        scope.launch {
            jellyfinApi.webSocket.messages.collect { message ->
                if (message is SessionsMessage) {
                    lastSessionsMessageElapsedMs = SystemClock.elapsedRealtime()
                    handleSessionsSnapshot(message.data.orEmpty())
                }
            }
        }

        scope.launch {
            jellyfinApi.webSocket.state.collect { wsState ->
                if (wsState is JellyfinWebSocketState.Connected && needsActiveSubscription()) {
                    sendSessionsStart()
                }
            }
        }

        scope.launch {
            serverConnectionManager.state.collect { state ->
                if (state.isOffline) {
                    latestSessions.clear()
                    _availableDevices.value = emptyList()
                    if (connectedSessionId != null) {
                        disconnect()
                    }
                    stopSubscriptionLoop()
                }
            }
        }

        scope.launch {
            jellyfinApi.sessionChanges.collect {
                resolvedOwnDeviceIds.clear()
                resolvedOwnSessionIds.clear()
                resolvedForToken = null
                lastRawSessions = emptyList()
                latestSessions.clear()
                _availableDevices.value = emptyList()
                if (connectedSessionId != null) {
                    disconnect()
                }
            }
        }
    }

    fun setSheetVisible(visible: Boolean) {
        if (isSheetVisible == visible) return
        isSheetVisible = visible
        updateSubscriptionState()
    }

    fun refreshNow() {
        if (serverConnectionManager.state.value.isOffline) return
        scope.launch { fetchSessionsOnce() }
    }

    fun connect(device: JellyfinSessionDevice) {
        connectedSessionId = device.sessionId
        missingSessionStreak = 0
        hydratedItemId = null
        clearPendingSyncGuards()
        _connectedDevice.value = device
        _connectionState.value = CastConnectionState.CONNECTED
        remoteReceiver.setRemoteControlSessionActive(true)

        latestSessions[device.sessionId]?.let { applyConnectedSessionState(it) }
        updateSubscriptionState()
    }

    /** Detaches the phone controller without stopping playback on the remote Jellyfin session. */
    fun disconnect() {
        connectedSessionId = null
        hydratedItemId = null
        missingSessionStreak = 0
        clearPendingSyncGuards()
        hydrationJob?.cancel()
        hydrationJob = null
        tickerJob?.cancel()
        tickerJob = null
        playJob?.cancel()
        playJob = null
        _connectedDevice.value = null
        _connectionState.value = CastConnectionState.DISCONNECTED
        _currentItem.value = null
        _playerState.value = CastPlayerState()
        _playbackInfoData.value = null
        remoteReceiver.setRemoteControlSessionActive(false)
        updateSubscriptionState()
    }

    fun playItem(itemId: Uuid, itemKind: String, startFromBeginning: Boolean) {
        val sessionId = connectedSessionId ?: return
        playJob?.cancel()
        playJob = scope.launch {
            val resolvedItem =
                withContext(ioDispatcher) {
                    val kind =
                        BaseItemKind.fromNameOrNull(itemKind)
                            ?: BaseItemKind.entries.firstOrNull {
                                it.serialName.equals(itemKind, ignoreCase = true) ||
                                    it.name.equals(itemKind, ignoreCase = true)
                            }
                            ?: BaseItemKind.VIDEO
                    playlistManager.getInitialItem(
                        itemId = itemId,
                        itemKind = kind.toDomain(),
                        mediaSourceIndex = null,
                        startFromBeginning = startFromBeginning,
                    )
                }
            val targetItemId = resolvedItem?.itemId ?: itemId
            val startPositionTicks =
                if (startFromBeginning) 0L
                else (resolvedItem?.playbackPosition ?: 0L).coerceAtLeast(0L) * 10_000L

            try {
                withContext(ioDispatcher) {
                    jellyfinApi.sessionApi.play(
                        sessionId = sessionId,
                        playCommand = PlayCommand.PLAY_NOW,
                        itemIds = listOf(targetItemId.toJavaUuid()),
                        startPositionTicks = startPositionTicks,
                    )
                }
                refreshSoon()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to start playback on Jellyfin session $sessionId")
            }
        }
    }

    fun play() {
        sendPlaystate(PlaystateCommand.UNPAUSE)
        _playerState.update { it.copy(status = CastPlaybackStatus.PLAYING) }
        ensureTickerRunning()
    }

    fun pause() {
        sendPlaystate(PlaystateCommand.PAUSE)
        _playerState.update { it.copy(status = CastPlaybackStatus.PAUSED) }
        tickerJob?.cancel()
    }

    fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        lastSeekElapsedMs = SystemClock.elapsedRealtime()
        _playerState.update { it.copy(currentPosition = safePos) }
        sendPlaystate(PlaystateCommand.SEEK, seekPositionTicks = safePos * 10_000L)
    }

    fun seekToNext() {
        sendPlaystate(PlaystateCommand.NEXT_TRACK)
    }

    fun seekToPrevious() {
        sendPlaystate(PlaystateCommand.PREVIOUS_TRACK)
    }

    fun stop() {
        val sessionId = connectedSessionId ?: return
        sendPlaystateForSession(sessionId, PlaystateCommand.STOP)
        hydratedItemId = null
        _currentItem.value = null
        _playbackInfoData.value = null
        tickerJob?.cancel()
        _playerState.update {
            it.copy(
                status = CastPlaybackStatus.IDLE,
                currentPosition = 0L,
                duration = 0L,
                hasNextItem = false,
                hasPreviousItem = false,
            )
        }
    }

    fun setVolume(volume: Float) {
        val sessionId = connectedSessionId ?: return
        val userId = jellyfinApi.userId ?: return
        val clamped = volume.coerceIn(0f, 1f)
        val percent = (clamped * 100f).roundToInt().coerceIn(0, 100)
        lastVolumeChangeElapsedMs = SystemClock.elapsedRealtime()
        pendingVolumePercent = percent
        _playerState.update { it.copy(volume = clamped) }
        scope.launch(ioDispatcher) {
            try {
                jellyfinApi.sessionApi.sendFullGeneralCommand(
                    sessionId = sessionId,
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SET_VOLUME,
                            controllingUserId = userId.toJavaUuid(),
                            arguments = mapOf("Volume" to percent.toString()),
                        ),
                )
                refreshSoon()
            } catch (e: Exception) {
                Timber.w(e, "Failed to set volume on session $sessionId")
            }
        }
    }

    fun toggleMute() {
        val sessionId = connectedSessionId ?: return
        val nextMuted = !_playerState.value.isMuted
        lastMuteChangeElapsedMs = SystemClock.elapsedRealtime()
        pendingMutedState = nextMuted
        _playerState.update { it.copy(isMuted = nextMuted) }
        scope.launch(ioDispatcher) {
            try {
                jellyfinApi.sessionApi.sendGeneralCommand(
                    sessionId = sessionId,
                    command = GeneralCommandType.TOGGLE_MUTE,
                )
                refreshSoon()
            } catch (e: Exception) {
                Timber.w(e, "Failed to toggle mute on session $sessionId")
            }
        }
    }

    fun setAudioTrack(track: Track?) {
        val sessionId = connectedSessionId ?: return
        val userId = jellyfinApi.userId ?: return
        if (track == null) return
        lastAudioChangeElapsedMs = SystemClock.elapsedRealtime()
        pendingAudioStreamIndex = track.id
        _currentItem.update { item ->
            item?.copy(audioTracks = item.audioTracks.map { it.copy(selected = it.id == track.id) })
        }
        scope.launch(ioDispatcher) {
            try {
                jellyfinApi.sessionApi.sendFullGeneralCommand(
                    sessionId = sessionId,
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SET_AUDIO_STREAM_INDEX,
                            controllingUserId = userId.toJavaUuid(),
                            arguments = mapOf("Index" to track.id.toString()),
                        ),
                )
                refreshSoon()
            } catch (e: Exception) {
                Timber.w(e, "Failed to switch audio track on session $sessionId")
            }
        }
    }

    fun setSubtitleTrack(track: Track?) {
        val sessionId = connectedSessionId ?: return
        val userId = jellyfinApi.userId ?: return
        val index = track?.id ?: -1
        lastSubtitleChangeElapsedMs = SystemClock.elapsedRealtime()
        pendingSubtitleStreamIndex = index
        _currentItem.update { item ->
            item?.copy(
                subtitleTracks =
                    item.subtitleTracks.map {
                        it.copy(selected = track != null && it.id == track.id)
                    },
            )
        }
        scope.launch(ioDispatcher) {
            try {
                jellyfinApi.sessionApi.sendFullGeneralCommand(
                    sessionId = sessionId,
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SET_SUBTITLE_STREAM_INDEX,
                            controllingUserId = userId.toJavaUuid(),
                            arguments = mapOf("Index" to index.toString()),
                        ),
                )
                refreshSoon()
            } catch (e: Exception) {
                Timber.w(e, "Failed to switch subtitle track on session $sessionId")
            }
        }
    }

    fun sendRemoteCommand(command: GeneralCommandType) {
        val sessionId = connectedSessionId ?: return
        sendGeneralCommandForSession(sessionId, command)
    }

    internal fun handleSessionsSnapshot(sessions: List<SessionInfoDto>) {
        lastRawSessions = sessions
        val currentToken = jellyfinApi.api.accessToken?.takeIf { it.isNotBlank() }
        if (
            currentToken != null &&
                resolvedForToken != currentToken &&
                resolveOwnIdsJob?.isActive != true
        ) {
            resolveOwnIdsJob = scope.launch {
                val discovered = resolveOwnSessionIdentifiersIfNeeded()
                if (discovered && lastRawSessions.isNotEmpty()) {
                    handleSessionsSnapshot(lastRawSessions)
                }
            }
        }

        val ownDeviceIds = buildSet {
            jellyfinApi.api.deviceInfo.id.normalizeIdentifier()?.let(::add)
            jellyfinApi.jellyfin.deviceInfo?.id.normalizeIdentifier()?.let(::add)
            addAll(resolvedOwnDeviceIds)
        }
        val baseOwnNames = buildSet {
            jellyfinApi.api.deviceInfo.name.normalizeName()?.let(::add)
            jellyfinApi.jellyfin.deviceInfo?.name.normalizeName()?.let(::add)
            runCatching { appPreferences.getValue(appPreferences.customDeviceName) }
                .getOrNull()
                .normalizeName()
                ?.let(::add)
            runCatching { DeviceUtils.getDeviceName(context) }
                .getOrNull()
                .normalizeName()
                ?.let(::add)
        }
        val matchedOwnSessions = sessions.filter { session ->
            val sid = session.id
            (sid != null && sid in resolvedOwnSessionIds) ||
                session.deviceId.normalizeIdentifier() in ownDeviceIds
        }
        val ownRemoteEndPoints =
            matchedOwnSessions.mapNotNullTo(mutableSetOf()) { session ->
                session.remoteEndPoint?.trim()?.takeIf { it.isNotEmpty() }
            }
        val allOwnNames = buildSet {
            addAll(baseOwnNames)
            matchedOwnSessions.forEach { own ->
                own.deviceName.normalizeName()?.let(::add)
            }
        }
        val ownUserId = jellyfinApi.userId
        val ownClientName = runCatching { jellyfinApi.api.clientInfo.name.trim() }.getOrDefault("")
        val ownAppVersion = runCatching {
            jellyfinApi.api.clientInfo.version.trim()
        }
            .getOrDefault("")

        val controllable = sessions.filter { session ->
            session.id != null &&
                !isSelfSession(
                    session = session,
                    ownDeviceIds = ownDeviceIds,
                    matchedOwnSessions = matchedOwnSessions,
                    ownRemoteEndPoints = ownRemoteEndPoints,
                    allOwnNames = allOwnNames,
                    ownUserId = ownUserId,
                    ownClientName = ownClientName,
                    ownAppVersion = ownAppVersion,
                ) &&
                session.supportsRemoteControl &&
                session.isActive
        }

        latestSessions.clear()
        val mapped = controllable.mapNotNull { session ->
            val sessionId = session.id ?: return@mapNotNull null
            latestSessions[sessionId] = session
            session.toDevice(sessionId)
        }
        _availableDevices.value = mapped

        val activeId = connectedSessionId ?: return
        val activeSession = latestSessions[activeId]
        if (activeSession != null) {
            missingSessionStreak = 0
            val updatedDevice = activeSession.toDevice(activeId)
            if (_connectedDevice.value != updatedDevice) {
                _connectedDevice.value = updatedDevice
            }
            applyConnectedSessionState(activeSession)
        } else {
            missingSessionStreak++
            if (missingSessionStreak >= MISSING_SESSION_DISCONNECT_THRESHOLD) {
                disconnect()
            }
        }
    }

    private fun clearPendingSyncGuards() {
        lastVolumeChangeElapsedMs = 0L
        pendingVolumePercent = null
        lastMuteChangeElapsedMs = 0L
        pendingMutedState = null
        lastAudioChangeElapsedMs = 0L
        pendingAudioStreamIndex = null
        lastSubtitleChangeElapsedMs = 0L
        pendingSubtitleStreamIndex = null
    }

    private fun resolveEffectiveAudioIndex(
        serverAudioIndex: Int?,
        currentSelectedIndex: Int?,
    ): Int? {
        val withinGuard =
            (SystemClock.elapsedRealtime() - lastAudioChangeElapsedMs) < TRACK_GUARD_WINDOW_MS
        val pending = pendingAudioStreamIndex
        if (withinGuard && pending != null) {
            if (serverAudioIndex == pending) {
                pendingAudioStreamIndex = null
                return serverAudioIndex
            }
            return pending
        }
        pendingAudioStreamIndex = null
        return serverAudioIndex ?: currentSelectedIndex
    }

    private fun resolveEffectiveSubtitleIndex(
        serverSubtitleIndex: Int?,
        currentSelectedIndex: Int?,
    ): Int? {
        val withinGuard =
            (SystemClock.elapsedRealtime() - lastSubtitleChangeElapsedMs) < TRACK_GUARD_WINDOW_MS
        val pending = pendingSubtitleStreamIndex
        if (withinGuard && pending != null) {
            if (serverSubtitleIndex == pending) {
                pendingSubtitleStreamIndex = null
                return serverSubtitleIndex
            }
            return pending
        }
        pendingSubtitleStreamIndex = null
        return serverSubtitleIndex ?: currentSelectedIndex
    }

    /**
     * Prevents stale in-flight WebSocket session snapshots from snapping the volume slider back
     * before the remote client finishes applying SET_VOLUME and reporting its updated progress.
     */
    private fun resolveEffectiveVolume(serverVolumePercent: Int?, currentVolume: Float): Float {
        if (serverVolumePercent == null) return currentVolume
        val withinGuard =
            (SystemClock.elapsedRealtime() - lastVolumeChangeElapsedMs) < VOLUME_GUARD_WINDOW_MS
        val target = pendingVolumePercent
        if (withinGuard && target != null) {
            if (serverVolumePercent == target) {
                pendingVolumePercent = null
                return (serverVolumePercent / 100f).coerceIn(0f, 1f)
            }
            return currentVolume
        }
        pendingVolumePercent = null
        return (serverVolumePercent / 100f).coerceIn(0f, 1f)
    }

    private fun resolveEffectiveMuted(serverMuted: Boolean?, currentMuted: Boolean): Boolean {
        if (serverMuted == null) return currentMuted
        val withinGuard =
            (SystemClock.elapsedRealtime() - lastMuteChangeElapsedMs) < VOLUME_GUARD_WINDOW_MS
        val target = pendingMutedState
        if (withinGuard && target != null) {
            if (serverMuted == target) {
                pendingMutedState = null
                return serverMuted
            }
            return currentMuted
        }
        pendingMutedState = null
        return serverMuted
    }

    private fun SessionInfoDto.toDevice(sessionId: String): JellyfinSessionDevice {
        val clientLabel = client?.takeIf { it.isNotBlank() } ?: "Jellyfin"
        val deviceLabel = deviceName?.takeIf { it.isNotBlank() } ?: clientLabel
        val nowPlayingTitle = nowPlayingItem?.formatNowPlayingTitle()
        val subtitle =
            if (!nowPlayingTitle.isNullOrBlank()) {
                "$clientLabel · $nowPlayingTitle"
            } else {
                clientLabel
            }
        return JellyfinSessionDevice(
            sessionId = sessionId,
            deviceId = deviceId.orEmpty(),
            deviceName = deviceLabel,
            clientName = clientLabel,
            subtitle = subtitle,
            supportedCommands = supportedCommands.map { it.toDomain() }.toSet(),
        )
    }

    private fun BaseItemDto.formatNowPlayingTitle(): String? {
        val itemName = name?.takeIf { it.isNotBlank() } ?: return null
        val series = seriesName?.takeIf { it.isNotBlank() }
        return if (series != null) "$series - $itemName" else itemName
    }

    private fun applyConnectedSessionState(session: SessionInfoDto) {
        val nowPlaying = session.nowPlayingItem
        val playState = session.playState

        if (nowPlaying == null) {
            hydratedItemId = null
            lastAudioChangeElapsedMs = 0L
            pendingAudioStreamIndex = null
            lastSubtitleChangeElapsedMs = 0L
            pendingSubtitleStreamIndex = null
            hydrationJob?.cancel()
            tickerJob?.cancel()
            _currentItem.value = null
            _playbackInfoData.value = null
            val effectiveVolume =
                resolveEffectiveVolume(
                    serverVolumePercent = playState?.volumeLevel,
                    currentVolume = _playerState.value.volume,
                )
            val effectiveMuted =
                resolveEffectiveMuted(
                    serverMuted = playState?.isMuted,
                    currentMuted = _playerState.value.isMuted,
                )
            _playerState.update { current ->
                current.copy(
                    status = CastPlaybackStatus.IDLE,
                    currentPosition = 0L,
                    duration = 0L,
                    volume = effectiveVolume,
                    isMuted = effectiveMuted,
                    hasNextItem = false,
                    hasPreviousItem = false,
                    canSeek = true,
                )
            }
            return
        }

        val itemId = nowPlaying.id
        val status =
            if (playState?.isPaused == true) CastPlaybackStatus.PAUSED
            else CastPlaybackStatus.PLAYING
        val durationMs = (nowPlaying.runTimeTicks ?: 0L) / 10_000L
        val serverPositionMs = ((playState?.positionTicks ?: 0L) / 10_000L).coerceAtLeast(0L)
        val withinSeekGuard =
            (SystemClock.elapsedRealtime() - lastSeekElapsedMs) < SEEK_GUARD_WINDOW_MS
        val effectivePosMs =
            if (withinSeekGuard) _playerState.value.currentPosition else serverPositionMs

        val volumeFloat =
            resolveEffectiveVolume(
                serverVolumePercent = playState?.volumeLevel,
                currentVolume = _playerState.value.volume,
            )
        val effectiveMuted =
            resolveEffectiveMuted(
                serverMuted = playState?.isMuted,
                currentMuted = _playerState.value.isMuted,
            )
        val queueSize = session.nowPlayingQueue?.size ?: 0

        _playerState.update { current ->
            current.copy(
                status = status,
                currentPosition = effectivePosMs,
                duration = if (durationMs > 0L) durationMs else current.duration,
                volume = volumeFloat,
                isMuted = effectiveMuted,
                hasNextItem = queueSize > 1 || current.hasNextItem,
                hasPreviousItem = queueSize > 1 || current.hasPreviousItem,
                canSeek = playState?.canSeek ?: true,
            )
        }

        if (status == CastPlaybackStatus.PLAYING) {
            ensureTickerRunning()
        } else {
            tickerJob?.cancel()
        }

        val serverAudioIndex = playState?.audioStreamIndex
        val serverSubtitleIndex = playState?.subtitleStreamIndex

        if (hydratedItemId != itemId.toKotlinUuid()) {
            hydratedItemId = itemId.toKotlinUuid()
            lastAudioChangeElapsedMs = 0L
            pendingAudioStreamIndex = null
            lastSubtitleChangeElapsedMs = 0L
            pendingSubtitleStreamIndex = null
            hydrateNowPlayingItem(
                itemId = itemId.toKotlinUuid(),
                dto = nowPlaying,
                audioIndex = serverAudioIndex,
                subtitleIndex = serverSubtitleIndex,
            )
        } else {
            val currentAudioIndex = _currentItem.value?.audioTracks?.firstOrNull { it.selected }?.id
            val currentSubtitleIndex =
                _currentItem.value?.subtitleTracks?.firstOrNull { it.selected }?.id
            val effectiveAudioIndex =
                resolveEffectiveAudioIndex(serverAudioIndex, currentAudioIndex)
            val effectiveSubtitleIndex =
                resolveEffectiveSubtitleIndex(serverSubtitleIndex, currentSubtitleIndex)
            _currentItem.update { current ->
                current?.copy(
                    audioTracks =
                        current.audioTracks.map {
                            it.copy(
                                selected =
                                    effectiveAudioIndex != null && it.id == effectiveAudioIndex,
                            )
                        },
                    subtitleTracks =
                        current.subtitleTracks.map {
                            it.copy(
                                selected =
                                    effectiveSubtitleIndex != null &&
                                        effectiveSubtitleIndex >= 0 &&
                                        it.id == effectiveSubtitleIndex,
                            )
                        },
                )
            }
        }

        val effectivePlaybackAudioIndex =
            resolveEffectiveAudioIndex(
                serverAudioIndex,
                _currentItem.value?.audioTracks?.firstOrNull { it.selected }?.id,
            )
        val streams = nowPlaying.mediaStreams.orEmpty()
        if (streams.isNotEmpty() || _playbackInfoData.value == null) {
            val clientName = session.client?.takeIf { it.isNotBlank() } ?: "Jellyfin"
            val playMethod = playState?.playMethod ?: PlayMethod.DIRECT_PLAY
            _playbackInfoData.value =
                CastPlaybackInfoMapper.fromStreams(
                    context = context,
                    playerBackend = clientName,
                    playMethod = playMethod.toDomain(),
                    container = nowPlaying.container,
                    sizeBytes = null,
                    sourceBitrate = null,
                    transcodingUrl = null,
                    streams = streams,
                    selectedAudioStreamIndex = effectivePlaybackAudioIndex,
                    transcodingInfo = session.transcodingInfo?.toDomain(),
                )
        }
    }

    private fun hydrateNowPlayingItem(
        itemId: Uuid,
        dto: BaseItemDto,
        audioIndex: Int?,
        subtitleIndex: Int?,
    ) {
        hydrationJob?.cancel()
        hydrationJob = scope.launch {
            try {
                val itemKind =
                    when (dto.type) {
                        BaseItemKind.EPISODE -> BaseItemKind.EPISODE
                        BaseItemKind.MOVIE -> BaseItemKind.MOVIE
                        else -> BaseItemKind.VIDEO
                    }
                val playerItem =
                    withContext(ioDispatcher) {
                        playlistManager.getInitialItem(
                            itemId = itemId,
                            itemKind = itemKind.toDomain(),
                            mediaSourceIndex = null,
                            startFromBeginning = false,
                        )
                    } ?: return@launch

                val streams =
                    dto.mediaStreams?.takeIf { it.isNotEmpty() }
                        ?: withContext(ioDispatcher) {
                                runCatching {
                                    jellyfinApi.libraryApi
                                        .getItem(itemId.toJavaUuid(), jellyfinApi.javaUserId)
                                        .content
                                        .mediaStreams
                                }
                                    .getOrNull()
                            }
                            .orEmpty()

                val effectiveAudioIndex = resolveEffectiveAudioIndex(audioIndex, null)
                val effectiveSubtitleIndex = resolveEffectiveSubtitleIndex(subtitleIndex, null)
                val (audioTracks, subtitleTracks) =
                    buildTracks(streams, effectiveAudioIndex, effectiveSubtitleIndex)
                val videoStream = streams.firstOrNull { it.type == MediaStreamType.VIDEO }

                val nextItem =
                    if (itemKind == BaseItemKind.EPISODE) {
                        withContext(ioDispatcher) {
                            runCatching { playlistManager.getNextPlayerItem() }.getOrNull()
                        }
                    } else null
                val prevItem =
                    if (itemKind == BaseItemKind.EPISODE) {
                        withContext(ioDispatcher) {
                            runCatching { playlistManager.getPreviousPlayerItem() }.getOrNull()
                        }
                    } else null

                if (connectedSessionId == null || hydratedItemId != itemId) return@launch

                _currentItem.value =
                    CastMediaItem(
                        item = playerItem,
                        playbackInfo = null,
                        subtitleTracks = subtitleTracks,
                        audioTracks = audioTracks,
                        videoWidth = videoStream?.width,
                        videoHeight = videoStream?.height,
                    )
                _playerState.update { state ->
                    state.copy(
                        hasNextItem = nextItem != null || state.hasNextItem,
                        hasPreviousItem = prevItem != null || state.hasPreviousItem,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed to hydrate Jellyfin session item $itemId")
            }
        }
    }

    private fun buildTracks(
        streams: List<MediaStream>,
        activeAudioIndex: Int?,
        activeSubtitleIndex: Int?,
    ): Pair<List<Track>, List<Track>> {
        val audio = mutableListOf<Track>()
        val subtitles = mutableListOf<Track>()
        for (stream in streams) {
            when (stream.type) {
                MediaStreamType.AUDIO -> {
                    audio.add(
                        Track(
                            id = stream.index,
                            label = stream.title ?: stream.displayTitle,
                            language = stream.language,
                            codec = stream.codec,
                            selected =
                                if (activeAudioIndex != null) stream.index == activeAudioIndex
                                else stream.isDefault,
                            supported = true,
                            isExternal = stream.isExternal,
                            isForced = stream.isForced,
                            isHearingImpaired = stream.isHearingImpaired,
                            isDefault = stream.isDefault,
                            channelLayout = stream.channelLayout,
                            channelCount = stream.channels,
                        ),
                    )
                }
                MediaStreamType.SUBTITLE -> {
                    subtitles.add(
                        Track(
                            id = stream.index,
                            label = stream.title ?: stream.displayTitle,
                            language = stream.language,
                            codec = stream.codec,
                            selected =
                                if (activeSubtitleIndex != null) {
                                    activeSubtitleIndex >= 0 && stream.index == activeSubtitleIndex
                                } else {
                                    stream.isDefault
                                },
                            supported = true,
                            isExternal = stream.isExternal,
                            isForced = stream.isForced,
                            isHearingImpaired = stream.isHearingImpaired,
                            isDefault = stream.isDefault,
                        ),
                    )
                }
                else -> Unit
            }
        }
        return audio to subtitles
    }

    private fun ensureTickerRunning() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                val state = _playerState.value
                if (state.status == CastPlaybackStatus.PLAYING && state.duration > 0L) {
                    val nextPos = (state.currentPosition + 1_000L).coerceAtMost(state.duration)
                    _playerState.update { it.copy(currentPosition = nextPos) }
                }
            }
        }
    }

    private fun needsActiveSubscription(): Boolean = isSheetVisible || connectedSessionId != null

    private fun updateSubscriptionState() {
        if (needsActiveSubscription() && !serverConnectionManager.state.value.isOffline) {
            startSubscriptionLoop()
        } else {
            stopSubscriptionLoop()
        }
    }

    private fun startSubscriptionLoop() {
        jellyfinApi.webSocket.ensureStarted()
        sendSessionsStart()
        if (subscriptionJob?.isActive == true) return
        subscriptionJob = scope.launch {
            fetchSessionsOnce()
            while (isActive && needsActiveSubscription()) {
                delay(FALLBACK_POLL_INTERVAL_MS)
                val sinceLastWs = SystemClock.elapsedRealtime() - lastSessionsMessageElapsedMs
                if (sinceLastWs >= FALLBACK_STALE_THRESHOLD_MS) {
                    fetchSessionsOnce()
                    sendSessionsStart()
                }
            }
        }
    }

    private fun stopSubscriptionLoop() {
        subscriptionJob?.cancel()
        subscriptionJob = null
        jellyfinApi.webSocket.send(SessionsStopMessage())
    }

    private fun sendSessionsStart() {
        jellyfinApi.webSocket.send(SessionsStartMessage("0,1500"))
    }

    private suspend fun fetchSessionsOnce() {
        if (serverConnectionManager.state.value.isOffline || jellyfinApi.userId == null) return
        try {
            resolveOwnSessionIdentifiersIfNeeded()
            val sessions =
                withContext(ioDispatcher) {
                    jellyfinApi.sessionApi
                        .getSessions(controllableByUserId = jellyfinApi.javaUserId)
                        .content
                }
            handleSessionsSnapshot(sessions)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to fetch Jellyfin sessions")
        }
    }

    internal suspend fun resolveOwnSessionIdentifiersIfNeeded(): Boolean {
        val currentToken = jellyfinApi.api.accessToken?.takeIf { it.isNotBlank() } ?: return false
        if (resolvedForToken == currentToken) return false

        val ownDeviceId = jellyfinApi.api.deviceInfo.id.trim()
        var discoveredNew = false

        withContext(ioDispatcher) {
            if (ownDeviceId.isNotEmpty()) {
                try {
                    val ownSessions =
                        jellyfinApi.sessionApi.getSessions(deviceId = ownDeviceId).content
                    for (session in ownSessions) {
                        session.id
                            ?.takeIf { it.isNotBlank() }
                            ?.let { id ->
                                if (resolvedOwnSessionIds.add(id)) {
                                    discoveredNew = true
                                }
                            }
                        session.deviceId.normalizeIdentifier()?.let { normalizedDeviceId ->
                            if (resolvedOwnDeviceIds.add(normalizedDeviceId)) {
                                discoveredNew = true
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.d(e, "Could not query own Jellyfin session by deviceId")
                }
            }

            try {
                val devices =
                    jellyfinApi.deviceApi.getDevices(userId = jellyfinApi.javaUserId).content.items
                for (device in devices) {
                    if (device.accessToken == currentToken) {
                        device.id.normalizeIdentifier()?.let { normalizedDeviceId ->
                            if (resolvedOwnDeviceIds.add(normalizedDeviceId)) {
                                discoveredNew = true
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Non-admin accounts lack permission for GET /Devices; fallback checks handle it.
            }
        }

        resolvedForToken = currentToken
        return discoveredNew
    }

    private fun isSelfSession(
        session: SessionInfoDto,
        ownDeviceIds: Set<String>,
        matchedOwnSessions: List<SessionInfoDto>,
        ownRemoteEndPoints: Set<String>,
        allOwnNames: Set<String>,
        ownUserId: Uuid?,
        ownClientName: String,
        ownAppVersion: String,
    ): Boolean {
        val sessionId = session.id
        if (sessionId != null && sessionId in resolvedOwnSessionIds) return true
        if (session.deviceId.normalizeIdentifier() in ownDeviceIds) return true

        val sessionCommands = session.supportedCommands.toSet()
        val isTvNavCapable = REMOTE_NAV_REQUIRED_COMMANDS.all { it in sessionCommands }
        if (isTvNavCapable) return false

        val sameUser = ownUserId == null || session.userId?.toKotlinUuid() == ownUserId
        val sessionClient = session.client?.trim().orEmpty()
        val sameClient =
            ownClientName.isNotEmpty() && sessionClient.equals(ownClientName, ignoreCase = true)
        val sessionDeviceName = session.deviceName.normalizeName()
        val sameDeviceName = sessionDeviceName != null && sessionDeviceName in allOwnNames

        if (!sameUser || !sameClient || !sameDeviceName) return false

        // Fallback A: current accessToken was minted under a previous deviceId for a non-admin
        // user whose /Devices endpoint is inaccessible and no session matched ownDeviceIds.
        if (matchedOwnSessions.isEmpty()) {
            val sessionVersion = session.applicationVersion?.trim().orEmpty()
            val versionMatches =
                ownAppVersion.isEmpty() ||
                    sessionVersion.isEmpty() ||
                    sessionVersion.equals(ownAppVersion, ignoreCase = true)
            if (versionMatches) {
                Timber.d(
                    "Filtering self session %s via metadata fallback (deviceId=%s)",
                    session.id,
                    session.deviceId,
                )
                return true
            }
        }

        // Fallback B: sibling app build (e.g. Release + Debug) on the same physical device using a
        // different signing-key-scoped ANDROID_ID while sharing the exact client IP endpoint.
        val remoteEndPoint = session.remoteEndPoint?.trim().orEmpty()
        if (remoteEndPoint.isNotEmpty() && remoteEndPoint in ownRemoteEndPoints) {
            Timber.d(
                "Filtering sibling self-device session %s sharing endpoint %s (deviceId=%s)",
                session.id,
                remoteEndPoint,
                session.deviceId,
            )
            return true
        }

        return false
    }

    private fun String?.normalizeIdentifier(): String? =
        this?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

    private fun String?.normalizeName(): String? =
        this?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

    private fun refreshSoon() {
        scope.launch {
            delay(350L)
            fetchSessionsOnce()
        }
    }

    private fun sendPlaystate(command: PlaystateCommand, seekPositionTicks: Long? = null) {
        val sessionId = connectedSessionId ?: return
        sendPlaystateForSession(sessionId, command, seekPositionTicks)
    }

    private fun sendPlaystateForSession(
        sessionId: String,
        command: PlaystateCommand,
        seekPositionTicks: Long? = null,
    ) {
        scope.launch(ioDispatcher) {
            try {
                jellyfinApi.sessionApi.sendPlaystateCommand(
                    sessionId = sessionId,
                    command = command,
                    seekPositionTicks = seekPositionTicks,
                )
            } catch (e: Exception) {
                Timber.w(e, "Failed to send playstate $command to session $sessionId")
            }
        }
    }

    private fun sendGeneralCommandForSession(sessionId: String, command: GeneralCommandType) {
        scope.launch(ioDispatcher) {
            try {
                jellyfinApi.sessionApi.sendGeneralCommand(
                    sessionId = sessionId,
                    command = command,
                )
            } catch (e: Exception) {
                Timber.w(e, "Failed to send general command $command to session $sessionId")
            }
        }
    }

    companion object {
        private const val FALLBACK_POLL_INTERVAL_MS = 4_000L
        private const val FALLBACK_STALE_THRESHOLD_MS = 3_500L
        private const val SEEK_GUARD_WINDOW_MS = 1_500L
        private const val VOLUME_GUARD_WINDOW_MS = 2_500L
        private const val TRACK_GUARD_WINDOW_MS = 3_000L
        private const val MISSING_SESSION_DISCONNECT_THRESHOLD = 3
        private val REMOTE_NAV_REQUIRED_COMMANDS =
            setOf(
                GeneralCommandType.MOVE_UP,
                GeneralCommandType.MOVE_DOWN,
                GeneralCommandType.MOVE_LEFT,
                GeneralCommandType.MOVE_RIGHT,
                GeneralCommandType.SELECT,
                GeneralCommandType.BACK,
            )
    }
}
