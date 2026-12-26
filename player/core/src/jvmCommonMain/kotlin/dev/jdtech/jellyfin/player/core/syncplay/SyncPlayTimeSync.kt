package dev.jdtech.jellyfin.player.core.syncplay

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.monotonicNanos
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.model.DateTime
import org.jellyfin.sdk.model.api.PingRequestDto

/**
 * SDK `DateTimeSerializer` converts UTC ISO-8601 strings to/from `ZoneId.systemDefault()`, so epoch
 * conversions must use the system default zone rather than `ZoneOffset.UTC`.
 */
fun DateTime.toEpochMilliSystemDefault(): Long =
    atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Sub-millisecond epoch conversion matching `DateTimeSerializer`'s `ZoneId.systemDefault()`. */
fun DateTime.toEpochMillisDoubleSystemDefault(): Double {
    val instant = atZone(ZoneId.systemDefault()).toInstant()
    return instant.epochSecond * 1000.0 + instant.nano / 1_000_000.0
}

fun Long.toSdkDateTime(): DateTime =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDateTime()

/**
 * Maintains a sub-millisecond NTP clock offset and RTT estimate against the Jellyfin server,
 * anchored to monotonic [monotonicNanos] so system wall-clock jumps never disrupt playback sync
 * (mirroring `jellyfin-web`'s `TimeSyncServer` + `TimeSyncManager`).
 */
