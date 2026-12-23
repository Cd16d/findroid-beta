package dev.jdtech.jellyfin.player.cast

import android.content.Context
import android.net.Uri
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.models.FindroidTranscodingInfo
import dev.jdtech.jellyfin.player.core.R as PlayerCoreR
import dev.jdtech.jellyfin.player.core.domain.models.AudioStreamInfo
import dev.jdtech.jellyfin.player.core.domain.models.MediaContentInfo
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackNerdStats
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackSessionInfo
import dev.jdtech.jellyfin.player.core.domain.models.TranscodePlaybackInfo
import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import dev.jdtech.jellyfin.player.core.domain.models.VideoStreamInfo
import dev.jdtech.jellyfin.player.core.presentation.PlaybackInfoFormatter
import java.util.Locale
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType

/** Maps Jellyfin media sources / remote session state into [PlaybackInfoData] for the overlay. */
internal object CastPlaybackInfoMapper {

    fun fromMediaSource(
        context: Context,
        playerBackend: String,
        playMethod: FindroidPlayMethod,
        mediaSource: MediaSourceInfo?,
        selectedAudioStreamIndex: Int? = null,
        transcodingInfo: FindroidTranscodingInfo? = null,
    ): PlaybackInfoData {
        val streams = mediaSource?.mediaStreams.orEmpty()
        return fromStreams(
            context = context,
            playerBackend = playerBackend,
            playMethod = playMethod,
            container = mediaSource?.container,
            sizeBytes = mediaSource?.size,
            sourceBitrate = mediaSource?.bitrate,
            transcodingUrl = mediaSource?.transcodingUrl,
            streams = streams,
            selectedAudioStreamIndex = selectedAudioStreamIndex,
            transcodingInfo = transcodingInfo,
        )
    }

    fun fromStreams(
        context: Context,
        playerBackend: String,
        playMethod: FindroidPlayMethod,
        container: String?,
        sizeBytes: Long?,
        sourceBitrate: Int?,
        transcodingUrl: String?,
        streams: List<MediaStream>,
        selectedAudioStreamIndex: Int? = null,
        transcodingInfo: FindroidTranscodingInfo? = null,
        playbackStatus: String? = null,
        includeNerdStats: Boolean = false,
    ): PlaybackInfoData {
        val videoStream = streams.firstOrNull { it.type == MediaStreamType.VIDEO }
        val audioStream =
            streams.firstOrNull {
                it.type == MediaStreamType.AUDIO &&
                    (it.index == selectedAudioStreamIndex ||
                        (selectedAudioStreamIndex == null && it.isDefault))
            } ?: streams.firstOrNull { it.type == MediaStreamType.AUDIO }

        val streamType =
            when (playMethod) {
                FindroidPlayMethod.DIRECT_PLAY ->
                    context.getString(PlayerCoreR.string.quality_direct_play)
                FindroidPlayMethod.DIRECT_STREAM ->
                    context.getString(PlayerCoreR.string.play_method_direct_stream)
                FindroidPlayMethod.TRANSCODE ->
                    context.getString(PlayerCoreR.string.play_method_transcode)
            }

        val videoRes =
            if (videoStream?.width != null && videoStream.height != null) {
                "${videoStream.width}x${videoStream.height}"
            } else {
                ""
            }

        val frameRate = videoStream?.realFrameRate ?: videoStream?.averageFrameRate
        val frameRateText = frameRate?.let {
            context.getString(PlayerCoreR.string.playback_info_framerate_format, it)
        }

        val dynamicRange =
            when {
                !videoStream?.videoDoViTitle.isNullOrBlank() -> videoStream?.videoDoViTitle
                videoStream?.videoRangeType != null -> videoStream.videoRangeType.serialName
                else -> "SDR"
            }

        val videoProfile =
            listOfNotNull(
                    videoStream?.profile?.takeIf { it.isNotBlank() },
                    videoStream?.level?.let {
                        context.getString(
                            PlayerCoreR.string.playback_info_level_format,
                            it.toString(),
                        )
                    },
                )
                .joinToString(", ")
                .ifBlank { null }

        val audioChannels =
            when {
                !audioStream?.channelLayout.isNullOrBlank() -> audioStream?.channelLayout
                audioStream?.channels != null ->
                    context.getString(
                        PlayerCoreR.string.playback_info_channels_format,
                        audioStream.channels,
                    )
                else -> null
            }

        val audioSampleRate =
            audioStream?.sampleRate?.let {
                context.getString(PlayerCoreR.string.playback_info_sample_rate_format, it)
            }

        val actualBitrateBps = sourceBitrate ?: videoStream?.bitRate
        val bitrateText = actualBitrateBps?.let { VideoQualityOption.formatBitrate(it) } ?: ""

        val transcodePlayback =
            buildTranscodeInfo(
                context = context,
                playMethod = playMethod,
                transcodingUrl = transcodingUrl,
                transcodingInfo = transcodingInfo,
                videoStream = videoStream,
            )

        return PlaybackInfoData(
            playback =
                PlaybackSessionInfo(
                    playerBackend = playerBackend,
                    streamType = streamType,
                    playerResolution = videoRes,
                    videoResolution = videoRes,
                ),
            transcode = transcodePlayback,
            media =
                MediaContentInfo(
                    container = container?.uppercase(Locale.US),
                    sizeText = formatFileSize(sizeBytes),
                    bitrateText = bitrateText,
                    video =
                        videoStream?.let {
                            VideoStreamInfo(
                                codec = it.codec?.uppercase(Locale.US),
                                profile = videoProfile,
                                frameRate = frameRateText,
                                bitDepth =
                                    it.bitDepth?.let { depth ->
                                        context.getString(
                                            PlayerCoreR.string.playback_info_bit_depth_format,
                                            depth,
                                        )
                                    },
                                dynamicRange = dynamicRange,
                            )
                        },
                    audio =
                        audioStream?.let {
                            AudioStreamInfo(
                                codec = it.codec?.uppercase(Locale.US),
                                channels = audioChannels,
                                sampleRate = audioSampleRate,
                            )
                        },
                ),
            nerdStats =
                if (includeNerdStats || !playbackStatus.isNullOrBlank()) {
                    PlaybackNerdStats(
                        playbackStatus = playbackStatus,
                    )
                } else {
                    null
                },
        )
    }

