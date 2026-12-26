package dev.jdtech.jellyfin.player.core.syncplay

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.api.UtcTimeProbeResult
import dev.jdtech.jellyfin.platform.PlatformClock
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.operations.SyncPlayApi
import org.jellyfin.sdk.model.api.PingRequestDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncPlayTimeSyncTest {
    private var monoClockMs = 1_000L
    private lateinit var prevMonoMillisProvider: () -> Long
    private lateinit var prevMonoNanosProvider: () -> Long

    @Before
    fun setUp() {
        prevMonoMillisProvider = PlatformClock.monotonicMillisProvider
        prevMonoNanosProvider = PlatformClock.monotonicNanosProvider
        PlatformClock.monotonicMillisProvider = { monoClockMs }
        PlatformClock.monotonicNanosProvider = { monoClockMs * 1_000_000L }
    }

    @After
    fun tearDown() {
        PlatformClock.monotonicMillisProvider = prevMonoMillisProvider
        PlatformClock.monotonicNanosProvider = prevMonoNanosProvider
        unmockkAll()
    }

    private fun buildProbe(
        sentWallMs: Double,
        sentMonoMs: Double,
        rttMs: Double,
        offsetMs: Double,
        serverProcessingMs: Double = 0.0,
    ): UtcTimeProbeResult {
        val t1 = sentWallMs + offsetMs + rttMs / 2.0
        val t2 = t1 + serverProcessingMs
        return UtcTimeProbeResult(
            requestSentWallMs = sentWallMs,
            requestSentMonoMs = sentMonoMs,
            responseReceivedMonoMs = sentMonoMs + rttMs + serverProcessingMs,
            requestReceptionTimeUtcMs = t1,
            responseTransmissionTimeUtcMs = t2,
        )
    }

    @Test
    fun `sdk DateTime epoch helpers round-trip cleanly using system default zone`() {
        val epochMs = 1_700_000_123_456L
        val sdkDateTime = epochMs.toSdkDateTime()

        assertEquals(epochMs, sdkDateTime.toEpochMilliSystemDefault())
        assertEquals(epochMs.toDouble(), sdkDateTime.toEpochMillisDoubleSystemDefault(), 1.0)
    }

    @Test
    fun `measureOnce picks lowest-RTT sample even when outnumbered by congested downlink-biased samples`() =
        runTest {
            val jellyfinApi = mockk<JellyfinApi>(relaxed = true)
            val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

            val baseWallMs = 1_700_000_000_000.0
            val probes =
                ArrayDeque(
                    listOf(
                        buildProbe(
                            baseWallMs,
                            monoClockMs.toDouble(),
                            rttMs = 280.0,
                            offsetMs = -476.0,
                        ),
                        buildProbe(
                            baseWallMs + 1_000.0,
                            monoClockMs + 1_000.0,
                            rttMs = 270.0,
                            offsetMs = -472.0,
                        ),
                        buildProbe(
                            baseWallMs + 2_000.0,
                            monoClockMs + 2_000.0,
                            rttMs = 290.0,
                            offsetMs = -480.0,
                        ),
                        buildProbe(
                            baseWallMs + 3_000.0,
                            monoClockMs + 3_000.0,
                            rttMs = 260.0,
                            offsetMs = -470.0,
                        ),
                        buildProbe(
                            baseWallMs + 4_000.0,
                            monoClockMs + 4_000.0,
                            rttMs = 24.0,
                            offsetMs = -351.0,
                        ),
                        buildProbe(
                            baseWallMs + 5_000.0,
                            monoClockMs + 5_000.0,
                            rttMs = 5_000.0,
                            offsetMs = 8_000.0,
                        ),
                    ),
                )
            coEvery { jellyfinApi.probeUtcTime() } answers { probes.removeFirst() }

            repeat(4) { assertTrue(timeSync.measureOnce()) }
            assertEquals(-470.0, timeSync.telemetry.value.offsetMs, 0.01)
            assertEquals(260L, timeSync.telemetry.value.rttMs)

            // Clean low-RTT sample snaps immediately instead of being outvoted by a median.
            assertTrue(timeSync.measureOnce())
            assertTrue(timeSync.telemetry.value.isCalibrated)
            assertEquals(-351.0, timeSync.telemetry.value.offsetMs, 0.01)
            assertEquals(24L, timeSync.telemetry.value.rttMs)

            // Subsequent 5000ms spike is ignored.
            assertTrue(timeSync.measureOnce())
            assertEquals(-351.0, timeSync.telemetry.value.offsetMs, 0.01)
            assertEquals(24L, timeSync.telemetry.value.rttMs)

            timeSync.stop()
            assertFalse(timeSync.telemetry.value.isCalibrated)
            assertEquals(0L, timeSync.telemetry.value.rttMs)
        }

    @Test
    fun `sliding window evicts old samples after 8 measurements`() = runTest {
        val jellyfinApi = mockk<JellyfinApi>(relaxed = true)
        val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

        val baseWallMs = 1_700_000_000_000.0
        var step = 0
        coEvery { jellyfinApi.probeUtcTime() } answers
            {
                val currentStep = step++
                if (currentStep == 0) {
                    buildProbe(baseWallMs, monoClockMs.toDouble(), rttMs = 20.0, offsetMs = -350.0)
                } else {
                    buildProbe(
                        baseWallMs + currentStep * 1_000.0,
                        monoClockMs + currentStep * 1_000.0,
                        rttMs = 100.0,
                        offsetMs = -400.0,
                    )
                }
            }

        // First 8 probes retain the initial 20ms probe inside the 8-sample window.
        repeat(8) { assertTrue(timeSync.measureOnce()) }
        assertEquals(-350.0, timeSync.telemetry.value.offsetMs, 0.01)
        assertEquals(20L, timeSync.telemetry.value.rttMs)

        // 9th probe evicts probe #0, leaving only the 100ms probes in the window.
        assertTrue(timeSync.measureOnce())
        assertEquals(-400.0, timeSync.telemetry.value.offsetMs, 0.01)
        assertEquals(100L, timeSync.telemetry.value.rttMs)
    }

    @Test
    fun `nowServerUtcMsDouble remains monotonic when wall clock jumps between probes`() = runTest {
        val jellyfinApi = mockk<JellyfinApi>(relaxed = true)
        val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

        val trueServerBaseMs = 1_700_000_000_000.0
        val initialWallMs =
            1_700_000_000_350.0 // client wall clock is +350ms ahead (offset = -350ms)

        coEvery { jellyfinApi.probeUtcTime() } returns
            buildProbe(
                sentWallMs = initialWallMs,
                sentMonoMs = monoClockMs.toDouble(),
                rttMs = 20.0,
                offsetMs = -350.0,
            )
        assertTrue(timeSync.measureOnce())

        val serverNowAt1s = timeSync.nowServerUtcMsDouble()
        assertEquals(trueServerBaseMs, serverNowAt1s, 0.01)

        // Advance monotonic clock by 5000ms and simulate OS wall clock jumping +5000ms on a noisy
        // probe.
        monoClockMs += 5_000L
        coEvery { jellyfinApi.probeUtcTime() } returns
            buildProbe(
                sentWallMs = initialWallMs + 10_000.0,
                sentMonoMs = monoClockMs.toDouble(),
                rttMs = 300.0,
                offsetMs = -5_350.0,
            )
        assertTrue(timeSync.measureOnce())

        // Anchor stays on probe #1's monotonic clock offset, advancing strictly by +5000ms.
        assertEquals(trueServerBaseMs + 5_000.0, timeSync.nowServerUtcMsDouble(), 0.01)
    }

    @Test
    fun `reportPing sends one-way ping latency equal to half of RTT`() = runTest {
        val syncPlayApi = mockk<SyncPlayApi>(relaxed = true)
        val jellyfinApi =
            mockk<JellyfinApi>(relaxed = true) {
                every { this@mockk.syncPlayApi } returns syncPlayApi
            }
        val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

        coEvery { jellyfinApi.probeUtcTime() } answers
            {
                buildProbe(
                    sentWallMs = 1_700_000_000_000.0,
                    sentMonoMs = monoClockMs.toDouble(),
                    rttMs = 40.0,
                    offsetMs = -350.0,
                )
            }

        timeSync.start(reportPingToServer = true)
        runCurrent()

        coVerify(atLeast = 1) { syncPlayApi.syncPlayPing(PingRequestDto(ping = 20L)) }
        timeSync.stop()
    }

    @Test
    fun `setExtraTimeOffsetMs shifts playback server time without shifting pure server time`() =
        runTest {
            val jellyfinApi = mockk<JellyfinApi>(relaxed = true)
            val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

            coEvery { jellyfinApi.probeUtcTime() } returns
                buildProbe(
                    sentWallMs = 1_700_000_000_000.0,
                    sentMonoMs = monoClockMs.toDouble(),
                    rttMs = 10.0,
                    offsetMs = 0.0,
                )

            assertTrue(timeSync.measureOnce())
            val pureBefore = timeSync.nowServerUtcMs()
            timeSync.setExtraTimeOffsetMs(150L)

            assertEquals(pureBefore, timeSync.nowServerUtcMs())
            assertEquals(pureBefore + 150L, timeSync.nowPlaybackServerUtcMs())
        }

    @Test
    fun `computeLivePositionMs advances only while group is playing`() {
        val anchorMs = 1_000_000L
        val mediaPlaying =
            SyncPlayActiveGroupMedia(
                itemId = Uuid.random(),
                playlistItemId = Uuid.random(),
                isGroupPlaying = true,
                groupPositionMs = 12_000L,
                anchorServerUtcMs = anchorMs,
            )
        assertEquals(15_500L, mediaPlaying.computeLivePositionMs(anchorMs + 3_500L))

        val mediaPaused = mediaPlaying.copy(isGroupPlaying = false)
        assertEquals(12_000L, mediaPaused.computeLivePositionMs(anchorMs + 3_500L))
    }

    @Test
    fun `triggerFastResync restarts periodic time-sync and ping loops after stop`() = runTest {
        val syncPlayApi = mockk<SyncPlayApi>(relaxed = true)
        val jellyfinApi =
            mockk<JellyfinApi>(relaxed = true) {
                every { this@mockk.syncPlayApi } returns syncPlayApi
            }
        val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

        coEvery { jellyfinApi.probeUtcTime() } answers
            {
                monoClockMs += 10L
                buildProbe(
                    sentWallMs = 1_700_000_000_000.0,
                    sentMonoMs = monoClockMs.toDouble(),
                    rttMs = 10.0,
                    offsetMs = 0.0,
                )
            }

        timeSync.start(reportPingToServer = true)
        runCurrent()
        timeSync.stop()
        assertFalse(timeSync.telemetry.value.isCalibrated)

        timeSync.triggerFastResync()
        runCurrent()
        assertTrue(timeSync.telemetry.value.isCalibrated)

        // Advance past steady-state ping interval (10s) and verify periodic ping continues.
        advanceTimeBy(11_000L)
        runCurrent()
        coVerify(atLeast = 2) { syncPlayApi.syncPlayPing(any()) }

        timeSync.stop()
    }

    @Test
    fun `start runs greedy burst followed by 30s steady probes`() = runTest {
        val jellyfinApi = mockk<JellyfinApi>(relaxed = true)
        val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

        coEvery { jellyfinApi.probeUtcTime() } answers
            {
                buildProbe(
                    sentWallMs = 1_700_000_000_000.0 + monoClockMs,
                    sentMonoMs = monoClockMs.toDouble(),
                    rttMs = 12.0,
                    offsetMs = -350.0,
                )
            }

        timeSync.start(reportPingToServer = false)
        advanceTimeBy(4_500L)
        runCurrent()
        coVerify(exactly = 5) { jellyfinApi.probeUtcTime() }

        // Next steady probe at t = 34s.
        advanceTimeBy(30_000L)
        runCurrent()
        coVerify(exactly = 6) { jellyfinApi.probeUtcTime() }

        // Following steady probe at t = 64s.
        advanceTimeBy(30_000L)
        runCurrent()
        coVerify(exactly = 7) { jellyfinApi.probeUtcTime() }

        timeSync.stop()
    }
}
