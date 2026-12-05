package dev.jdtech.jellyfin.player.local.syncplay

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayActiveGroupMedia
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCommandEnvelope
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCorrectionMode
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayGroup
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayQueueEntry
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeSync
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeTelemetry
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimingConfig
import dev.jdtech.jellyfin.player.core.syncplay.toSdkDateTime
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.PlayQueueUpdate
import org.jellyfin.sdk.model.api.SendCommand
import org.jellyfin.sdk.model.api.SendCommandType
import org.jellyfin.sdk.model.api.SyncPlayQueueItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncPlayPlaybackBridgeTest {
    private var monoClockMs = 50_000L
    private var playerPositionMs = 10_000L
    private var playerPlaying = false
    private var playbackState = Player.STATE_READY

    private lateinit var syncPlayState: MutableStateFlow<SyncPlayState>
    private lateinit var commandsFlow: MutableSharedFlow<SyncPlayCommandEnvelope>
    private lateinit var queueUpdatesFlow: MutableSharedFlow<PlayQueueUpdate>
    private lateinit var timeTelemetry: MutableStateFlow<SyncPlayTimeTelemetry>
    private lateinit var telemetryCaptor: MutableList<Triple<Double, Float, SyncPlayCorrectionMode>>

    private lateinit var player: Player
    private lateinit var syncPlayManager: SyncPlayManager
    private lateinit var timeSync: SyncPlayTimeSync
    private lateinit var callbacks: SyncPlayPlayerCallbacks

    private val groupId = UUID.randomUUID()
    private val itemId = UUID.randomUUID()
    private val playlistItemId = UUID.randomUUID()

    @Before
    fun setUp() {
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } answers { monoClockMs }

        telemetryCaptor = mutableListOf()
        val mediaItem = MediaItem.Builder().setMediaId(itemId.toString()).build()
        player =
            mockk(relaxed = true) {
                every { currentMediaItem } returns mediaItem
                every { currentPosition } answers { playerPositionMs }
                every { isPlaying } answers { playerPlaying }
                every { playbackState } answers { this@SyncPlayPlaybackBridgeTest.playbackState }
                every { playbackParameters } returns PlaybackParameters(1.0f)
                every { play() } answers { playerPlaying = true }
                every { pause() } answers { playerPlaying = false }
            }

        syncPlayState =
            MutableStateFlow(
                SyncPlayState(
                    connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                    activeGroup =
                        SyncPlayGroup(
                            groupId = groupId,
                            groupName = "Test Group",
                            state = GroupStateType.PLAYING,
                            participants = listOf("David"),
                        ),
                    queue =
                        listOf(
                            SyncPlayQueueEntry(itemId = itemId, playlistItemId = playlistItemId),
                        ),
                    playingItemIndex = 0,
                    activeGroupMedia =
                        SyncPlayActiveGroupMedia(
                            itemId = itemId,
                            playlistItemId = playlistItemId,
                            isGroupPlaying = true,
                        ),
                    timingConfig =
                        SyncPlayTimingConfig(
                            enableSyncCorrection = true,
                            enableSpeedToSync = true,
                            enableSkipToSync = true,
                            minDelaySpeedToSyncMs = 60L,
                            maxDelaySpeedToSyncMs = 2_000L,
                            minDelaySkipToSyncMs = 3_000L,
                            speedToSyncDurationMs = 1_000L,
                            maxSpeedAdjustment = 0.25f,
                        ),
                ),
            )
        commandsFlow = MutableSharedFlow(extraBufferCapacity = 32)
        queueUpdatesFlow = MutableSharedFlow(extraBufferCapacity = 32)
        timeTelemetry = MutableStateFlow(SyncPlayTimeTelemetry(isCalibrated = true))

        syncPlayManager =
            mockk(relaxed = true) {
                every { state } returns syncPlayState
                every { commands } returns commandsFlow
                every { queueUpdates } returns queueUpdatesFlow
                every { consumePendingPlayQueueUpdate() } returns null
                every { updateDriftTelemetry(any(), any(), any()) } answers
                    {
                        telemetryCaptor.add(
                            Triple(
                                firstArg<Double>(),
                                thirdArg<Float>(),
                                secondArg<SyncPlayCorrectionMode>(),
                            ),
                        )
                    }
            }
        timeSync =
            mockk(relaxed = true) {
                every { telemetry } returns timeTelemetry
                every { nowPlaybackServerUtcMs() } answers { 1_700_000_000_000L + monoClockMs }
                every { nowPlaybackServerUtcMsDouble() } answers
                    {
                        (1_700_000_000_000L + monoClockMs).toDouble()
                    }
            }
        callbacks =
            mockk(relaxed = true) {
                every { hasInitializedPlayback() } returns true
                every { isTranscodingStream() } returns false
            }
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `stale SendCommand older than PlayQueueUpdate is ignored`() = runTest {
        val bridge =
            SyncPlayPlaybackBridge(
                player = player,
                syncPlayManager = syncPlayManager,
                timeSync = timeSync,
                scope = backgroundScope,
                callbacks = callbacks,
            )
        bridge.start()
        runCurrent()

        val serverNowMs = 1_700_000_000_000L + monoClockMs
        val item2Id = UUID.randomUUID()
        val playlistItem2Id = UUID.randomUUID()
        playerPositionMs = 30_000L

        // Update state queue to playlistItem2, and switch active media item id on mock player.
        val mediaItem2 = MediaItem.Builder().setMediaId(item2Id.toString()).build()
        every { player.currentMediaItem } returns mediaItem2
        syncPlayState.value =
            syncPlayState.value.copy(
                queue =
                    listOf(
                        SyncPlayQueueEntry(itemId = itemId, playlistItemId = playlistItemId),
                        SyncPlayQueueEntry(itemId = item2Id, playlistItemId = playlistItem2Id),
                    ),
                playingItemIndex = 1,
                activeGroupMedia =
                    SyncPlayActiveGroupMedia(
                        itemId = item2Id,
                        playlistItemId = playlistItem2Id,
                        isGroupPlaying = true,
                    ),
            )

        // Emit newer PlayQueueUpdate for playlistItem2 (at serverNowMs, position 30s,
        // playing=true).
        val queueUpdate =
            mockk<PlayQueueUpdate>(relaxed = true) {
                every { playlist } returns
                    listOf(
                        SyncPlayQueueItem(itemId = itemId, playlistItemId = playlistItemId),
                        SyncPlayQueueItem(itemId = item2Id, playlistItemId = playlistItem2Id),
                    )
                every { playingItemIndex } returns 1
                every { startPositionTicks } returns 30_000L * 10_000L
                every { lastUpdate } returns serverNowMs.toSdkDateTime()
                every { isPlaying } returns true
            }
        queueUpdatesFlow.tryEmit(queueUpdate)
        runCurrent()
        assertTrue(playerPlaying)

        // Emit older SendCommand referencing previous playlistItemId1: must be rejected.
        val stalePause =
            mockk<SendCommand>(relaxed = true) {
                every { groupId } returns this@SyncPlayPlaybackBridgeTest.groupId
                every { playlistItemId } returns this@SyncPlayPlaybackBridgeTest.playlistItemId
                every { command } returns SendCommandType.PAUSE
                every { emittedAt } returns (serverNowMs - 5_000L).toSdkDateTime()
                every { `when` } returns (serverNowMs - 5_000L).toSdkDateTime()
                every { positionTicks } returns 10_000L * 10_000L
            }
        commandsFlow.tryEmit(SyncPlayCommandEnvelope(stalePause))
        runCurrent()

        assertTrue(playerPlaying)
    }

    @Test
    fun `evaluateDrift adjusts speed in SpeedToSync window, skips on huge drift, and resets when paused`() =
        runTest {
            val bridge =
                SyncPlayPlaybackBridge(
                    player = player,
                    syncPlayManager = syncPlayManager,
                    timeSync = timeSync,
                    scope = backgroundScope,
                    callbacks = callbacks,
                )
            bridge.start()
            runCurrent()

            val baseServerMs = 1_700_000_000_000L + monoClockMs
            playerPositionMs = 20_000L
            val queueUpdate =
                mockk<PlayQueueUpdate>(relaxed = true) {
                    every { playlist } returns
                        listOf(
                            SyncPlayQueueItem(itemId = itemId, playlistItemId = playlistItemId),
                        )
                    every { playingItemIndex } returns 0
                    every { startPositionTicks } returns 20_000L * 10_000L
                    every { lastUpdate } returns baseServerMs.toSdkDateTime()
                    every { isPlaying } returns true
                }
            queueUpdatesFlow.tryEmit(queueUpdate)
            runCurrent()

            // Pass initial post-seek grace window (~1500ms) and drift player behind by 500ms.
            monoClockMs += 2_000L
            playerPositionMs = 21_500L
            advanceTimeBy(350L)
            runCurrent()

            assertTrue(bridge.isSyncSpeedOverrideActive)
            verify(atLeast = 1) { player.setPlaybackSpeed(match { it > 1.0f }) }

            // Fall far behind (+6_000ms) -> triggers SkipToSync hard seek & resets speed.
            monoClockMs += 500L
            playerPositionMs = 16_500L
            advanceTimeBy(350L)
            runCurrent()

            verify(atLeast = 1) { player.seekTo(match { it >= 22_000L }) }
            assertFalse(bridge.isSyncSpeedOverrideActive)

            // Transition to PAUSED: drift telemetry must reset back to NONE / 0.0 / 1.0f.
            syncPlayState.value =
                syncPlayState.value.copy(
                    activeGroup =
                        syncPlayState.value.activeGroup!!.copy(state = GroupStateType.PAUSED),
                )
            playerPlaying = false
            advanceTimeBy(350L)
            runCurrent()

            assertEquals(
                Triple(0.0, 1.0f, SyncPlayCorrectionMode.NONE),
                telemetryCaptor.last(),
            )
        }

    @Test
    fun `onLocalStreamReloadStarted prevents PlayQueueUpdate from triggering duplicate item load`() =
        runTest {
            syncPlayState.value =
                syncPlayState.value.copy(
                    activeGroupMedia =
                        syncPlayState.value.activeGroupMedia!!.copy(
                            groupPositionMs = 45_000L,
                            anchorServerUtcMs = 1_700_000_000_000L + monoClockMs,
                        ),
                )
            val bridge =
                SyncPlayPlaybackBridge(
                    player = player,
                    syncPlayManager = syncPlayManager,
                    timeSync = timeSync,
                    scope = backgroundScope,
                    callbacks = callbacks,
                )
            bridge.start()
            runCurrent()

            bridge.onLocalStreamReloadStarted(positionMs = 45_000L)
            assertTrue(bridge.isWaitingForReloadReady())
            assertEquals(45_000L, bridge.getReloadTargetPositionMs(fallbackPosMs = 0L))

            val otherItemQueue =
                mockk<PlayQueueUpdate>(relaxed = true) {
                    every { playlist } returns
                        listOf(
                            SyncPlayQueueItem(itemId = itemId, playlistItemId = playlistItemId),
                        )
                    every { playingItemIndex } returns 0
                    every { startPositionTicks } returns 12_000L * 10_000L
                    every { lastUpdate } returns (1_700_000_000_000L + monoClockMs).toSdkDateTime()
                    every { isPlaying } returns true
                }
            queueUpdatesFlow.tryEmit(otherItemQueue)
            runCurrent()

            verify(exactly = 0) { callbacks.loadSyncPlayMediaItem(any(), any(), any()) }
            bridge.onLocalStreamReloadAborted()
            assertFalse(bridge.isWaitingForReloadReady())
        }

    @Test
    fun `remote SEEK pauses local player while group waits`() = runTest {
        playerPlaying = true
        val bridge =
            SyncPlayPlaybackBridge(
                player = player,
                syncPlayManager = syncPlayManager,
                timeSync = timeSync,
                scope = backgroundScope,
                callbacks = callbacks,
            )
        bridge.start()
        runCurrent()

        val serverNowMs = 1_700_000_000_000L + monoClockMs
        val seekCmd =
            mockk<SendCommand>(relaxed = true) {
                every { groupId } returns this@SyncPlayPlaybackBridgeTest.groupId
                every { playlistItemId } returns this@SyncPlayPlaybackBridgeTest.playlistItemId
                every { command } returns SendCommandType.SEEK
                every { emittedAt } returns serverNowMs.toSdkDateTime()
                every { `when` } returns serverNowMs.toSdkDateTime()
                every { positionTicks } returns 10_050L * 10_000L
            }
        commandsFlow.tryEmit(SyncPlayCommandEnvelope(seekCmd))
        runCurrent()

        assertFalse(playerPlaying)
        verify(atLeast = 1) { player.pause() }
    }

    @Test
    fun `initiator auto-unpauses when player reaches READY and group transitions to PAUSED`() =
        runTest {
            playbackState = Player.STATE_BUFFERING
            syncPlayState.value =
                syncPlayState.value.copy(
                    activeGroup =
                        syncPlayState.value.activeGroup!!.copy(state = GroupStateType.WAITING),
                    activeGroupMedia =
                        syncPlayState.value.activeGroupMedia!!.copy(isGroupPlaying = false),
                )
            every { syncPlayManager.consumeInitiatedQueueAutoUnpause(itemId) } returns true

            val bridge =
                SyncPlayPlaybackBridge(
                    player = player,
                    syncPlayManager = syncPlayManager,
                    timeSync = timeSync,
                    scope = backgroundScope,
                    callbacks = callbacks,
                )
            bridge.start()
            runCurrent()

            playbackState = Player.STATE_READY
            bridge.onPlaybackStateChanged(Player.STATE_READY)
            runCurrent()

            // Still WAITING for group -> must not unpause prematurely.
            coVerify(exactly = 0) { syncPlayManager.requestUnpause() }

            syncPlayState.value =
                syncPlayState.value.copy(
                    activeGroup =
                        syncPlayState.value.activeGroup!!.copy(state = GroupStateType.PAUSED),
                )
            runCurrent()

            coVerify(exactly = 1) { syncPlayManager.requestUnpause() }
        }

    @Test
    fun `initial attach keeps shouldBePlaying false and sends Ready with isPlaying false until UNPAUSE`() =
        runTest {
            playbackState = Player.STATE_BUFFERING
            val bridge =
                SyncPlayPlaybackBridge(
                    player = player,
                    syncPlayManager = syncPlayManager,
                    timeSync = timeSync,
                    scope = backgroundScope,
                    callbacks = callbacks,
                )
            bridge.start()
            runCurrent()

            bridge.prepareForGroupItemAttach(itemId)
            assertFalse(bridge.shouldBePlaying())

            playbackState = Player.STATE_READY
            bridge.onPlaybackStateChanged(Player.STATE_READY)
            runCurrent()

            coVerify(exactly = 1) {
                syncPlayManager.requestReady(
                    positionMs = playerPositionMs,
                    isPlaying = false,
                    playlistItemId = playlistItemId,
                )
            }

            val serverNowMs = 1_700_000_000_000L + monoClockMs
            val unpauseCmd =
                mockk<SendCommand>(relaxed = true) {
                    every { groupId } returns this@SyncPlayPlaybackBridgeTest.groupId
                    every { playlistItemId } returns this@SyncPlayPlaybackBridgeTest.playlistItemId
                    every { command } returns SendCommandType.UNPAUSE
                    every { emittedAt } returns serverNowMs.toSdkDateTime()
                    every { `when` } returns (serverNowMs + 200L).toSdkDateTime()
                    every { positionTicks } returns 10_000L * 10_000L
                }
            commandsFlow.tryEmit(SyncPlayCommandEnvelope(unpauseCmd))
            runCurrent()

            monoClockMs += 250L
            advanceTimeBy(250L)
            runCurrent()

            assertTrue(playerPlaying)
            assertTrue(bridge.shouldBePlaying())
        }

    @Test
    fun `entering WAITING and buffering debounce pause player and send isPlaying false`() =
        runTest {
            playerPlaying = true
            val bridge =
                SyncPlayPlaybackBridge(
                    player = player,
                    syncPlayManager = syncPlayManager,
                    timeSync = timeSync,
                    scope = backgroundScope,
                    callbacks = callbacks,
                )
            bridge.start()
            runCurrent()

            syncPlayState.value =
                syncPlayState.value.copy(
                    activeGroup =
                        syncPlayState.value.activeGroup!!.copy(state = GroupStateType.WAITING),
                    waitingStateSeq = 1L,
                )
            runCurrent()

            assertFalse(playerPlaying)
            coVerify(atLeast = 1) {
                syncPlayManager.requestReady(
                    positionMs = playerPositionMs,
                    isPlaying = false,
                    playlistItemId = playlistItemId,
                )
            }

            syncPlayState.value =
                syncPlayState.value.copy(
                    activeGroup =
                        syncPlayState.value.activeGroup!!.copy(state = GroupStateType.PLAYING),
                )
            playerPlaying = true
            runCurrent()

            playbackState = Player.STATE_BUFFERING
            bridge.onPlaybackStateChanged(Player.STATE_BUFFERING)
            monoClockMs += 500L
            advanceTimeBy(500L)
            runCurrent()

            assertFalse(playerPlaying)
            assertFalse(bridge.shouldBePlaying())
            coVerify(exactly = 1) {
                syncPlayManager.requestBuffering(
                    positionMs = playerPositionMs,
                    isPlaying = false,
                    playlistItemId = playlistItemId,
                )
            }

            playbackState = Player.STATE_READY
            bridge.onPlaybackStateChanged(Player.STATE_READY)
            runCurrent()

            coVerify(exactly = 2) {
                syncPlayManager.requestReady(
                    positionMs = playerPositionMs,
                    isPlaying = false,
                    playlistItemId = playlistItemId,
                )
            }
        }

    @Test
    fun `pre-unpause tolerance skips seek when drift is below 250ms`() = runTest {
        playerPositionMs = 10_150L
        val bridge =
            SyncPlayPlaybackBridge(
                player = player,
                syncPlayManager = syncPlayManager,
                timeSync = timeSync,
                scope = backgroundScope,
                callbacks = callbacks,
            )
        bridge.start()
        runCurrent()

        val serverNowMs = 1_700_000_000_000L + monoClockMs
        val unpauseCmd =
            mockk<SendCommand>(relaxed = true) {
                every { groupId } returns this@SyncPlayPlaybackBridgeTest.groupId
                every { playlistItemId } returns this@SyncPlayPlaybackBridgeTest.playlistItemId
                every { command } returns SendCommandType.UNPAUSE
                every { emittedAt } returns serverNowMs.toSdkDateTime()
                every { `when` } returns (serverNowMs + 500L).toSdkDateTime()
                every { positionTicks } returns 10_000L * 10_000L
            }
        commandsFlow.tryEmit(SyncPlayCommandEnvelope(unpauseCmd))
        runCurrent()

        monoClockMs += 550L
        advanceTimeBy(550L)
        runCurrent()

        verify(exactly = 0) { player.seekTo(any<Long>()) }
        assertTrue(playerPlaying)
    }

    @Test
    fun `default 15ms SpeedToSync threshold converges below 5ms with fine speed adjustments`() =
        runTest {
            syncPlayState.value =
                syncPlayState.value.copy(
                    timingConfig = SyncPlayTimingConfig(),
                )
            val bridge =
                SyncPlayPlaybackBridge(
                    player = player,
                    syncPlayManager = syncPlayManager,
                    timeSync = timeSync,
                    scope = backgroundScope,
                    callbacks = callbacks,
                )
            bridge.start()
            runCurrent()

            val baseServerMs = 1_700_000_000_000L + monoClockMs
            playerPositionMs = 20_000L
            val queueUpdate =
                mockk<PlayQueueUpdate>(relaxed = true) {
                    every { playlist } returns
                        listOf(
                            SyncPlayQueueItem(itemId = itemId, playlistItemId = playlistItemId),
                        )
                    every { playingItemIndex } returns 0
                    every { startPositionTicks } returns 20_000L * 10_000L
                    every { lastUpdate } returns baseServerMs.toSdkDateTime()
                    every { isPlaying } returns true
                }
            queueUpdatesFlow.tryEmit(queueUpdate)
            runCurrent()

            // Wait past initial post-start window and drift behind by 20ms (> 15ms default).
            monoClockMs += 2_000L
            playerPositionMs = 21_980L
            advanceTimeBy(250L)
            runCurrent()

            assertTrue(bridge.isSyncSpeedOverrideActive)
            assertEquals(SyncPlayCorrectionMode.SPEED_TO_SYNC, telemetryCaptor.last().third)
            verify(atLeast = 1) { player.setPlaybackSpeed(match { it > 1.005f }) }

            // Converge down to 7ms (>= 4.5ms deadband exit): SpeedToSync stays active with gentle
            // speed.
            monoClockMs += 200L
            playerPositionMs = 22_193L
            advanceTimeBy(200L)
            runCurrent()

            assertTrue(bridge.isSyncSpeedOverrideActive)
            assertEquals(SyncPlayCorrectionMode.SPEED_TO_SYNC, telemetryCaptor.last().third)
            verify(atLeast = 1) { player.setPlaybackSpeed(match { it in 1.002f..1.008f }) }

            // Converge below 4.5ms (3ms): SpeedToSync exits back to 1.0f.
            monoClockMs += 200L
            playerPositionMs = 22_397L
            advanceTimeBy(200L)
            runCurrent()

            assertFalse(bridge.isSyncSpeedOverrideActive)
            assertEquals(SyncPlayCorrectionMode.NONE, telemetryCaptor.last().third)
            verify(atLeast = 1) { player.setPlaybackSpeed(1.0f) }
        }
}
