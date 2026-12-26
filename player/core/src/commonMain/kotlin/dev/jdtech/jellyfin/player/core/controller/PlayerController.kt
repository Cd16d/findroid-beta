package dev.jdtech.jellyfin.player.core.controller

import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.models.FindroidSegmentType
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.StateFlow

/** Video viewport scaling modes shared across Android and Desktop players. */
enum class AspectRatioMode {
    FIT,
    CROP,
    STRETCH,
}

/** High-level playback lifecycle state exposed by [PlayerController]. */
enum class PlaybackStatus {
    IDLE,
    LOADING,
    BUFFERING,
    READY,
    ENDED,
    ERROR,
}

/** Platform-neutral representation of a selectable audio, subtitle, or video track. */
data class PlayerTrackInfo(
    val id: Int,
    val title: String,
    val language: String? = null,
    val codec: String? = null,
    val isDefault: Boolean = false,
    val isForced: Boolean = false,
    val isExternal: Boolean = false,
    val isSelected: Boolean = false,
    val channels: Int? = null,
)

/** Platform-neutral chapter marker for seek bars and chapter pickers. */
data class PlayerChapterInfo(
    val title: String,
    val startPositionMs: Long,
    val imageUrl: String? = null,
)

/** Platform-neutral media segment (intro/outro/recap/commercial) for skip buttons. */
data class PlayerSegmentInfo(
    val type: FindroidSegmentType,
    val startMs: Long,
    val endMs: Long,
)

/** Diagnostic playback metrics exposed in playback info overlays. */
data class PlayerStatsInfo(
    val backendName: String = "",
    val playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val container: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val hwdec: String? = null,
    val fps: Double? = null,
    val droppedFrames: Long? = null,
    val bitrateBps: Long? = null,
    val decoderDroppedFrames: Long? = null,
    val videoBitrateBps: Long? = null,
    val audioBitrateBps: Long? = null,
    val audioOutput: String? = null,
    val videoOutput: String? = null,
    val videoProfile: String? = null,
    val bitDepth: Int? = null,
    val dynamicRange: String? = null,
    val audioChannels: Int? = null,
    val audioSampleRate: Int? = null,
    val bufferHealthSeconds: Float? = null,
)

/** Request payload used to load a media item into any [PlayerController]. */
data class MediaPlaybackRequest(
    val itemId: Uuid,
    val mediaSourceId: String? = null,
    val playSessionId: String? = null,
    val streamUrl: String,
    val title: String,
    val subtitle: String? = null,
    val backdropUrl: String? = null,
    val startPositionMs: Long = 0L,
    val playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY,
    val initialAudioStreamIndex: Int? = null,
    val initialSubtitleStreamIndex: Int? = null,
    val chapters: List<PlayerChapterInfo> = emptyList(),
    val segments: List<PlayerSegmentInfo> = emptyList(),
    val externalSubtitleUrls: List<Pair<String, String>> = emptyList(),
    val isLocalFile: Boolean = false,
)

/** Immutable state snapshot published by [PlayerController]. */
data class PlayerState(
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val speed: Float = 1.0f,
    val volume: Int = 100,
    val isMuted: Boolean = false,
    val aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    val dialogueBoostLevel: Int = 0,
    val subtitleDelayMs: Long = 0L,
    val isPipActive: Boolean = false,
    val isFullscreen: Boolean = false,
    val currentRequest: MediaPlaybackRequest? = null,
    val videoTracks: List<PlayerTrackInfo> = emptyList(),
    val audioTracks: List<PlayerTrackInfo> = emptyList(),
    val subtitleTracks: List<PlayerTrackInfo> = emptyList(),
    val selectedAudioTrackId: Int? = null,
    val selectedSubtitleTrackId: Int? = null,
    val chapters: List<PlayerChapterInfo> = emptyList(),
    val segments: List<PlayerSegmentInfo> = emptyList(),
    val activeSegment: PlayerSegmentInfo? = null,
    val stats: PlayerStatsInfo = PlayerStatsInfo(),
    val errorMessage: String? = null,
) {
    val hasActiveMedia: Boolean
        get() = currentRequest != null && status != PlaybackStatus.IDLE
}

/**
 * Pure KMP media player contract implemented on Android (`AndroidPlayerController`), Desktop
 * (`DesktopMpvPlayerController`), and future Web/Apple targets.
 */
interface PlayerController {
    val state: StateFlow<PlayerState>

    fun load(request: MediaPlaybackRequest)

    fun play()

    fun pause()

    fun togglePlayPause()

    fun stop()

    fun seekTo(positionMs: Long)

    fun seekBy(deltaMs: Long)

    fun setSpeed(speed: Float)

    fun setVolume(volumePercent: Int)

    fun setMuted(muted: Boolean)

    fun toggleMute()

    fun selectAudioTrack(trackId: Int)

    fun selectSubtitleTrack(trackId: Int?)

    fun setAspectRatioMode(mode: AspectRatioMode)

    fun cycleAspectRatioMode(): AspectRatioMode

    fun setDialogueBoostLevel(level: Int)

    fun setSubtitleDelay(delayMs: Long) = Unit

    fun addExternalSubtitle(path: String) = Unit

    fun skipActiveSegment()

    fun setPipActive(active: Boolean)

    fun setFullscreen(fullscreen: Boolean)

    fun release()
}
