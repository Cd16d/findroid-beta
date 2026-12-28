package dev.jdtech.jellyfin.player.core.domain.utils

import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import kotlin.uuid.Uuid

/** Resolved Direct Play and transcoding bitrate limits in bits per second. */
data class PlaybackBitrateConfig(
    val maxStreamingBitrate: Int,
    val maxStaticBitrate: Int,
)

/**
 * Common utilities for calculating streaming bitrates and constructing stream URLs for both local
 * and remote (Cast) players.
 */
object StreamUtils {

    private const val DEFAULT_AUTO_FALLBACK_BPS = 15_000_000
    private const val MIN_STREAM_BITRATE_BPS = 320_000

    /**
     * Computes separate streaming (transcode) and static (Direct Play) bitrates so the user's max
     * transcode bitrate preference limits transcoding and Auto mode without capping compatible
     * Direct Play streams.
     */
    fun computePlaybackBitrates(
        selectedQuality: VideoQualityOption,
        settingMaxBitrateKbps: Int,
        measuredSpeedBps: Int? = null,
        deviceMaxBitrateBps: Int = 120_000_000,
    ): PlaybackBitrateConfig {
        val deviceCap = deviceMaxBitrateBps.coerceAtLeast(MIN_STREAM_BITRATE_BPS)
        val transcodeCapBps =
            (settingMaxBitrateKbps * 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt().takeIf {
                it > 0
            }

        return when {
            selectedQuality.isOriginal ->
                PlaybackBitrateConfig(
                    maxStreamingBitrate =
                        transcodeCapBps?.let { minOf(it, deviceCap) } ?: deviceCap,
                    maxStaticBitrate = deviceCap,
                )
            selectedQuality.isAuto -> {
                val speed =
                    (measuredSpeedBps ?: DEFAULT_AUTO_FALLBACK_BPS).coerceAtLeast(
                        MIN_STREAM_BITRATE_BPS,
                    )
                val staticLimit = minOf(speed, deviceCap)
                val streamingLimit =
                    listOfNotNull(speed, transcodeCapBps, deviceCap)
                        .min()
                        .coerceAtLeast(MIN_STREAM_BITRATE_BPS)
                PlaybackBitrateConfig(
                    maxStreamingBitrate = streamingLimit,
                    maxStaticBitrate = staticLimit,
                )
            }
            else -> {
                val target =
                    (selectedQuality.bitrateBps ?: deviceCap).coerceAtLeast(MIN_STREAM_BITRATE_BPS)
                val streamingLimit =
                    listOfNotNull(target, transcodeCapBps, deviceCap)
                        .min()
                        .coerceAtLeast(MIN_STREAM_BITRATE_BPS)
                PlaybackBitrateConfig(
                    maxStreamingBitrate = streamingLimit,
                    maxStaticBitrate = deviceCap,
                )
            }
        }
    }

    /**
     * Computes the effective streaming bitrate in bits per second (bps) by combining user settings
     * (e.g., maximum transcode bitrate limit) and the requested bitrate / measured network speed.
     *
     * @param settingMaxBitrateKbps The configured maximum bitrate in Kbps from preferences (0 or
     *   negative means unlimited).
     * @param requestedBitrate The target bitrate in bps (e.g. from selected quality preset or auto
     *   speed test).
     * @param isOriginal Whether original/direct quality was chosen.
     * @return The effective bitrate in bps, or null if original/unrestricted.
     */
    fun computeEffectiveBitrate(
        settingMaxBitrateKbps: Int,
        requestedBitrate: Int? = null,
        isOriginal: Boolean = false,
        isAuto: Boolean = false,
    ): Int? {
        val settingBitrateBps =
            (settingMaxBitrateKbps * 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return when {
            isOriginal -> null
            isAuto && settingBitrateBps > 0 && requestedBitrate != null ->
                minOf(requestedBitrate, settingBitrateBps)
            isAuto && settingBitrateBps > 0 -> settingBitrateBps
            requestedBitrate != null -> requestedBitrate
            else -> null
        }
    }

    /**
     * Builds a full playback URL, handling both direct play endpoints and transcoding/remuxing
     * endpoints. Ensures consistent handling of leading slashes, base URL trimming, and external
     * audio stream index injection.
     *
     * @param baseUrl Server base URL.
     * @param itemId Item UUID.
     * @param mediaSourceId Media source ID.
     * @param transcodingUrl Relative or absolute transcoding URL from server playback info.
     * @param audioStreamIndex Optional external or selected audio stream index.
     * @return Full stream URL formatted for playback.
     */
    fun buildStreamUrl(
        baseUrl: String,
        itemId: Uuid,
        mediaSourceId: String?,
        transcodingUrl: String?,
        audioStreamIndex: Int? = null,
    ): String {
        val cleanBase = baseUrl.trimEnd('/')
        return if (!transcodingUrl.isNullOrBlank()) {
            val cleanPath =
                if (transcodingUrl.startsWith("/")) transcodingUrl else "/$transcodingUrl"
            "$cleanBase$cleanPath"
        } else {
            val sourceParam =
                if (!mediaSourceId.isNullOrBlank()) "&MediaSourceId=$mediaSourceId" else ""
            "$cleanBase/Videos/$itemId/stream?static=true$sourceParam"
        }
    }
}
