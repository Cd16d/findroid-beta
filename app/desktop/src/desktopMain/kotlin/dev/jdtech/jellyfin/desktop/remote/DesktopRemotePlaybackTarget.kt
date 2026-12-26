package dev.jdtech.jellyfin.desktop.remote

import dev.jdtech.jellyfin.player.core.controller.PlayerController
import dev.jdtech.jellyfin.player.core.remote.RemotePlaybackTarget
import dev.jdtech.jellyfin.player.core.remote.RemoteVolumeController
import kotlin.uuid.Uuid
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.PlaystateCommand

/**
 * [RemoteVolumeController] routing incoming Jellyfin remote volume commands directly into the
 * desktop [PlayerController] software volume.
 */
class DesktopMpvRemoteVolumeController(
    private val playerController: PlayerController,
) : RemoteVolumeController {
    override fun volumeUp(): Boolean {
        val next = (playerController.state.value.volume + VOLUME_STEP_PERCENT).coerceAtMost(100)
        playerController.setVolume(next)
        return true
    }

    override fun volumeDown(): Boolean {
        val next = (playerController.state.value.volume - VOLUME_STEP_PERCENT).coerceAtLeast(0)
        playerController.setVolume(next)
        return true
    }

    override fun mute(): Boolean {
        playerController.setMuted(true)
        return true
    }

    override fun unmute(): Boolean {
        playerController.setMuted(false)
        return true
    }

    override fun toggleMute(): Boolean {
        playerController.toggleMute()
        return true
    }

    override fun setVolumePercent(percent: Int): Boolean {
        playerController.setVolume(percent.coerceIn(0, 100))
        return true
    }

    private companion object {
        const val VOLUME_STEP_PERCENT = 5
    }
}

/**
 * [RemotePlaybackTarget] bridging incoming Jellyfin remote-control commands to the active desktop
 * player (and SyncPlay-aware callbacks when a group session is active).
 */
class DesktopRemotePlaybackTarget(
    private val playerController: PlayerController,
    private val onPlayItem:
        (
            itemId: Uuid,
            startPositionMs: Long?,
            audioStreamIndex: Int?,
            subtitleStreamIndex: Int?,
        ) -> Unit,
    private val onPlay: () -> Unit,
    private val onPause: () -> Unit,
    private val onTogglePlayPause: () -> Unit,
    private val onStop: () -> Unit,
    private val onSeekTo: (Long) -> Unit,
    private val onSeekBy: (Long) -> Unit,
    private val onNextTrack: () -> Unit,
    private val onPreviousTrack: () -> Unit,
    private val seekBackMs: () -> Long,
    private val seekForwardMs: () -> Long,
) : RemotePlaybackTarget {
    override fun onRemotePlay(
        itemIds: List<Uuid>,
        startIndex: Int,
        startPositionMs: Long?,
        playCommand: PlayCommand,
        mediaSourceId: String?,
        audioStreamIndex: Int?,
        subtitleStreamIndex: Int?,
    ) {
        val targetId = itemIds.getOrNull(startIndex) ?: itemIds.firstOrNull() ?: return
        onPlayItem(targetId, startPositionMs, audioStreamIndex, subtitleStreamIndex)
    }

    override fun onRemotePlaystate(command: PlaystateCommand, seekPositionMs: Long?) {
        when (command) {
            PlaystateCommand.STOP -> onStop()
            PlaystateCommand.PAUSE -> onPause()
            PlaystateCommand.UNPAUSE -> onPlay()
            PlaystateCommand.PLAY_PAUSE -> onTogglePlayPause()
            PlaystateCommand.SEEK -> seekPositionMs?.let(onSeekTo)
            PlaystateCommand.REWIND -> onSeekBy(-seekBackMs())
            PlaystateCommand.FAST_FORWARD -> onSeekBy(seekForwardMs())
            PlaystateCommand.NEXT_TRACK -> onNextTrack()
            PlaystateCommand.PREVIOUS_TRACK -> onPreviousTrack()
        }
    }

    override fun onRemoteAudioTrackSelected(streamIndex: Int) {
        playerController.selectAudioTrack(streamIndex)
    }

    override fun onRemoteSubtitleTrackSelected(streamIndex: Int) {
        playerController.selectSubtitleTrack(if (streamIndex < 0) null else streamIndex)
    }

    override fun onRemoteVolumeChanged() = Unit
}
