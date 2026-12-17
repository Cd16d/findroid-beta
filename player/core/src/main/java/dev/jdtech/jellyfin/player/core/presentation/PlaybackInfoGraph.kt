package dev.jdtech.jellyfin.player.core.presentation

import android.content.Context
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.player.core.R
import java.net.URLDecoder
import java.util.Locale

/** Helpers for formatting and rendering playback info statistics and transcode reasons. */
object PlaybackInfoFormatter {
    private val TRANSCODE_REASON_RES_MAP: Map<String, Int> =
        mapOf(
            "ContainerNotSupported" to R.string.transcode_reason_container_not_supported,
            "VideoCodecNotSupported" to R.string.transcode_reason_video_codec_not_supported,
            "AudioCodecNotSupported" to R.string.transcode_reason_audio_codec_not_supported,
            "SubtitleCodecNotSupported" to R.string.transcode_reason_subtitle_codec_not_supported,
            "AudioProfileNotSupported" to R.string.transcode_reason_audio_profile_not_supported,
            "AudioChannelsNotSupported" to R.string.transcode_reason_audio_channels_not_supported,
            "AudioBitrateNotSupported" to R.string.transcode_reason_audio_bitrate_exceeds_limit,
            "AudioBitrateExceedsLimit" to R.string.transcode_reason_audio_bitrate_exceeds_limit,
            "AudioSampleRateNotSupported" to
                R.string.transcode_reason_audio_sample_rate_not_supported,
            "AudioBitDepthNotSupported" to R.string.transcode_reason_audio_bit_depth_not_supported,
            "VideoProfileNotSupported" to R.string.transcode_reason_video_profile_not_supported,
            "VideoLevelNotSupported" to R.string.transcode_reason_video_level_not_supported,
            "VideoResolutionNotSupported" to
                R.string.transcode_reason_video_resolution_not_supported,
            "VideoBitDepthNotSupported" to R.string.transcode_reason_video_bit_depth_not_supported,
            "VideoBitrateNotSupported" to R.string.transcode_reason_video_bitrate_exceeds_limit,
            "VideoBitrateExceedsLimit" to R.string.transcode_reason_video_bitrate_exceeds_limit,
            "VideoFramerateNotSupported" to R.string.transcode_reason_video_framerate_exceeds_limit,
            "VideoFramerateExceedsLimit" to R.string.transcode_reason_video_framerate_exceeds_limit,
            "RefFramesNotSupported" to R.string.transcode_reason_ref_frames_not_supported,
            "AnamorphicVideoNotSupported" to
                R.string.transcode_reason_anamorphic_video_not_supported,
            "InterlacedVideoNotSupported" to
                R.string.transcode_reason_interlaced_video_not_supported,
            "VideoRangeTypeNotSupported" to
                R.string.transcode_reason_video_range_type_not_supported,
            "VideoCodecTagNotSupported" to R.string.transcode_reason_video_codec_tag_not_supported,
            "VideoRotationNotSupported" to R.string.transcode_reason_video_rotation_not_supported,
            "ContainerBitrateExceedsLimit" to
                R.string.transcode_reason_container_bitrate_exceeds_limit,
            "StreamCountExceedsLimit" to R.string.transcode_reason_stream_count_exceeds_limit,
            "DeviceProfileNotSatisfied" to R.string.transcode_reason_device_profile_not_satisfied,
            "AudioIsExternal" to R.string.transcode_reason_audio_is_external,
            "SecondaryAudioNotSupported" to R.string.transcode_reason_secondary_audio_not_supported,
            "UnknownVideoStreamInfo" to R.string.transcode_reason_unknown_video_stream_info,
            "UnknownAudioStreamInfo" to R.string.transcode_reason_unknown_audio_stream_info,
            "DirectPlayError" to R.string.transcode_reason_direct_play_error,
        )

    private val CAMEL_CASE_BOUNDARY = Regex("([a-z])([A-Z])")

    fun formatStatMax(maxVal: Float, unit: String): String =
        String.format(Locale.US, "max: %.1f %s", maxVal, unit).trim()

    fun formatStatLatest(latestVal: Float, unit: String): String =
        String.format(Locale.US, "%.1f %s", latestVal, unit).trim()

    /** Extracts and localizes `TranscodeReasons` from a Jellyfin transcoding URL. */
    fun parseTranscodeReasons(context: Context, transcodingUrl: String?): List<String> {
        if (transcodingUrl.isNullOrBlank()) return emptyList()
        val query = transcodingUrl.substringAfter('?', missingDelimiterValue = "")
        if (query.isEmpty()) return emptyList()
        val rawParam =
            query
                .substringBefore('#')
                .split('&')
                .firstNotNullOfOrNull { pair ->
                    val eqIdx = pair.indexOf('=')
                    if (eqIdx <= 0) return@firstNotNullOfOrNull null
                    val key = pair.substring(0, eqIdx)
                    if (key.equals("TranscodeReasons", ignoreCase = true)) {
                        runCatching { URLDecoder.decode(pair.substring(eqIdx + 1), "UTF-8") }
                            .getOrNull()
                    } else {
                        null
                    }
                }
                ?.takeIf { it.isNotBlank() } ?: return emptyList()
        return parseTranscodeReasonKeys(context, rawParam.split(',').map { it.trim() })
    }

    /** Maps Jellyfin `TranscodeReason` keys to localized human-readable descriptions. */
    fun parseTranscodeReasonKeys(context: Context, reasons: List<String>): List<String> =
        reasons.mapNotNull { reason ->
            val trimmed = reason.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val resId = TRANSCODE_REASON_RES_MAP[trimmed]
            if (resId != null) {
                context.getString(resId)
            } else {
                trimmed
                    .replace('_', ' ')
                    .replace(CAMEL_CASE_BOUNDARY, "$1 $2")
                    .lowercase(Locale.ROOT)
                    .replaceFirstChar { it.uppercase(Locale.ROOT) }
            }
        }
}

/** Draws a minimalist line and filled area chart of historical data within a [DrawScope]. */
fun DrawScope.drawStatGraph(
    data: List<Float>,
    maxVal: Float,
    lineColor: Color,
    strokeWidth: Dp = 2.dp,
    verticalPadding: Dp = 3.dp,
    historyCapacity: Int = 60,
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f || data.isEmpty()) return

    val stepX = width / (historyCapacity - 1).toFloat()
    val strokePath = Path()
    val fillPath = Path()

    val vPadPx = verticalPadding.toPx()
    val usableHeight = height - (vPadPx * 2)

    var firstX = width
    data.forEachIndexed { i, value ->
        val secondsAgo = (data.size - 1) - i
        val x = (width - (secondsAgo * stepX)).coerceIn(0f, width)
        val normalizedY = if (maxVal > 0f) (value / maxVal).coerceIn(0f, 1f) else 0f
        val y = height - (normalizedY * usableHeight) - vPadPx

        if (i == 0) {
            firstX = x
            strokePath.moveTo(x, y)
            fillPath.moveTo(x, height)
            fillPath.lineTo(x, y)
        } else {
            strokePath.lineTo(x, y)
            fillPath.lineTo(x, y)
        }
    }

    fillPath.lineTo(width, height)
    fillPath.lineTo(firstX, height)
    fillPath.close()

    drawPath(
        path = fillPath,
        brush =
            Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent),
                startY = 0f,
                endY = height,
            ),
    )
    drawPath(
        path = strokePath,
        color = lineColor,
        style = Stroke(width = strokeWidth.toPx()),
    )
}
