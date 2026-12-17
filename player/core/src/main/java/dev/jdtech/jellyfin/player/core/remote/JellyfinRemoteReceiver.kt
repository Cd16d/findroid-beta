package dev.jdtech.jellyfin.player.core.remote

import android.content.Context
import android.media.AudioManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.api.JellyfinWebSocketState
import dev.jdtech.jellyfin.di.ApplicationScope
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.GeneralCommandMessage
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.OutboundWebSocketMessage
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.PlayMessage
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.PlaystateMessage
import timber.log.Timber

sealed interface RemoteNavigationEvent {
    data class LaunchPlayer(
        val itemId: UUID,
        val startPositionMs: Long?,
        val playCommand: PlayCommand,
        val itemIds: List<UUID>,
        val startIndex: Int,
        val mediaSourceId: String?,
        val audioStreamIndex: Int?,
        val subtitleStreamIndex: Int?,
    ) : RemoteNavigationEvent

    data class TvNavigation(val command: GeneralCommandType) : RemoteNavigationEvent
}

sealed interface RemoteUiEvent {
    data class DisplayMessage(
        val header: String?,
        val text: String,
        val timeoutMs: Long?,
    ) : RemoteUiEvent
}

/** Implemented by the active local player so incoming Jellyfin remote commands apply live. */
interface RemotePlaybackTarget {
    fun onRemotePlay(
        itemIds: List<UUID>,
        startIndex: Int,
        startPositionMs: Long?,
        playCommand: PlayCommand,
        mediaSourceId: String?,
        audioStreamIndex: Int?,
        subtitleStreamIndex: Int?,
    )

    fun onRemotePlaystate(command: PlaystateCommand, seekPositionMs: Long?)

    fun onRemoteAudioTrackSelected(streamIndex: Int)

    fun onRemoteSubtitleTrackSelected(streamIndex: Int)

    fun onRemoteVolumeChanged()
}

/**
 * Coordinates the shared [JellyfinApi.webSocket] lifecycle, advertises remote-control capabilities
 * (Phone and TV), and dispatches incoming Jellyfin remote-control commands.
 */
