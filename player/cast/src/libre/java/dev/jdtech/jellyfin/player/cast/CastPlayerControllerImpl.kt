package dev.jdtech.jellyfin.player.cast

import dev.jdtech.jellyfin.player.cast.models.CastMediaItem
import dev.jdtech.jellyfin.player.cast.models.CastPlayerState
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.Track
import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jellyfin.sdk.model.UUID

@Singleton
class CastPlayerControllerImpl @Inject constructor() : GoogleCastPlayerDelegate {
    private val _currentItem = MutableStateFlow<CastMediaItem?>(null)
    override val currentItem: StateFlow<CastMediaItem?> = _currentItem.asStateFlow()

    private val _playerState = MutableStateFlow(CastPlayerState())
    override val playerState: StateFlow<CastPlayerState> = _playerState.asStateFlow()

    private val _playbackInfoData = MutableStateFlow<PlaybackInfoData?>(null)
    override val playbackInfoData: StateFlow<PlaybackInfoData?> = _playbackInfoData.asStateFlow()

    private val _selectedQuality = MutableStateFlow(VideoQualityOption.ORIGINAL)
    override val selectedQuality: StateFlow<VideoQualityOption> = _selectedQuality.asStateFlow()

    private val _isSpeedTesting = MutableStateFlow(false)
    override val isSpeedTesting: StateFlow<Boolean> = _isSpeedTesting.asStateFlow()

    private val _autoResolvedQualityLabel = MutableStateFlow<String?>(null)
    override val autoResolvedQualityLabel: StateFlow<String?> =
        _autoResolvedQualityLabel.asStateFlow()

    override fun playItem(itemId: UUID, itemKind: String, startFromBeginning: Boolean) {}

    override fun play() {}

    override fun pause() {}

    override fun seekTo(position: Long) {}

    override fun seekToNext() {}

    override fun seekToPrevious() {}

    override fun setVolume(volume: Float) {}

    override fun setAudioTrack(track: Track?, itemId: UUID?) {}

    override fun setSubtitleTrack(track: Track?) {}

    override fun setVideoQuality(option: VideoQualityOption) {}

    override fun refreshAutoQuality() {}

    override fun stop() {}
}
