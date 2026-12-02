package dev.jdtech.jellyfin.player.core.syncplay

import android.os.SystemClock
import dev.jdtech.jellyfin.api.JellyfinApi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.Response
import org.jellyfin.sdk.api.operations.SyncPlayApi
import org.jellyfin.sdk.api.operations.SystemApi
import org.jellyfin.sdk.model.api.UtcTimeResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncPlayTimeSyncTest {
    private var monoClockMs = 1_000L

    @Before
    fun setUp() {
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } answers { monoClockMs }
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `sdk DateTime epoch helpers round-trip cleanly using system default zone`() {
        val epochMs = 1_700_000_123_456L
        val sdkDateTime = epochMs.toSdkDateTime()

        assertEquals(epochMs, sdkDateTime.toEpochMilliSystemDefault())
        assertEquals(epochMs.toDouble(), sdkDateTime.toEpochMillisDoubleSystemDefault(), 1.0)
    }

    @Test
    fun `measureOnce calibrates offset and filters large RTT outliers`() = runTest {
        val systemApi = mockk<SystemApi>()
        val jellyfinApi =
            mockk<JellyfinApi>(relaxed = true) { every { this@mockk.systemApi } returns systemApi }
        val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

        val nowWall = System.currentTimeMillis()
        // First probe: low RTT (~20ms), true server offset ~ +500ms.
        val probe1Reception = (nowWall + 510L).toSdkDateTime()
        val probe1Transmission = (nowWall + 510L).toSdkDateTime()
        coEvery { systemApi.getUtcTime() } answers
            {
                monoClockMs += 20L
                val resp =
                    mockk<Response<UtcTimeResponse>> {
                        every { content } returns
                            UtcTimeResponse(
                                requestReceptionTime = probe1Reception,
                                responseTransmissionTime = probe1Transmission,
                            )
                    }
                resp
            }

        assertTrue(timeSync.measureOnce())
        val firstTelemetry = timeSync.telemetry.value
        assertTrue(firstTelemetry.isCalibrated)
        assertTrue(firstTelemetry.rttMs in 15L..25L)

        // Second probe: simulated network spike (+5000ms RTT spike, outlier offset +8000ms).
        val outlierTime = (nowWall + 8_000L).toSdkDateTime()
        coEvery { systemApi.getUtcTime() } answers
            {
                monoClockMs += 5_000L
                mockk<Response<UtcTimeResponse>> {
                    every { content } returns
                        UtcTimeResponse(
                            requestReceptionTime = outlierTime,
                            responseTransmissionTime = outlierTime,
                        )
                }
            }

        assertTrue(timeSync.measureOnce())
        // Should still prefer the clean first sample rather than jumping +8000ms.
        assertEquals(firstTelemetry.offsetMs, timeSync.telemetry.value.offsetMs, 50.0)

        timeSync.stop()
        assertFalse(timeSync.telemetry.value.isCalibrated)
        assertEquals(0L, timeSync.telemetry.value.rttMs)
    }

    @Test
    fun `setExtraTimeOffsetMs shifts playback server time without shifting pure server time`() =
        runTest {
            val systemApi = mockk<SystemApi>()
            val jellyfinApi =
                mockk<JellyfinApi>(relaxed = true) {
                    every { this@mockk.systemApi } returns systemApi
                }
            val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

            val baseWall = System.currentTimeMillis()
            val dt = baseWall.toSdkDateTime()
            coEvery { systemApi.getUtcTime() } returns
                mockk {
                    every { content } returns
                        UtcTimeResponse(
                            requestReceptionTime = dt,
                            responseTransmissionTime = dt,
                        )
                }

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
                itemId = java.util.UUID.randomUUID(),
                playlistItemId = java.util.UUID.randomUUID(),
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
        val systemApi = mockk<SystemApi>()
        val syncPlayApi = mockk<SyncPlayApi>(relaxed = true)
        val jellyfinApi =
            mockk<JellyfinApi>(relaxed = true) {
                every { this@mockk.systemApi } returns systemApi
                every { this@mockk.syncPlayApi } returns syncPlayApi
            }
        val timeSync = SyncPlayTimeSync(jellyfinApi = jellyfinApi, appScope = backgroundScope)

        val dt = System.currentTimeMillis().toSdkDateTime()
        coEvery { systemApi.getUtcTime() } answers
            {
                monoClockMs += 10L
                mockk {
                    every { content } returns
                        UtcTimeResponse(
                            requestReceptionTime = dt,
                            responseTransmissionTime = dt,
                        )
                }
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
}
