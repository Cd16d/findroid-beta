package dev.jdtech.jellyfin.player.local.controller

import androidx.media3.common.C
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerChapterInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerController
import dev.jdtech.jellyfin.player.core.controller.PlayerSegmentInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.core.controller.PlayerStatsInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerTrackInfo
import dev.jdtech.jellyfin.player.local.presentation.PlayerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Android adapter exposing [PlayerViewModel] (ExoPlayer / libmpv) behind the shared KMP
 * [PlayerController] contract without altering existing Android/TV player screens or behavior.
 */
class AndroidPlayerController(
    private val viewModel: PlayerViewModel,
    private val scope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : PlayerController {
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    init {
        scope.launch {
            viewModel.uiState.collect { ui ->
                val player = viewModel.player
                val tracks = ui.availableAudioTracks
                _state.update { current ->
                    current.copy(
                        status =
                            when {
                                !ui.fileLoaded && ui.currentItem == null -> PlaybackStatus.IDLE
                                !ui.fileLoaded -> PlaybackStatus.LOADING
                                player.playbackState ==
                                    androidx.media3.common.Player.STATE_BUFFERING ->
                                    PlaybackStatus.BUFFERING
                                player.playbackState == androidx.media3.common.Player.STATE_ENDED ->
                                    PlaybackStatus.ENDED
                                else -> PlaybackStatus.READY
                            },
                        isPlaying = player.isPlaying,
                        isBuffering =
                            player.playbackState == androidx.media3.common.Player.STATE_BUFFERING,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = player.duration.coerceAtLeast(0L),
                        bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                        speed = ui.playbackSpeed,
                        dialogueBoostLevel = if (ui.isDialogueBoostEnabled) 2 else 0,
                        audioTracks =
                            tracks.map { t ->
                                PlayerTrackInfo(
                                    id = t.id,
                                    title = t.label ?: t.language ?: "Audio ${t.id}",
                                    language = t.language,
                                    codec = t.codec,
                                    isDefault = t.isDefault == true,
                                    isForced = t.isForced == true,
                                    isExternal = t.isExternal == true,
                                    isSelected = t.selected,
                                    channels = t.channelCount,
                                )
                            },
                        selectedAudioTrackId = ui.selectedAudioStreamIndex,
                        chapters =
                            ui.currentChapters.map { ch ->
                                PlayerChapterInfo(
                                    title = ch.name.orEmpty(),
                                    startPositionMs = ch.startPosition,
                                    imageUrl = ch.imageUri,
                                )
                            },
                        segments =
                            ui.segments.map { seg ->
                                PlayerSegmentInfo(
                                    type = seg.type,
                                    startMs = seg.startTicks / TICKS_PER_MS,
                                    endMs = seg.endTicks / TICKS_PER_MS,
                                )
                            },
                        activeSegment =
                            ui.currentSegment?.let { seg ->
                                PlayerSegmentInfo(
                                    type = seg.type,
                                    startMs = seg.startTicks / TICKS_PER_MS,
                                    endMs = seg.endTicks / TICKS_PER_MS,
                                )
                            },
                        stats =
                            PlayerStatsInfo(
                                backendName = ui.playbackInfoData.playback.playerBackend,
                                playMethod =
                                    current.currentRequest?.playMethod ?: current.stats.playMethod,
                                videoCodec = ui.playbackInfoData.media.video?.codec,
                                audioCodec = ui.playbackInfoData.media.audio?.codec,
                                container = ui.playbackInfoData.media.container,
                            ),
                    )
                }
            }
        }
    }

    override fun load(request: MediaPlaybackRequest) {
        _state.update { it.copy(currentRequest = request, status = PlaybackStatus.LOADING) }
        val itemKind =
            when {
                viewModel.uiState.value.currentItem is FindroidMovie -> "Movie"
                viewModel.uiState.value.currentItem is FindroidEpisode -> "Episode"
                else -> ""
            }
        viewModel.initializePlayer(
            itemId = request.itemId,
            itemKind = itemKind,
            startFromBeginning = request.startPositionMs <= 0L,
            initialPositionOverrideMs = request.startPositionMs.takeIf { it > 0L },
            autoPlay = true,
            initialMediaSourceId = request.mediaSourceId,
            initialAudioStreamIndex = request.initialAudioStreamIndex,
            initialSubtitleStreamIndex = request.initialSubtitleStreamIndex,
        )
    }

    override fun play() = viewModel.onUserPlay()

    override fun pause() = viewModel.onUserPause()

    override fun togglePlayPause() = viewModel.onUserTogglePlayPause()

    override fun stop() {
        viewModel.onUserPause()
        viewModel.onPlaybackFinishing()
        _state.update {
            PlayerState(
                aspectRatioMode = it.aspectRatioMode,
                volume = it.volume,
                isMuted = it.isMuted,
            )
        }
    }

    override fun seekTo(positionMs: Long) = viewModel.onUserSeekTo(positionMs)

    override fun seekBy(deltaMs: Long) {
        viewModel.onUserSeekRelative(deltaMs)
    }

    override fun setSpeed(speed: Float) = viewModel.selectSpeed(speed)

    override fun setVolume(volumePercent: Int) {
        val clamped = volumePercent.coerceIn(0, 100)
        viewModel.player.volume = clamped / 100f
        _state.update { it.copy(volume = clamped, isMuted = clamped == 0) }
    }

    override fun setMuted(muted: Boolean) {
        viewModel.player.volume = if (muted) 0f else (_state.value.volume / 100f)
        _state.update { it.copy(isMuted = muted) }
    }

    override fun toggleMute() = setMuted(!_state.value.isMuted)

    override fun selectAudioTrack(trackId: Int) = viewModel.selectAudioTrack(trackId)

    override fun selectSubtitleTrack(trackId: Int?) {
        viewModel.switchToTrack(C.TRACK_TYPE_TEXT, trackId ?: -1)
        _state.update { it.copy(selectedSubtitleTrackId = trackId) }
    }

    override fun setAspectRatioMode(mode: AspectRatioMode) {
        _state.update { it.copy(aspectRatioMode = mode) }
    }

    override fun cycleAspectRatioMode(): AspectRatioMode {
        val next =
            when (_state.value.aspectRatioMode) {
                AspectRatioMode.FIT -> AspectRatioMode.CROP
                AspectRatioMode.CROP -> AspectRatioMode.STRETCH
                AspectRatioMode.STRETCH -> AspectRatioMode.FIT
            }
        setAspectRatioMode(next)
        return next
    }

    override fun setDialogueBoostLevel(level: Int) {
        viewModel.setDialogueBoost(level > 0)
    }

    override fun skipActiveSegment() {
        val seg = viewModel.uiState.value.currentSegment ?: return
        viewModel.skipSegment(seg)
    }

    override fun setPipActive(active: Boolean) {
        if (active) viewModel.onPipTransitionStarted()
        _state.update { it.copy(isPipActive = active) }
    }

    override fun setFullscreen(fullscreen: Boolean) {
        _state.update { it.copy(isFullscreen = fullscreen) }
    }

    override fun release() {
        scope.cancel()
    }

    private companion object {
        const val TICKS_PER_MS = 10_000L
    }
}
