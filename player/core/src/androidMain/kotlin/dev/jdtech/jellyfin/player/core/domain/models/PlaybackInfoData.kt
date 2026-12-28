package dev.jdtech.jellyfin.player.core.domain.models

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * Domain model holding detailed playback stats, SyncPlay state, transcoding details, media specs,
 * and nerd stats (including 60s telemetry histories) for the "Playback Info" overlay screen.
 */
@Parcelize
data class PlaybackInfoData(
    val playback: PlaybackSessionInfo = PlaybackSessionInfo(),
    val syncPlay: SyncPlayPlaybackInfo? = null,
    val transcode: TranscodePlaybackInfo? = null,
    val media: MediaContentInfo = MediaContentInfo(),
    val nerdStats: PlaybackNerdStats? = PlaybackNerdStats(),
) : Parcelable

/** Core player backend, stream type, and resolution info for the active playback session. */
@Parcelize
data class PlaybackSessionInfo(
    val playerBackend: String = "ExoPlayer",
    val streamType: String = "",
    val playerResolution: String = "",
    val videoResolution: String = "",
) : Parcelable

/** Active SyncPlay clock synchronization and drift-correction metrics. */
@Parcelize
data class SyncPlayPlaybackInfo(
    val syncedWith: String? = null,
    val timeOffset: String? = null,
    val timeDiff: String? = null,
    val syncMethod: String? = null,
) : Parcelable

/** Active server-side transcode or remux metrics and 60s speed telemetry history. */
@Parcelize
data class TranscodePlaybackInfo(
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val resolution: String? = null,
    val progressRatio: Float? = null,
    val progressText: String? = null,
    val speed: String? = null,
    val bitrate: String? = null,
    val reasons: List<String> = emptyList(),
    val speedHistory: List<Float> = emptyList(),
) : Parcelable

/** Container and stream specifications for the underlying media source. */
@Parcelize
data class MediaContentInfo(
    val container: String? = null,
    val sizeText: String? = null,
    val bitrateText: String? = null,
    val video: VideoStreamInfo? = null,
    val audio: AudioStreamInfo? = null,
) : Parcelable

/** Original video stream codec, profile, framerate, bit depth, and dynamic range metadata. */
@Parcelize
data class VideoStreamInfo(
    val codec: String? = null,
    val profile: String? = null,
    val frameRate: String? = null,
    val bitDepth: String? = null,
    val dynamicRange: String? = null,
) : Parcelable

/** Original audio stream codec, channel layout, and sample rate metadata. */
@Parcelize
data class AudioStreamInfo(
    val codec: String? = null,
    val channels: String? = null,
    val sampleRate: String? = null,
) : Parcelable

/** Real-time playback diagnostic telemetry and 60s buffer health history. */
@Parcelize
data class PlaybackNerdStats(
    val droppedFrames: String = "0",
    val bufferHealth: String? = null,
    val playbackStatus: String? = null,
    val audioOutput: String? = null,
    val videoOutput: String? = null,
    val bufferHealthHistory: List<Float> = emptyList(),
) : Parcelable
