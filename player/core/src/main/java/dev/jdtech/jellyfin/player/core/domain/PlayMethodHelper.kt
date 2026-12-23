package dev.jdtech.jellyfin.player.core.domain

import androidx.core.net.toUri
import dev.jdtech.jellyfin.models.FindroidPlayMethod

/**
 * Utility for determining the accurate [PlayMethod] (Direct Play, Direct Stream, or Transcode)
 * based on the server media source, requested settings, and transcoding parameters.
 */
object PlayMethodHelper {
    private val VIDEO_TRANSCODE_REASONS =
        setOf(
            "VideoCodecNotSupported",
            "VideoProfileNotSupported",
            "VideoLevelNotSupported",
            "VideoResolutionNotSupported",
            "VideoBitrateExceedsLimit",
            "VideoFramerateExceedsLimit",
            "RefFramesNotSupported",
            "AnamorphicVideoNotSupported",
            "InterlacedVideoNotSupported",
            "VideoRangeTypeNotSupported",
            "ContainerBitrateExceedsLimit",
        )

    /**
     * Determines the active [PlayMethod].
     *
     * @param supportsDirectPlay Whether the media source supports direct play.
     * @param enableDirectPlay Whether direct play was allowed in the request.
     * @param transcodingUrl The transcoding URL returned by the server, if any.
     * @return [PlayMethod.DIRECT_PLAY], [PlayMethod.DIRECT_STREAM], or [PlayMethod.TRANSCODE].
     */
    fun determinePlayMethod(
        supportsDirectPlay: Boolean,
        enableDirectPlay: Boolean,
        transcodingUrl: String?,
    ): FindroidPlayMethod {
        if (transcodingUrl.isNullOrBlank()) {
            return if (supportsDirectPlay && enableDirectPlay) {
                FindroidPlayMethod.DIRECT_PLAY
            } else {
                FindroidPlayMethod.TRANSCODE
            }
        }

        if (supportsDirectPlay && enableDirectPlay && transcodingUrl.contains("static=true")) {
            return FindroidPlayMethod.DIRECT_PLAY
        }

        val uri = runCatching { transcodingUrl.toUri() }.getOrNull()
        val reasons =
            uri?.getQueryParameter("TranscodeReasons")
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() } ?: emptyList()

        if (reasons.isEmpty()) {
            return if (supportsDirectPlay && enableDirectPlay) FindroidPlayMethod.DIRECT_PLAY
            else FindroidPlayMethod.DIRECT_STREAM
        }

        val hasVideoTranscodeReason = reasons.any { it in VIDEO_TRANSCODE_REASONS }
        return if (hasVideoTranscodeReason) {
            FindroidPlayMethod.TRANSCODE
        } else {
            FindroidPlayMethod.DIRECT_STREAM
        }
    }
}
