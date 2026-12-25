package dev.jdtech.jellyfin.player.core.controller

import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.models.FindroidTranscodingInfo
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.StateFlow

enum class RemoteDeviceKind {
    GOOGLE_CAST,
    JELLYFIN_SESSION,
}

/** Discovered remote playback device (Chromecast or controllable Jellyfin client session). */
data class RemoteDevice(
    val id: String,
    val name: String,
    val clientName: String,
    val subtitle: String? = null,
    val kind: RemoteDeviceKind = RemoteDeviceKind.JELLYFIN_SESSION,
    val supportedCommands: Set<FindroidRemoteCommand> = emptySet(),
    val isConnected: Boolean = false,
)

/** Summary of media currently playing on a remote device. */
data class RemoteMediaSummary(
    val itemId: Uuid,
    val title: String,
    val subtitle: String? = null,
    val itemKind: FindroidItemKind = FindroidItemKind.MOVIE,
    val artworkUrl: String? = null,
    val backdropUrl: String? = null,
    val blurHash: String? = null,
    val seriesName: String? = null,
    val episodeInfo: String? = null,
    val aspectRatio: Float = 16f / 9f,
    val mediaSourceId: String? = null,
    val playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY,
    val durationMs: Long = 0L,
    val chapters: List<PlayerChapterInfo> = emptyList(),
    val audioTracks: List<PlayerTrackInfo> = emptyList(),
    val subtitleTracks: List<PlayerTrackInfo> = emptyList(),
    val selectedAudioTrackId: Int? = null,
    val selectedSubtitleTrackId: Int? = null,
    val transcodingInfo: FindroidTranscodingInfo? = null,
)

/** Immutable state snapshot for remote playback miniplayer and expandable sidepanel UI. */
data class RemotePlaybackState(
    val availableDevices: List<RemoteDevice> = emptyList(),
    val connectedDevice: RemoteDevice? = null,
    val isConnecting: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isMuted: Boolean = false,
    val volumeLevel: Int = 100,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val currentMedia: RemoteMediaSummary? = null,
    val isRemoteControlMode: Boolean = false,
    val isExpandedPanelOpen: Boolean = false,
    val isRefreshingDevices: Boolean = false,
) {
    val isConnected: Boolean
        get() = connectedDevice != null

    val supportsRemoteNav: Boolean
        get() =
            connectedDevice?.supportedCommands?.any {
                it == FindroidRemoteCommand.MOVE_UP ||
                    it == FindroidRemoteCommand.MOVE_DOWN ||
                    it == FindroidRemoteCommand.MOVE_LEFT ||
                    it == FindroidRemoteCommand.MOVE_RIGHT ||
                    it == FindroidRemoteCommand.SELECT
            } == true
}

/**
 * Pure KMP contract for discovering and controlling remote playback sessions (Jellyfin Sessions
 * REST/WebSocket API and Google Cast on proprietary Android builds).
 */
interface RemoteSessionController {
    val state: StateFlow<RemotePlaybackState>

    fun startDiscovery()

    fun stopDiscovery()

    fun refreshDevices()

    fun connect(device: RemoteDevice)

    fun disconnect()

    fun playItem(itemId: Uuid, startPositionMs: Long = 0L)

    fun playPause()

    fun stop()

    fun seekTo(positionMs: Long)

    fun seekBy(deltaMs: Long)

    fun next()

    fun previous()

    fun setVolume(volumePercent: Int)

    fun toggleMute()

    fun selectAudioTrack(streamIndex: Int)

    fun selectSubtitleTrack(streamIndex: Int?)

    fun sendRemoteCommand(command: FindroidRemoteCommand)

    fun setExpandedPanelOpen(open: Boolean)

    fun setRemoteControlMode(enabled: Boolean)
}
