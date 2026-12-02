package dev.jdtech.jellyfin.player.core.syncplay

import android.os.SystemClock
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.di.ApplicationScope
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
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
import timber.log.Timber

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
 * anchored to monotonic [SystemClock.elapsedRealtime] so system wall-clock jumps never disrupt
 * playback sync (mirroring `jellyfin-web`'s `TimeSyncServer` + `TimeSyncManager`).
 */
@Singleton
class SyncPlayTimeSync
@Inject
constructor(
    private val jellyfinApi: JellyfinApi,
    @param:ApplicationScope private val appScope: CoroutineScope,
) {
    private data class TimeSample(
        val offsetMs: Double,
        val rttMs: Double,
    )

    private data class TimeAnchor(
        val serverUtcMs: Double,
        val elapsedRealtimeMs: Long,
        val rawOffsetMs: Double,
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

    /**
     * Returns the pure estimated server UTC epoch milliseconds using `Double` precision (without
     * local [extraTimeOffsetMs] audio/display compensation).
     */
    fun nowServerUtcMsDouble(): Double {
        val current = anchor ?: return System.currentTimeMillis().toDouble()
        val elapsedDelta =
            (SystemClock.elapsedRealtime() - current.elapsedRealtimeMs).coerceAtLeast(0L).toDouble()
        return current.serverUtcMs + elapsedDelta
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

    /** Executes a single `GET /GetUtcTime` NTP probe and updates the filtered monotonic anchor. */
    suspend fun measureOnce(): Boolean {
        if (isStopped) {
            return false
        }
        val probeGeneration = generation.get()
        return try {
            val t0Wall = System.currentTimeMillis().toDouble()
            val t0Mono = SystemClock.elapsedRealtime()
            val response = jellyfinApi.systemApi.getUtcTime().content
            val t3Mono = SystemClock.elapsedRealtime()

            val clientElapsedMs = (t3Mono - t0Mono).coerceAtLeast(0L).toDouble()
            val t3Wall = t0Wall + clientElapsedMs
            val t1 = response.requestReceptionTime.toEpochMillisDoubleSystemDefault()
            val t2 = response.responseTransmissionTime.toEpochMillisDoubleSystemDefault()

            val rttMs = ((t3Wall - t0Wall) - (t2 - t1)).coerceAtLeast(0.0)
            val offsetMs = ((t1 - t0Wall) + (t2 - t3Wall)) / 2.0

            synchronized(sampleLock) {
                if (isStopped || probeGeneration != generation.get()) {
                    return false
                }
                if (samples.size >= MAX_HISTORY_SIZE) {
                    samples.removeFirst()
                }
                samples.addLast(TimeSample(offsetMs = offsetMs, rttMs = rttMs))
                val (chosenOffsetMs, chosenRttMs) = selectFilteredSampleLocked()

                anchor =
                    TimeAnchor(
                        serverUtcMs = t3Wall + chosenOffsetMs,
                        elapsedRealtimeMs = t3Mono,
                        rawOffsetMs = chosenOffsetMs,
                    )

                _telemetry.update { current ->
                    current.copy(
                        offsetMs = chosenOffsetMs + extraTimeOffsetMs.toDouble(),
                        rttMs = chosenRttMs.roundToLong(),
                        isCalibrated = true,
                    )
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "SyncPlay time-sync probe failed")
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
        val currentTelemetry = _telemetry.value
        if (!currentTelemetry.isCalibrated) return
        try {
            jellyfinApi.syncPlayApi.syncPlayPing(PingRequestDto(ping = currentTelemetry.rttMs))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.d(e, "SyncPlay ping report failed")
        }
    }

    /**
     * Retains the lowest-RTT samples (matching Jellyfin Web's lowest-delay selection) and rejects
     * transient jitter spikes before computing the median offset and RTT.
     */
    private fun selectFilteredSampleLocked(): Pair<Double, Double> {
        val bestByRtt = samples.sortedBy { it.rttMs }.take(BEST_SAMPLE_COUNT)
        val minRtt = bestByRtt.first().rttMs
        val maxAllowedRtt =
            minOf(MAX_OUTLIER_RTT_MS.toDouble(), minRtt * 2.0 + OUTLIER_RTT_MARGIN_MS)
        val kept = bestByRtt.filter { it.rttMs <= maxAllowedRtt }
        return if (kept.size >= MIN_SAMPLES_FOR_MEDIAN) {
            val sortedOffsets = kept.map { it.offsetMs }.sorted()
            val sortedRtts = kept.map { it.rttMs }.sorted()
            val mid = sortedOffsets.size / 2
            val medianOffset =
                if (sortedOffsets.size % 2 == 0) {
                    (sortedOffsets[mid - 1] + sortedOffsets[mid]) / 2.0
                } else {
                    sortedOffsets[mid]
                }
            val medianRtt =
                if (sortedRtts.size % 2 == 0) {
                    (sortedRtts[mid - 1] + sortedRtts[mid]) / 2.0
                } else {
                    sortedRtts[mid]
                }
            medianOffset to medianRtt
        } else {
            val best = bestByRtt.first()
            best.offsetMs to best.rttMs
        }
    }

    companion object {
        private const val GREEDY_BURST_COUNT = 8
        private const val GREEDY_BURST_INTERVAL_MS = 120L
        private const val STEADY_INTERVAL_MS = 60_000L
        private const val MAX_HISTORY_SIZE = 12
        private const val BEST_SAMPLE_COUNT = 8
        private const val MIN_SAMPLES_FOR_MEDIAN = 3
        private const val MAX_OUTLIER_RTT_MS = 1_500L
        private const val OUTLIER_RTT_MARGIN_MS = 50L
        private const val SERVER_PING_REPORT_INTERVAL_MS = 10_000L
        private const val INITIAL_CALIBRATION_TIMEOUT_MS = 2_500L
    }
}
