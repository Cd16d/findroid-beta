package dev.jdtech.jellyfin.api

/** Wire-timed RTT probe result returned by `/GetUtcTime` for SyncPlay NTP offset estimation. */
data class UtcTimeProbeResult(
    val requestSentWallMs: Double,
    val requestSentMonoMs: Double,
    val responseReceivedMonoMs: Double,
    val requestReceptionTimeUtcMs: Double,
    val responseTransmissionTimeUtcMs: Double,
)
