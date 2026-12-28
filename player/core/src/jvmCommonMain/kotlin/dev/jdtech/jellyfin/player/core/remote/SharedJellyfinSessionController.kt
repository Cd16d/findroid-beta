package dev.jdtech.jellyfin.player.core.remote

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.models.toDomain
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.models.toSdk
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.PlatformDeviceInfo
import dev.jdtech.jellyfin.platform.monotonicMillis
import dev.jdtech.jellyfin.player.core.controller.PlayerChapterInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerTrackInfo
import dev.jdtech.jellyfin.player.core.controller.RemoteDevice
import dev.jdtech.jellyfin.player.core.controller.RemoteDeviceKind
import dev.jdtech.jellyfin.player.core.controller.RemoteMediaSummary
import dev.jdtech.jellyfin.player.core.controller.RemotePlaybackState
import dev.jdtech.jellyfin.player.core.controller.RemoteSessionController
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.GeneralCommand
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.SessionInfoDto

/**
 * Shared JVM/Android implementation of [RemoteSessionController] backed by Jellyfin's Sessions REST
 * API (`/Sessions`, `/Sessions/{id}/Playing`, `/Sessions/{id}/Command`).
 */
class SharedJellyfinSessionController(
    private val jellyfinApi: JellyfinApi,
    private val serverConnectionManager: ServerConnectionMonitor,
    private val deviceInfo: PlatformDeviceInfo,
    private val appScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : RemoteSessionController {
    private val _state = MutableStateFlow(RemotePlaybackState())
    override val state: StateFlow<RemotePlaybackState> = _state.asStateFlow()

    private var pollingJob: Job? = null
    @Volatile private var connectedSessionId: String? = null
    @Volatile private var lastVolumeCommandMs: Long = 0L

    override fun startDiscovery() {
        if (pollingJob?.isActive == true) return
        pollingJob = appScope.launch {
            while (isActive) {
                fetchSessions()
                val intervalMs = if (connectedSessionId != null) CONNECTED_POLL_MS else IDLE_POLL_MS
                delay(intervalMs)
            }
        }
    }

    override fun stopDiscovery() {
        if (connectedSessionId == null) {
            pollingJob?.cancel()
            pollingJob = null
        }
    }

    override fun refreshDevices() {
        appScope.launch {
            _state.update { it.copy(isRefreshingDevices = true) }
            try {
                fetchSessions()
            } finally {
                _state.update { it.copy(isRefreshingDevices = false) }
            }
        }
    }

    override fun connect(device: RemoteDevice) {
        connectedSessionId = device.id
        _state.update {
            it.copy(
                connectedDevice = device.copy(isConnected = true),
                isConnecting = false,
                isExpandedPanelOpen = false,
            )
        }
        startDiscovery()
        appScope.launch { fetchSessions() }
    }

    override fun disconnect() {
        connectedSessionId = null
        _state.update {
            it.copy(
                connectedDevice = null,
                isConnecting = false,
                isPlaying = false,
                isBuffering = false,
                currentMedia = null,
                isExpandedPanelOpen = false,
                isRemoteControlMode = false,
                positionMs = 0L,
                durationMs = 0L,
            )
        }
    }

    override fun playItem(itemId: Uuid, startPositionMs: Long) {
        val sessionId = connectedSessionId ?: return
        appScope.launch(ioDispatcher) {
            runCatching {
                jellyfinApi.sessionApi.play(
                    sessionId = sessionId,
                    playCommand = PlayCommand.PLAY_NOW,
                    itemIds = listOf(itemId.toJavaUuid()),
                    startPositionTicks = startPositionMs.coerceAtLeast(0L) * TICKS_PER_MS,
                )
            }
                .onFailure { Logger.w(TAG, "Failed to start remote playback for $itemId", it) }
            delay(400L)
            fetchSessions()
        }
    }

    override fun playPause() {
        sendPlaystate(PlaystateCommand.PLAY_PAUSE)
    }

    override fun stop() {
        sendPlaystate(PlaystateCommand.STOP)
    }

    override fun seekTo(positionMs: Long) {
        val sessionId = connectedSessionId ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = clamped) }
        appScope.launch(ioDispatcher) {
            runCatching {
                jellyfinApi.sessionApi.sendPlaystateCommand(
                    sessionId = sessionId,
                    command = PlaystateCommand.SEEK,
                    seekPositionTicks = clamped * TICKS_PER_MS,
                )
            }
                .onFailure { Logger.w(TAG, "Remote seek failed", it) }
        }
    }

    override fun seekBy(deltaMs: Long) {
        val current = _state.value
        val target =
            (current.positionMs + deltaMs).coerceIn(0L, current.durationMs.coerceAtLeast(0L))
        seekTo(target)
    }

    override fun next() {
        sendPlaystate(PlaystateCommand.NEXT_TRACK)
    }

    override fun previous() {
        sendPlaystate(PlaystateCommand.PREVIOUS_TRACK)
    }

    override fun setVolume(volumePercent: Int) {
        val sessionId = connectedSessionId ?: return
        val userId = jellyfinApi.javaUserId ?: return
        val clamped = volumePercent.coerceIn(0, 100)
        lastVolumeCommandMs = monotonicMillis()
        _state.update { it.copy(volumeLevel = clamped, isMuted = clamped == 0) }
        appScope.launch(ioDispatcher) {
            runCatching {
                jellyfinApi.sessionApi.sendFullGeneralCommand(
                    sessionId = sessionId,
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SET_VOLUME,
                            controllingUserId = userId,
                            arguments = mapOf("Volume" to clamped.toString()),
                        ),
                )
            }
                .onFailure { Logger.w(TAG, "Remote setVolume failed", it) }
        }
    }

    override fun toggleMute() {
        sendRemoteCommand(FindroidRemoteCommand.TOGGLE_MUTE)
        _state.update { it.copy(isMuted = !it.isMuted) }
    }

    override fun selectAudioTrack(streamIndex: Int) {
        val sessionId = connectedSessionId ?: return
        val userId = jellyfinApi.javaUserId ?: return
        appScope.launch(ioDispatcher) {
            runCatching {
                jellyfinApi.sessionApi.sendFullGeneralCommand(
                    sessionId = sessionId,
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SET_AUDIO_STREAM_INDEX,
                            controllingUserId = userId,
                            arguments = mapOf("Index" to streamIndex.toString()),
                        ),
                )
            }
                .onFailure { Logger.w(TAG, "Remote selectAudioTrack failed", it) }
            delay(300L)
            fetchSessions()
        }
    }

    override fun selectSubtitleTrack(streamIndex: Int?) {
        val sessionId = connectedSessionId ?: return
        val userId = jellyfinApi.javaUserId ?: return
        val idx = streamIndex ?: -1
        appScope.launch(ioDispatcher) {
            runCatching {
                jellyfinApi.sessionApi.sendFullGeneralCommand(
                    sessionId = sessionId,
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SET_SUBTITLE_STREAM_INDEX,
                            controllingUserId = userId,
                            arguments = mapOf("Index" to idx.toString()),
                        ),
                )
            }
                .onFailure { Logger.w(TAG, "Remote selectSubtitleTrack failed", it) }
            delay(300L)
            fetchSessions()
        }
    }

    override fun sendRemoteCommand(command: FindroidRemoteCommand) {
        val sessionId = connectedSessionId ?: return
        val sdkCommand = command.toSdk() ?: return
        val userId = jellyfinApi.javaUserId ?: return
        appScope.launch(ioDispatcher) {
            runCatching {
                jellyfinApi.sessionApi.sendFullGeneralCommand(
                    sessionId = sessionId,
                    data =
                        GeneralCommand(
                            name = sdkCommand,
                            controllingUserId = userId,
                            arguments = emptyMap(),
                        ),
                )
            }
                .onFailure { Logger.w(TAG, "Remote command $command failed", it) }
        }
    }

    override fun setExpandedPanelOpen(open: Boolean) {
        _state.update { it.copy(isExpandedPanelOpen = open && it.isConnected) }
    }

    override fun setRemoteControlMode(enabled: Boolean) {
        _state.update { it.copy(isRemoteControlMode = enabled && it.isConnected) }
    }

    private fun sendPlaystate(command: PlaystateCommand) {
        val sessionId = connectedSessionId ?: return
        appScope.launch(ioDispatcher) {
            runCatching {
                jellyfinApi.sessionApi.sendPlaystateCommand(
                    sessionId = sessionId,
                    command = command,
                )
            }
                .onFailure { Logger.w(TAG, "Remote playstate command $command failed", it) }
            delay(250L)
            fetchSessions()
        }
    }

    private suspend fun fetchSessions() {
        if (serverConnectionManager.state.value.isOffline || jellyfinApi.userId == null) return
        try {
            val sessions =
                withContext(ioDispatcher) {
                    jellyfinApi.sessionApi
                        .getSessions(controllableByUserId = jellyfinApi.javaUserId)
                        .content
                }
            val ownDeviceId = deviceInfo.deviceId
            val remoteSessions = sessions.filter { s ->
                s.id != null &&
                    s.supportsRemoteControl &&
                    !s.deviceId.equals(ownDeviceId, ignoreCase = true)
            }

            val devices = remoteSessions.map { it.toRemoteDevice(connectedSessionId) }
            val activeSession = connectedSessionId?.let { id ->
                sessions.firstOrNull { it.id == id }
            }

            if (connectedSessionId != null && activeSession == null) {
                disconnect()
                _state.update { it.copy(availableDevices = devices) }
                return
            }

            if (activeSession != null) {
                val baseUrl = jellyfinApi.api.baseUrl?.trimEnd('/').orEmpty()
                val summary = activeSession.toMediaSummary(baseUrl)
                val playState = activeSession.playState
                val allowVolumeUpdate = (monotonicMillis() - lastVolumeCommandMs) > 1_500L
                _state.update { current ->
                    current.copy(
                        availableDevices = devices,
                        connectedDevice = activeSession.toRemoteDevice(connectedSessionId),
                        isPlaying = summary != null && playState?.isPaused == false,
                        isBuffering = false,
                        positionMs = (playState?.positionTicks ?: 0L) / TICKS_PER_MS,
                        durationMs = summary?.durationMs ?: 0L,
                        volumeLevel =
                            if (allowVolumeUpdate) playState?.volumeLevel ?: current.volumeLevel
                            else current.volumeLevel,
                        isMuted =
                            if (allowVolumeUpdate) playState?.isMuted ?: current.isMuted
                            else current.isMuted,
                        currentMedia = summary,
                    )
                }
            } else {
                _state.update { it.copy(availableDevices = devices) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(TAG, "Failed to poll Jellyfin sessions", e)
        }
    }

    private fun SessionInfoDto.toRemoteDevice(activeId: String?): RemoteDevice {
        val label =
            deviceName?.takeIf { it.isNotBlank() }
                ?: client?.takeIf { it.isNotBlank() }
                ?: "Jellyfin Device"
        val playingTitle = nowPlayingItem?.name?.takeIf { it.isNotBlank() }
        val subtitle =
            if (playingTitle != null) "${client.orEmpty()} • $playingTitle".trim(' ', '•')
            else client
        return RemoteDevice(
            id = id.orEmpty(),
            name = label,
            clientName = client.orEmpty(),
            subtitle = subtitle,
            kind = RemoteDeviceKind.JELLYFIN_SESSION,
            supportedCommands = supportedCommands.map { it.toDomain() }.toSet(),
            isConnected = id == activeId,
        )
    }

    private fun SessionInfoDto.toMediaSummary(baseUrl: String): RemoteMediaSummary? {
        val item = nowPlayingItem ?: return null
        val playState = playState
        val itemId = item.id.toKotlinUuid()
        val artTag = item.imageTags?.get(ImageType.PRIMARY) ?: item.seriesPrimaryImageTag
        val artItemId =
            if (item.imageTags?.get(ImageType.PRIMARY) != null) item.id
            else item.seriesId ?: item.id
        val backdropTag =
            item.backdropImageTags?.firstOrNull() ?: item.parentBackdropImageTags?.firstOrNull()
        val backdropItemId =
            if (item.backdropImageTags?.isNotEmpty() == true) item.id
            else item.parentBackdropItemId ?: item.seriesId ?: item.id

        val artworkUrl =
            if (baseUrl.isNotBlank() && !artTag.isNullOrBlank()) {
                "$baseUrl/Items/$artItemId/Images/Primary?tag=$artTag&maxWidth=320"
            } else null
        val backdropUrl =
            if (baseUrl.isNotBlank() && !backdropTag.isNullOrBlank()) {
                "$baseUrl/Items/$backdropItemId/Images/Backdrop/0?tag=$backdropTag&maxWidth=960"
            } else artworkUrl

        val streams = item.mediaStreams.orEmpty()
        val audioTracks =
            streams
                .filter { it.type == MediaStreamType.AUDIO }
                .map { s ->
                    PlayerTrackInfo(
                        id = s.index,
                        title = s.displayTitle ?: s.title ?: s.language ?: "Audio ${s.index}",
                        language = s.language,
                        codec = s.codec,
                        isDefault = s.isDefault,
                        isSelected = s.index == playState?.audioStreamIndex,
                        channels = s.channels,
                    )
                }
        val subtitleTracks =
            streams
                .filter { it.type == MediaStreamType.SUBTITLE }
                .map { s ->
                    PlayerTrackInfo(
                        id = s.index,
                        title = s.displayTitle ?: s.title ?: s.language ?: "Subtitle ${s.index}",
                        language = s.language,
                        codec = s.codec,
                        isDefault = s.isDefault,
                        isForced = s.isForced,
                        isExternal = s.isExternal,
                        isSelected = s.index == playState?.subtitleStreamIndex,
                    )
                }
        val chapters =
            item.chapters.orEmpty().mapIndexed { index, ch ->
                PlayerChapterInfo(
                    title = ch.name?.takeIf { it.isNotBlank() } ?: "Chapter ${index + 1}",
                    startPositionMs = ch.startPositionTicks / TICKS_PER_MS,
                )
            }

        val subtitle =
            if (item.seriesName != null) {
                buildString {
                    append(item.seriesName)
                    if (item.parentIndexNumber != null && item.indexNumber != null) {
                        append(" • S${item.parentIndexNumber}E${item.indexNumber}")
                    }
                }
            } else {
                item.productionYear?.toString()
            }

        val blurHash =
            artTag?.let { item.imageBlurHashes?.get(ImageType.PRIMARY)?.get(it) }
                ?: backdropTag?.let { item.imageBlurHashes?.get(ImageType.BACKDROP)?.get(it) }
        val episodeInfo =
            if (item.parentIndexNumber != null && item.indexNumber != null) {
                "S${item.parentIndexNumber.toString().padStart(2, '0')}:E${item.indexNumber.toString().padStart(2, '0')}"
            } else null
        val itemKind = item.type.toDomain()
        val aspectRatio =
            if (itemKind == FindroidItemKind.MOVIE && artworkUrl != null) 2f / 3f else 16f / 9f

        return RemoteMediaSummary(
            itemId = itemId,
            title = item.name.orEmpty(),
            subtitle = subtitle,
            itemKind = itemKind,
            artworkUrl = artworkUrl,
            backdropUrl = backdropUrl,
            blurHash = blurHash,
            seriesName = item.seriesName,
            episodeInfo = episodeInfo,
            aspectRatio = aspectRatio,
            mediaSourceId = playState?.mediaSourceId,
            playMethod =
                playState?.playMethod?.toDomain()
                    ?: dev.jdtech.jellyfin.models.FindroidPlayMethod.DIRECT_PLAY,
            durationMs = (item.runTimeTicks ?: 0L) / TICKS_PER_MS,
            chapters = chapters,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            selectedAudioTrackId = playState?.audioStreamIndex,
            selectedSubtitleTrackId = playState?.subtitleStreamIndex,
            transcodingInfo = transcodingInfo?.toDomain(),
        )
    }

    private companion object {
        const val TAG = "SharedJellyfinSession"
        const val TICKS_PER_MS = 10_000L
        const val IDLE_POLL_MS = 10_000L
        const val CONNECTED_POLL_MS = 2_000L
    }
}