    private fun buildTranscodeInfo(
        context: Context,
        playMethod: FindroidPlayMethod,
        transcodingUrl: String?,
        transcodingInfo: FindroidTranscodingInfo?,
        videoStream: MediaStream?,
    ): TranscodePlaybackInfo? {
        if (playMethod == FindroidPlayMethod.DIRECT_PLAY && transcodingInfo == null) return null

        val uri = runCatching { transcodingUrl?.let { Uri.parse(it) } }.getOrNull()
        val videoCodec =
            transcodingInfo?.videoCodec?.uppercase(Locale.US)
                ?: when (playMethod) {
                    FindroidPlayMethod.TRANSCODE ->
                        uri?.getQueryParameter("VideoCodec")?.uppercase(Locale.US) ?: "H264"
                    FindroidPlayMethod.DIRECT_STREAM ->
                        context.getString(PlayerCoreR.string.playback_info_codec_copy)
                    FindroidPlayMethod.DIRECT_PLAY -> null
                }

        val audioCodec =
            transcodingInfo?.audioCodec?.uppercase(Locale.US)
                ?: when (playMethod) {
                    FindroidPlayMethod.TRANSCODE ->
                        uri?.getQueryParameter("AudioCodec")?.uppercase(Locale.US) ?: "AAC"
                    FindroidPlayMethod.DIRECT_STREAM ->
                        uri?.getQueryParameter("AudioCodec")
                            ?.takeIf { !it.equals("copy", ignoreCase = true) }
                            ?.uppercase(Locale.US)
                            ?: context.getString(PlayerCoreR.string.playback_info_codec_copy)
                    FindroidPlayMethod.DIRECT_PLAY -> null
                }

        val resolution =
            if (transcodingInfo?.width != null && transcodingInfo.height != null) {
                "${transcodingInfo.width}x${transcodingInfo.height}"
            } else if (playMethod == FindroidPlayMethod.TRANSCODE) {
                val maxW = uri?.getQueryParameter("MaxWidth")?.toIntOrNull()
                val maxH = uri?.getQueryParameter("MaxHeight")?.toIntOrNull()
                val origW = videoStream?.width
                val origH = videoStream?.height
                when {
                    maxW != null && maxH != null -> "${maxW}x$maxH"
                    maxH != null && origW != null && origH != null && origH > 0 -> {
                        val scaledW = (origW * maxH.toDouble() / origH).toInt()
                        "${scaledW}x$maxH"
                    }
                    else -> null
                }
            } else {
                null
            }

        val reasonKeys =
            transcodingInfo?.transcodeReasons.orEmpty().ifEmpty {
                uri?.getQueryParameter("TranscodeReasons")
                    ?.split(",")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
            }
        val reasons = PlaybackInfoFormatter.parseTranscodeReasonKeys(context, reasonKeys)

        val bitrateText = transcodingInfo?.bitrate?.let { VideoQualityOption.formatBitrate(it) }
        val progressRatio =
            transcodingInfo?.completionPercentage?.let { (it / 100.0).toFloat().coerceIn(0f, 1f) }
        val progressText =
            transcodingInfo?.completionPercentage?.let { String.format(Locale.US, "%.0f%%", it) }

        return TranscodePlaybackInfo(
            videoCodec = videoCodec,
            audioCodec = audioCodec,
            resolution = resolution,
            progressRatio = progressRatio,
            progressText = progressText,
            bitrate = bitrateText,
            reasons = reasons,
        )
    }

    private fun formatFileSize(sizeBytes: Long?): String {
        if (sizeBytes == null || sizeBytes <= 0L) return ""
        val mb = sizeBytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "%.0f MB", mb)
        }
    }
}
