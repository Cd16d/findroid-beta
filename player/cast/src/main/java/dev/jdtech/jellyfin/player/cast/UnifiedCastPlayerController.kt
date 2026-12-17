package dev.jdtech.jellyfin.player.cast

import dev.jdtech.jellyfin.di.ApplicationScope
import dev.jdtech.jellyfin.player.cast.models.CastMediaItem
import dev.jdtech.jellyfin.player.cast.models.CastPlayerState
import dev.jdtech.jellyfin.player.cast.models.DeviceSource
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.Track
import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.GeneralCommandType

/**
 * Routes playback, track, quality, and remote navigation operations to either
 * [JellyfinSessionController] or [GoogleCastPlayerDelegate] based on the active device.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class UnifiedCastPlayerController
@Inject
constructor(
    private val sessionManager: CastSessionManager,
    private val jellyfinSessionController: JellyfinSessionController,
    private val googleCastDelegate: GoogleCastPlayerDelegate,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : CastPlayerController {

    private val isJellyfinActive: Boolean
        get() = sessionManager.connectedDevice.value?.source == DeviceSource.JELLYFIN_SESSION

    override val currentItem: StateFlow<CastMediaItem?> =
        sessionManager.connectedDevice
            .flatMapLatest { device ->
                when (device?.source) {
                    DeviceSource.JELLYFIN_SESSION -> jellyfinSessionController.currentItem
                    DeviceSource.GOOGLE_CAST -> googleCastDelegate.currentItem
                    null -> flowOf(null)
                }
            }
            .stateIn(appScope, SharingStarted.Eagerly, null)

    override val playerState: StateFlow<CastPlayerState> =
        sessionManager.connectedDevice
            .flatMapLatest { device ->
                when (device?.source) {
                    DeviceSource.JELLYFIN_SESSION -> jellyfinSessionController.playerState
                    DeviceSource.GOOGLE_CAST -> googleCastDelegate.playerState
                    null -> flowOf(CastPlayerState())
                }
            }
            .stateIn(appScope, SharingStarted.Eagerly, CastPlayerState())

    override val playbackInfoData: StateFlow<PlaybackInfoData?> =
        sessionManager.connectedDevice
            .flatMapLatest { device ->
                when (device?.source) {
                    DeviceSource.JELLYFIN_SESSION -> jellyfinSessionController.playbackInfoData
                    DeviceSource.GOOGLE_CAST -> googleCastDelegate.playbackInfoData
                    null -> flowOf(null)
                }
            }
            .stateIn(appScope, SharingStarted.Eagerly, null)

    override val selectedQuality: StateFlow<VideoQualityOption> =
        combine(
                sessionManager.connectedDevice,
                googleCastDelegate.selectedQuality,
            ) { device, quality ->
                if (device?.source == DeviceSource.GOOGLE_CAST) quality
                else VideoQualityOption.ORIGINAL
            }
            .stateIn(appScope, SharingStarted.Eagerly, VideoQualityOption.ORIGINAL)

    override val isSpeedTesting: StateFlow<Boolean> =
        combine(
                sessionManager.connectedDevice,
                googleCastDelegate.isSpeedTesting,
            ) { device, testing ->
                device?.source == DeviceSource.GOOGLE_CAST && testing
            }
            .stateIn(appScope, SharingStarted.Eagerly, false)

    override val autoResolvedQualityLabel: StateFlow<String?> =
        combine(
                sessionManager.connectedDevice,
                googleCastDelegate.autoResolvedQualityLabel,
            ) { device, label ->
                if (device?.source == DeviceSource.GOOGLE_CAST) label else null
            }
            .stateIn(appScope, SharingStarted.Eagerly, null)

    override fun playItem(itemId: UUID, itemKind: String, startFromBeginning: Boolean) {
        if (isJellyfinActive) {
            jellyfinSessionController.playItem(itemId, itemKind, startFromBeginning)
        } else {
            googleCastDelegate.playItem(itemId, itemKind, startFromBeginning)
        }
    }

    override fun play() {
        if (isJellyfinActive) jellyfinSessionController.play() else googleCastDelegate.play()
    }

    override fun pause() {
        if (isJellyfinActive) jellyfinSessionController.pause() else googleCastDelegate.pause()
    }

    override fun seekTo(position: Long) {
        if (isJellyfinActive) {
            jellyfinSessionController.seekTo(position)
        } else {
            googleCastDelegate.seekTo(position)
        }
    }

    override fun seekToNext() {
        if (isJellyfinActive) {
            jellyfinSessionController.seekToNext()
        } else {
            googleCastDelegate.seekToNext()
        }
    }

    override fun seekToPrevious() {
        if (isJellyfinActive) {
            jellyfinSessionController.seekToPrevious()
        } else {
            googleCastDelegate.seekToPrevious()
        }
    }

    override fun setVolume(volume: Float) {
        if (isJellyfinActive) {
            jellyfinSessionController.setVolume(volume)
        } else {
            googleCastDelegate.setVolume(volume)
        }
    }

    override fun toggleMute() {
        if (isJellyfinActive) {
            jellyfinSessionController.toggleMute()
        }
    }

    override fun setAudioTrack(track: Track?, itemId: UUID?) {
        if (isJellyfinActive) {
            jellyfinSessionController.setAudioTrack(track)
        } else {
            googleCastDelegate.setAudioTrack(track, itemId)
        }
    }

    override fun setSubtitleTrack(track: Track?) {
        if (isJellyfinActive) {
            jellyfinSessionController.setSubtitleTrack(track)
        } else {
            googleCastDelegate.setSubtitleTrack(track)
        }
    }

    override fun setVideoQuality(option: VideoQualityOption) {
        if (!isJellyfinActive) {
            googleCastDelegate.setVideoQuality(option)
        }
    }

    override fun refreshAutoQuality() {
        if (!isJellyfinActive) {
            googleCastDelegate.refreshAutoQuality()
        }
    }

    override fun sendRemoteCommand(command: GeneralCommandType) {
        if (isJellyfinActive) {
            jellyfinSessionController.sendRemoteCommand(command)
        }
    }

    override fun stop() {
        if (isJellyfinActive) jellyfinSessionController.stop() else googleCastDelegate.stop()
    }
}