@Singleton
class JellyfinRemoteReceiver
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val jellyfinApi: JellyfinApi,
    private val repository: JellyfinRepository,
    private val serverConnectionManager: ServerConnectionManager,
    private val syncPlayManager: dagger.Lazy<SyncPlayManager>,
    @param:ApplicationScope private val appScope: CoroutineScope,
) {
    private val _navigationEvents =
        MutableSharedFlow<RemoteNavigationEvent>(
            extraBufferCapacity = 16,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    val navigationEvents: SharedFlow<RemoteNavigationEvent> = _navigationEvents.asSharedFlow()

    private val _uiEvents =
        MutableSharedFlow<RemoteUiEvent>(
            extraBufferCapacity = 8,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    val uiEvents: SharedFlow<RemoteUiEvent> = _uiEvents.asSharedFlow()

    @Volatile private var supportsTvNavigation: Boolean = false
    @Volatile private var isForeground: Boolean = false
    @Volatile private var isRemoteControlSessionActive: Boolean = false
    @Volatile private var activePlaybackTarget: RemotePlaybackTarget? = null
    @Volatile private var lastPostedKey: String? = null
    private val socketEpoch = AtomicLong(0L)
    private var backgroundStopJob: Job? = null

    init {
        appScope.launch {
            jellyfinApi.webSocket.messages.collect { message ->
                handleWebSocketMessage(message)
            }
        }

        appScope.launch {
            jellyfinApi.webSocket.state.collect { wsState ->
                if (wsState is JellyfinWebSocketState.Connected) {
                    val epoch = socketEpoch.incrementAndGet()
                    if (!serverConnectionManager.state.value.isOffline) {
                        ensureCapabilitiesPosted(force = true, epoch = epoch)
                    }
                }
            }
        }

        appScope.launch {
            jellyfinApi.sessionChanges.collect {
                lastPostedKey = null
                if (!serverConnectionManager.state.value.isOffline && hasValidCredentials()) {
                    jellyfinApi.webSocket.ensureStarted()
                    if (jellyfinApi.webSocket.state.value is JellyfinWebSocketState.Connected) {
                        ensureCapabilitiesPosted(force = true)
                    }
                }
            }
        }
    }

    fun configureDeviceCapabilities(supportsTvNavigation: Boolean) {
        this.supportsTvNavigation = supportsTvNavigation
        val extraCommands = if (supportsTvNavigation) TV_NAV_COMMANDS else emptyList()
        repository.configureRemoteCapabilities(extraCommands)
    }

    fun onAppForegrounded() {
        isForeground = true
        backgroundStopJob?.cancel()
        backgroundStopJob = null
        if (serverConnectionManager.state.value.isOffline || !hasValidCredentials()) return

        if (
            jellyfinApi.webSocket.state.value !is JellyfinWebSocketState.Connected ||
                jellyfinApi.webSocket.isKeepAliveOverdue()
        ) {
            jellyfinApi.webSocket.reconnectNow("remote_app_foregrounded")
        } else {
            jellyfinApi.webSocket.ensureStarted()
            appScope.launch { ensureCapabilitiesPosted() }
        }
    }

    fun onAppBackgrounded() {
        isForeground = false
        scheduleBackgroundDisconnectIfIdle()
    }

    fun setRemoteControlSessionActive(active: Boolean) {
        isRemoteControlSessionActive = active
        if (active) {
            backgroundStopJob?.cancel()
            backgroundStopJob = null
            if (!serverConnectionManager.state.value.isOffline && hasValidCredentials()) {
                jellyfinApi.webSocket.ensureStarted()
            }
        } else if (!isForeground) {
            scheduleBackgroundDisconnectIfIdle()
        }
    }

    fun registerPlaybackTarget(target: RemotePlaybackTarget) {
        activePlaybackTarget = target
        backgroundStopJob?.cancel()
        backgroundStopJob = null
    }

    fun unregisterPlaybackTarget(target: RemotePlaybackTarget) {
        if (activePlaybackTarget === target) {
            activePlaybackTarget = null
            if (!isForeground) {
                scheduleBackgroundDisconnectIfIdle()
            }
        }
    }

    private fun scheduleBackgroundDisconnectIfIdle() {
        backgroundStopJob?.cancel()
        backgroundStopJob = appScope.launch {
            delay(BACKGROUND_GRACE_MS)
            if (
                !isForeground &&
                    !isRemoteControlSessionActive &&
                    activePlaybackTarget == null &&
                    !syncPlayManager.get().state.value.isActive
            ) {
                jellyfinApi.webSocket.stop()
            }
        }
    }

    suspend fun ensureCapabilitiesPosted(
        force: Boolean = false,
        epoch: Long = socketEpoch.get(),
    ) {
        if (serverConnectionManager.state.value.isOffline || !hasValidCredentials()) return
        val key =
            "${jellyfinApi.api.baseUrl}|${jellyfinApi.userId}|${jellyfinApi.api.accessToken}|$epoch|$supportsTvNavigation"
        if (!force && lastPostedKey == key) return
        val extra = if (supportsTvNavigation) TV_NAV_COMMANDS else emptyList()
        try {
            repository.postCapabilities(extra)
            lastPostedKey = key
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Failed to post remote capabilities")
        }
    }

    internal fun handleWebSocketMessage(message: OutboundWebSocketMessage) {
        when (message) {
            is PlayMessage -> handlePlayMessage(message)
            is PlaystateMessage -> handlePlaystateMessage(message)
            is GeneralCommandMessage -> handleGeneralCommandMessage(message)
            else -> Unit
        }
    }

    private fun handlePlayMessage(message: PlayMessage) {
        val data = message.data ?: return
        val itemIds = data.itemIds.orEmpty()
        if (itemIds.isEmpty()) return

        val startIndex = (data.startIndex ?: 0).coerceIn(0, itemIds.lastIndex)
        val primaryItemId = itemIds[startIndex]
        val startPositionMs = data.startPositionTicks?.let { (it / 10_000L).coerceAtLeast(0L) }
        val target = activePlaybackTarget

        if (target != null) {
            target.onRemotePlay(
                itemIds = itemIds,
                startIndex = startIndex,
                startPositionMs = startPositionMs,
                playCommand = data.playCommand,
                mediaSourceId = data.mediaSourceId,
                audioStreamIndex = data.audioStreamIndex,
                subtitleStreamIndex = data.subtitleStreamIndex,
            )
        } else {
            _navigationEvents.tryEmit(
                RemoteNavigationEvent.LaunchPlayer(
                    itemId = primaryItemId,
                    startPositionMs = startPositionMs,
                    playCommand = data.playCommand,
                    itemIds = itemIds,
                    startIndex = startIndex,
                    mediaSourceId = data.mediaSourceId,
                    audioStreamIndex = data.audioStreamIndex,
                    subtitleStreamIndex = data.subtitleStreamIndex,
                ),
            )
        }
    }

    private fun handlePlaystateMessage(message: PlaystateMessage) {
        val data = message.data ?: return
        val seekMs = data.seekPositionTicks?.let { (it / 10_000L).coerceAtLeast(0L) }
        activePlaybackTarget?.onRemotePlaystate(
            command = data.command,
            seekPositionMs = seekMs,
        )
    }

    private fun handleGeneralCommandMessage(message: GeneralCommandMessage) {
        val command = message.data ?: return
        val args = command.arguments.orEmpty()
        when (command.name) {
            GeneralCommandType.VOLUME_UP -> adjustAudioVolume(AudioManager.ADJUST_RAISE)
            GeneralCommandType.VOLUME_DOWN -> adjustAudioVolume(AudioManager.ADJUST_LOWER)
            GeneralCommandType.MUTE -> adjustAudioVolume(AudioManager.ADJUST_MUTE)
            GeneralCommandType.UNMUTE -> adjustAudioVolume(AudioManager.ADJUST_UNMUTE)
            GeneralCommandType.TOGGLE_MUTE -> adjustAudioVolume(AudioManager.ADJUST_TOGGLE_MUTE)
            GeneralCommandType.SET_VOLUME -> {
                val volumePercent = args.argIgnoreCase("Volume")?.toFloatOrNull()?.roundToInt()
                if (volumePercent != null) {
                    setAudioVolumePercent(volumePercent.coerceIn(0, 100))
                }
            }
            GeneralCommandType.SET_AUDIO_STREAM_INDEX -> {
                val index = args.argIgnoreCase("Index")?.toIntOrNull()
                if (index != null) {
                    activePlaybackTarget?.onRemoteAudioTrackSelected(index)
                }
            }
            GeneralCommandType.SET_SUBTITLE_STREAM_INDEX -> {
                val index = args.argIgnoreCase("Index")?.toIntOrNull()
                if (index != null) {
                    activePlaybackTarget?.onRemoteSubtitleTrackSelected(index)
                }
            }
            GeneralCommandType.DISPLAY_MESSAGE -> {
                val text = args.argIgnoreCase("Text").orEmpty()
                val header = args.argIgnoreCase("Header")?.takeIf { it.isNotBlank() }
                val timeoutMs = args.argIgnoreCase("TimeoutMs")?.toLongOrNull()
                if (text.isNotBlank() || header != null) {
                    _uiEvents.tryEmit(
                        RemoteUiEvent.DisplayMessage(
                            header = header,
                            text = text,
                            timeoutMs = timeoutMs,
                        ),
                    )
                }
            }
            GeneralCommandType.MOVE_UP,
            GeneralCommandType.MOVE_DOWN,
            GeneralCommandType.MOVE_LEFT,
            GeneralCommandType.MOVE_RIGHT,
            GeneralCommandType.SELECT,
            GeneralCommandType.BACK,
            GeneralCommandType.GO_HOME,
            GeneralCommandType.GO_TO_SETTINGS,
            GeneralCommandType.TOGGLE_OSD -> {
                if (supportsTvNavigation) {
                    _navigationEvents.tryEmit(RemoteNavigationEvent.TvNavigation(command.name))
                }
            }
            // Remote viewing / DisplayContent is intentionally unsupported.
            GeneralCommandType.DISPLAY_CONTENT -> Unit
            else -> Unit
        }
    }

    private fun adjustAudioVolume(direction: Int) {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        try {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI,
            )
            activePlaybackTarget?.onRemoteVolumeChanged()
        } catch (e: Exception) {
            Timber.w(e, "Failed to adjust stream volume")
        }
    }

    private fun setAudioVolumePercent(percent: Int) {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        try {
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (maxVolume <= 0) return
            val targetIndex = ((percent / 100f) * maxVolume).roundToInt().coerceIn(0, maxVolume)
            audioManager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                targetIndex,
                AudioManager.FLAG_SHOW_UI,
            )
            activePlaybackTarget?.onRemoteVolumeChanged()
        } catch (e: Exception) {
            Timber.w(e, "Failed to set stream volume")
        }
    }

    private fun Map<String, String>.argIgnoreCase(key: String): String? =
        entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value

    private fun hasValidCredentials(): Boolean =
        !jellyfinApi.api.baseUrl.isNullOrBlank() &&
            !jellyfinApi.api.accessToken.isNullOrBlank() &&
            jellyfinApi.userId != null

    companion object {
        private const val BACKGROUND_GRACE_MS = 5_000L

        val TV_NAV_COMMANDS: List<GeneralCommandType> =
            listOf(
                GeneralCommandType.MOVE_UP,
                GeneralCommandType.MOVE_DOWN,
                GeneralCommandType.MOVE_LEFT,
                GeneralCommandType.MOVE_RIGHT,
                GeneralCommandType.SELECT,
                GeneralCommandType.BACK,
                GeneralCommandType.GO_HOME,
                GeneralCommandType.GO_TO_SETTINGS,
                GeneralCommandType.TOGGLE_OSD,
            )
    }
}
