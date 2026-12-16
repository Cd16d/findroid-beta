package dev.jdtech.jellyfin.player.cast

import androidx.mediarouter.media.MediaRouter
import dev.jdtech.jellyfin.player.cast.models.CastConnectionState
import dev.jdtech.jellyfin.player.cast.models.CastMediaItem
import dev.jdtech.jellyfin.player.cast.models.CastPlayerState
import dev.jdtech.jellyfin.player.cast.models.Device
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.Track
import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import kotlinx.coroutines.flow.StateFlow
import org.jellyfin.sdk.model.UUID

/** Flavor-specific Google Cast session lifecycle and discovery delegate. */
interface GoogleCastSessionDelegate {
    val isSupported: Boolean
    val isCastReady: StateFlow<Boolean>
    val isCastAvailable: StateFlow<Boolean>
    val connectionState: StateFlow<CastConnectionState>
    val availableDevices: StateFlow<List<Device>>
    val connectedDevice: StateFlow<Device?>

    fun init()

    fun updateDiscovery(flags: Int = MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)

    fun resolveCastBaseUrl(): String?

    fun connect(device: Device)

    fun disconnect()

    fun release()
}

/** Flavor-specific Google Cast media playback and quality delegate. */
interface GoogleCastPlayerDelegate {
    val currentItem: StateFlow<CastMediaItem?>
    val playerState: StateFlow<CastPlayerState>
    val playbackInfoData: StateFlow<PlaybackInfoData?>
    val selectedQuality: StateFlow<VideoQualityOption>
    val isSpeedTesting: StateFlow<Boolean>
    val autoResolvedQualityLabel: StateFlow<String?>

    fun playItem(itemId: UUID, itemKind: String, startFromBeginning: Boolean)

    fun play()

    fun pause()

    fun seekTo(position: Long)

    fun seekToNext()

    fun seekToPrevious()

    fun setVolume(volume: Float)

    fun setAudioTrack(track: Track?, itemId: UUID?)

    fun setSubtitleTrack(track: Track?)

    fun setVideoQuality(option: VideoQualityOption)

    fun refreshAutoQuality()

    fun stop()
}
