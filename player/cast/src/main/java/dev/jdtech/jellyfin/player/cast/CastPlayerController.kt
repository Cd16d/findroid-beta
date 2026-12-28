package dev.jdtech.jellyfin.player.cast

import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.player.cast.models.CastMediaItem
import dev.jdtech.jellyfin.player.cast.models.CastPlayerState
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.Track
import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.StateFlow

interface CastPlayerController {
    val currentItem: StateFlow<CastMediaItem?>
    val playerState: StateFlow<CastPlayerState>
    val playbackInfoData: StateFlow<PlaybackInfoData?>
    val selectedQuality: StateFlow<VideoQualityOption>
    val isSpeedTesting: StateFlow<Boolean>
    val autoResolvedQualityLabel: StateFlow<String?>

    fun playItem(itemId: Uuid, itemKind: String, startFromBeginning: Boolean)

    fun play()

    fun pause()

    fun seekTo(position: Long)

    fun seekToNext()

    fun seekToPrevious()

    fun setVolume(volume: Float)

    fun toggleMute()

    fun setAudioTrack(track: Track?, itemId: Uuid?)

    fun setSubtitleTrack(track: Track?)

    fun setVideoQuality(option: VideoQualityOption)

    fun refreshAutoQuality()

    fun sendRemoteCommand(command: FindroidRemoteCommand)

    fun stop()
}