class SyncPlayTimeSync
constructor(
    private val jellyfinApi: JellyfinApi,
    private val appScope: CoroutineScope,
) {
    private data class TimeSample(
        val offsetMs: Double,
        val monoOffsetMs: Double,
        val rttMs: Double,
    )

    private data class TimeAnchor(
        val monoOffsetMs: Double,
        val rawOffsetMs: Double,
        val rawRttMs: Double,
    )

    private val _telemetry = MutableStateFlow(SyncPlayTimeTelemetry())
    val telemetry: StateFlow<SyncPlayTimeTelemetry> = _telemetry.asStateFlow()

    private val lifecycleLock = Any()
    private val sampleLock = Any()
    private val samples = ArrayDeque<TimeSample>(MAX_HISTORY_SIZE)
    private val generation = AtomicLong(0L)

    @Volatile private var anchor: TimeAnchor? = null
    @Volatile private var extraTimeOffsetMs: Long = 0L

    private var timeSyncJob: Job? = null
    private var pingReportJob: Job? = null
    private var fastResyncJob: Job? = null

    @Volatile private var isStopped: Boolean = false

    /** Applies the user-configured manual latency compensation offset in milliseconds. */
    fun setExtraTimeOffsetMs(offsetMs: Long) {
        extraTimeOffsetMs = offsetMs
        val currentAnchor = anchor
        _telemetry.update { current ->
            val effectiveOffset =
                if (current.isCalibrated && currentAnchor != null) {
                    currentAnchor.rawOffsetMs + offsetMs.toDouble()
                } else {
                    offsetMs.toDouble()
                }
            current.copy(offsetMs = effectiveOffset)
        }
    }

    private fun elapsedRealtimeMsDouble(): Double = monotonicNanos() / 1_000_000.0

    /**
     * Returns the pure estimated server UTC epoch milliseconds using `Double` precision (without
     * local [extraTimeOffsetMs] audio/display compensation).
     */
    fun nowServerUtcMsDouble(): Double {
        val current = anchor ?: return System.currentTimeMillis().toDouble()
        return elapsedRealtimeMsDouble() + current.monoOffsetMs
    }

    /** Returns the pure estimated server UTC epoch milliseconds using the monotonic anchor. */
    fun nowServerUtcMs(): Long = nowServerUtcMsDouble().roundToLong()

    /**
     * Returns the pure estimated server time as an SDK [DateTime] in `ZoneId.systemDefault()`. Used
     * for outbound `/SyncPlay/Ready` and `/SyncPlay/Buffering` reports.
     */
    fun nowServerDateTime(): DateTime = nowServerUtcMs().toSdkDateTime()

    /**
     * Returns the playback-compensated server UTC epoch milliseconds (`nowServerUtcMsDouble +
     * extraTimeOffsetMs`) used locally when evaluating drift and command execution timing.
     */
    fun nowPlaybackServerUtcMsDouble(): Double =
        nowServerUtcMsDouble() + extraTimeOffsetMs.toDouble()

    /** Returns the playback-compensated server UTC epoch milliseconds. */
    fun nowPlaybackServerUtcMs(): Long = nowPlaybackServerUtcMsDouble().roundToLong()

    /** Suspends until at least one NTP calibration probe completes (up to [timeoutMs]). */
    suspend fun awaitInitialCalibration(timeoutMs: Long = INITIAL_CALIBRATION_TIMEOUT_MS): Boolean {
        if (_telemetry.value.isCalibrated) return true
        val needsStart = synchronized(lifecycleLock) { timeSyncJob?.isActive != true }
        if (needsStart) {
            start(reportPingToServer = true)
        }
        return withTimeoutOrNull(timeoutMs.milliseconds) { telemetry.first { it.isCalibrated } } !=
            null
    }

    /**
     * Starts greedy initial calibration followed by steady-state drift and ping reporting loops.
     */
    fun start(reportPingToServer: Boolean = true) {
        synchronized(lifecycleLock) {
            stop()
            isStopped = false
            timeSyncJob = appScope.launch {
                runGreedyBurst(reportAfterFirstSample = reportPingToServer)
                if (reportPingToServer && isActive) {
                    reportPing()
                }
                while (isActive) {
                    delay(STEADY_INTERVAL_MS.milliseconds)
                    measureOnce()
                }
            }
            if (reportPingToServer) {
                pingReportJob = appScope.launch {
                    while (isActive) {
                        delay(SERVER_PING_REPORT_INTERVAL_MS.milliseconds)
                        reportPing()
                    }
                }
            }
        }
    }

    /**
     * Runs a quick recalibration burst without clearing the existing monotonic anchor, or restarts
     * the periodic time-sync and ping loops if they were stopped (e.g. after offline mode).
     */
    fun triggerFastResync() {
        synchronized(lifecycleLock) {
            if (timeSyncJob?.isActive != true || pingReportJob?.isActive != true) {
                start(reportPingToServer = true)
                return
            }
            isStopped = false
            fastResyncJob?.cancel()
            fastResyncJob = appScope.launch {
                runGreedyBurst(reportAfterFirstSample = true)
                reportPing()
            }
        }
    }

    /** Stops all periodic time-sync and ping tasks and clears calibration state synchronously. */
    fun stop() {
        synchronized(lifecycleLock) {
            isStopped = true
            timeSyncJob?.cancel()
            timeSyncJob = null
            pingReportJob?.cancel()
            pingReportJob = null
            fastResyncJob?.cancel()
            fastResyncJob = null
        }
        synchronized(sampleLock) {
            generation.incrementAndGet()
            anchor = null
            samples.clear()
            _telemetry.value = SyncPlayTimeTelemetry(offsetMs = extraTimeOffsetMs.toDouble())
        }
    }

    /**
     * Executes a single `GET /GetUtcTime` NTP probe and updates the lowest-RTT monotonic anchor.
     */
    suspend fun measureOnce(): Boolean {
        if (isStopped) {
            return false
        }
        val probeGeneration = generation.get()
        return try {
            val probe = jellyfinApi.probeUtcTime()

            val clientElapsedMs =
                (probe.responseReceivedMonoMs - probe.requestSentMonoMs).coerceAtLeast(0.0)
            val t0Wall = probe.requestSentWallMs
            val t3Wall = t0Wall + clientElapsedMs
            val t1 = probe.requestReceptionTimeUtcMs
            val t2 = probe.responseTransmissionTimeUtcMs

            val rttMs = (clientElapsedMs - (t2 - t1)).coerceAtLeast(0.0)
            val offsetMs = ((t1 - t0Wall) + (t2 - t3Wall)) / 2.0
            val monoOffsetMs =
                ((t1 - probe.requestSentMonoMs) + (t2 - probe.responseReceivedMonoMs)) / 2.0

            val bestSample: TimeSample
            val sampleCount: Int
            synchronized(sampleLock) {
                if (isStopped || probeGeneration != generation.get()) {
                    return false
                }
                if (samples.size >= MAX_HISTORY_SIZE) {
                    samples.removeFirst()
                }
                samples.addLast(
                    TimeSample(
                        offsetMs = offsetMs,
                        monoOffsetMs = monoOffsetMs,
                        rttMs = rttMs,
                    ),
                )
                // Match jellyfin-web's TimeSync.updateTimeOffset(): always select the minimum-RTT
                // sample in the sliding window so congested downlink samples cannot bias offset.
                bestSample = samples.minBy { it.rttMs }
                sampleCount = samples.size

                anchor =
                    TimeAnchor(
                        monoOffsetMs = bestSample.monoOffsetMs,
                        rawOffsetMs = bestSample.offsetMs,
                        rawRttMs = bestSample.rttMs,
                    )

                _telemetry.update { current ->
                    current.copy(
                        offsetMs = bestSample.offsetMs + extraTimeOffsetMs.toDouble(),
                        rttMs = bestSample.rttMs.roundToLong(),
                        isCalibrated = true,
                    )
                }
            }
            Logger.d(
                TAG,
                String.format(
                    Locale.ROOT,
                    "SyncPlay time-sync probe rtt=%.2fms offset=%.2fms (best rtt=%.2fms offset=%.2fms samples=%d)",
                    rttMs,
                    offsetMs,
                    bestSample.rttMs,
                    bestSample.offsetMs,
                    sampleCount,
                ),
            )
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(TAG, "SyncPlay time-sync probe failed", e)
            false
        }
    }

    private suspend fun runGreedyBurst(reportAfterFirstSample: Boolean) {
        var reportedFirst = false
        repeat(GREEDY_BURST_COUNT) { index ->
            val ok = measureOnce()
            if (reportAfterFirstSample && !reportedFirst && ok) {
                reportedFirst = true
                reportPing()
            }
            if (index < GREEDY_BURST_COUNT - 1) {
                delay(GREEDY_BURST_INTERVAL_MS.milliseconds)
            }
        }
    }

    private suspend fun reportPing() {
        val currentAnchor = anchor
        if (!_telemetry.value.isCalibrated || currentAnchor == null) return
        try {
            // Jellyfin Server and jellyfin-web expect one-way ping latency (round(RTT / 2)).
            val oneWayPingMs = (currentAnchor.rawRttMs / 2.0).roundToLong()
            jellyfinApi.syncPlayApi.syncPlayPing(PingRequestDto(ping = oneWayPingMs))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(TAG, "SyncPlay ping report failed", e)
        }
    }

    companion object {
        private const val TAG = "SyncPlayTimeSync"
        private const val GREEDY_BURST_COUNT = 5
        private const val GREEDY_BURST_INTERVAL_MS = 1_000L
        private const val STEADY_INTERVAL_MS = 30_000L
        private const val MAX_HISTORY_SIZE = 8
        private const val SERVER_PING_REPORT_INTERVAL_MS = 10_000L
        private const val INITIAL_CALIBRATION_TIMEOUT_MS = 2_500L
    }
}
