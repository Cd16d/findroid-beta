package dev.jdtech.jellyfin.desktop.syncplay

import dev.jdtech.jellyfin.desktop.remote.DesktopMpvRemoteVolumeController
import dev.jdtech.jellyfin.desktop.remote.DesktopRemotePlaybackTarget
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerController
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.core.syncplay.SYNCPLAY_TICKS_PER_MS
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCommandEnvelope
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayGroup
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeSync
import dev.jdtech.jellyfin.player.core.syncplay.toSdkDateTime
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.PlayQueueUpdate
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.SendCommand
import org.jellyfin.sdk.model.api.SendCommandType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopSyncPlayBridgeTest {
    private fun createControllerMock(
        initialState: PlayerState = PlayerState(status = PlaybackStatus.READY, positionMs = 5_000L),
    ): Pair<PlayerController, MutableStateFlow<PlayerState>> {
        val stateFlow = MutableStateFlow(initialState)
        val controller =
            mockk<PlayerController>(relaxed = true) {
                every { state } returns stateFlow
                every { setVolume(any()) } answers
                    {
                        val v = firstArg<Int>()
                        stateFlow.value = stateFlow.value.copy(volume = v)
                    }
            }
        return controller to stateFlow
    }

    @Test
    fun `inactive SyncPlay routes play pause and seek directly to controller`() = runTest {
        val (controller, _) = createControllerMock()
        val syncState = MutableStateFlow(SyncPlayState())
        val commands = MutableSharedFlow<SyncPlayCommandEnvelope>(extraBufferCapacity = 8)
        val queueUpdates = MutableSharedFlow<PlayQueueUpdate>(extraBufferCapacity = 8)
        val manager =
            mockk<SyncPlayManager>(relaxed = true) {
                every { state } returns syncState
                every { this@mockk.commands } returns commands
                every { this@mockk.queueUpdates } returns queueUpdates
            }
        val timeSync = mockk<SyncPlayTimeSync>(relaxed = true)

        val bridge =
            DesktopSyncPlayBridge(
                controller = controller,
                syncPlayManager = manager,
                timeSync = timeSync,
                scope = backgroundScope,
            )

        bridge.onUserPlay()
        bridge.onUserPause()
        bridge.onUserSeek(12_345L)
        runCurrent()

        verify { controller.play() }
        verify { controller.pause() }
        verify { controller.seekTo(12_345L) }
        coVerify(exactly = 0) { manager.requestUnpause() }
        coVerify(exactly = 0) { manager.requestPause() }
        coVerify(exactly = 0) { manager.requestSeek(any()) }
    }

    @Test
    fun `active SyncPlay dispatches server-authoritative intents without mutating controller`() =
        runTest {
            val (controller, _) = createControllerMock()
            val groupId = Uuid.random()
            val syncState =
                MutableStateFlow(
                    SyncPlayState(
                        activeGroup =
                            SyncPlayGroup(
                                groupId = groupId,
                                groupName = "Movie Night",
                                state = GroupStateType.PLAYING,
                                participants = listOf("David"),
                            ),
                    ),
                )
            val commands = MutableSharedFlow<SyncPlayCommandEnvelope>(extraBufferCapacity = 8)
            val queueUpdates = MutableSharedFlow<PlayQueueUpdate>(extraBufferCapacity = 8)
            val manager =
                mockk<SyncPlayManager>(relaxed = true) {
                    every { state } returns syncState
                    every { this@mockk.commands } returns commands
                    every { this@mockk.queueUpdates } returns queueUpdates
                }
            val timeSync = mockk<SyncPlayTimeSync>(relaxed = true)

            val bridge =
                DesktopSyncPlayBridge(
                    controller = controller,
                    syncPlayManager = manager,
                    timeSync = timeSync,
                    scope = backgroundScope,
                )

            bridge.onUserPlay()
            bridge.onUserPause()
            bridge.onUserSeek(30_000L)
            runCurrent()

            verify(exactly = 0) { controller.play() }
            verify(exactly = 0) { controller.pause() }
            verify(exactly = 0) { controller.seekTo(any()) }
            coVerify { manager.requestUnpause() }
            coVerify { manager.requestPause() }
            coVerify { manager.requestSeek(30_000L) }
        }

    @Test
    fun `inbound SendCommand UNPAUSE PAUSE and SEEK execute on controller`() = runTest {
        val (controller, _) =
            createControllerMock(PlayerState(status = PlaybackStatus.READY, positionMs = 0L))
        val groupId = Uuid.random()
        val playlistItemId = Uuid.random()
        val nowMs = 1_700_000_000_000L
        val syncState =
            MutableStateFlow(
                SyncPlayState(
                    activeGroup =
                        SyncPlayGroup(
                            groupId = groupId,
                            groupName = "Movie Night",
                            state = GroupStateType.PLAYING,
                            participants = listOf("David"),
                        ),
                ),
            )
        val commands = MutableSharedFlow<SyncPlayCommandEnvelope>(extraBufferCapacity = 8)
        val queueUpdates = MutableSharedFlow<PlayQueueUpdate>(extraBufferCapacity = 8)
        val manager =
            mockk<SyncPlayManager>(relaxed = true) {
                every { state } returns syncState
                every { this@mockk.commands } returns commands
                every { this@mockk.queueUpdates } returns queueUpdates
                every { consumePendingPlayQueueUpdate() } returns null
            }
        val timeSync =
            mockk<SyncPlayTimeSync>(relaxed = true) {
                every { nowPlaybackServerUtcMs() } returns nowMs
                every { nowPlaybackServerUtcMsDouble() } returns nowMs.toDouble()
            }

        val bridge =
            DesktopSyncPlayBridge(
                controller = controller,
                syncPlayManager = manager,
                timeSync = timeSync,
                scope = backgroundScope,
            )
        bridge.attach()
        runCurrent()

        commands.emit(
            SyncPlayCommandEnvelope(
                SendCommand(
                    groupId = groupId.toJavaUuid(),
                    playlistItemId = playlistItemId.toJavaUuid(),
                    `when` = nowMs.toSdkDateTime(),
                    positionTicks = 15_000L * SYNCPLAY_TICKS_PER_MS,
                    command = SendCommandType.UNPAUSE,
                    emittedAt = nowMs.toSdkDateTime(),
                ),
            ),
        )
        runCurrent()
        verify { controller.seekTo(15_000L) }
        verify { controller.play() }

        commands.emit(
            SyncPlayCommandEnvelope(
                SendCommand(
                    groupId = groupId.toJavaUuid(),
                    playlistItemId = playlistItemId.toJavaUuid(),
                    `when` = nowMs.toSdkDateTime(),
                    positionTicks = 20_000L * SYNCPLAY_TICKS_PER_MS,
                    command = SendCommandType.PAUSE,
                    emittedAt = nowMs.toSdkDateTime(),
                ),
            ),
        )
        runCurrent()
        verify { controller.pause() }
        verify { controller.seekTo(20_000L) }

        syncState.value =
            syncState.value.copy(
                activeGroup = syncState.value.activeGroup!!.copy(state = GroupStateType.PAUSED),
            )
        commands.emit(
            SyncPlayCommandEnvelope(
                SendCommand(
                    groupId = groupId.toJavaUuid(),
                    playlistItemId = playlistItemId.toJavaUuid(),
                    `when` = nowMs.toSdkDateTime(),
                    positionTicks = 45_000L * SYNCPLAY_TICKS_PER_MS,
                    command = SendCommandType.SEEK,
                    emittedAt = nowMs.toSdkDateTime(),
                ),
            ),
        )
        runCurrent()
        verify { controller.seekTo(45_000L) }

        bridge.detach()
    }

    @Test
    fun `remote volume controller and playback target forward commands properly`() {
        val (controller, stateFlow) = createControllerMock(PlayerState(volume = 50))
        val volumeController = DesktopMpvRemoteVolumeController(controller)

        assertTrue(volumeController.volumeUp())
        assertEquals(55, stateFlow.value.volume)
        assertTrue(volumeController.volumeDown())
        assertEquals(50, stateFlow.value.volume)
        assertTrue(volumeController.setVolumePercent(80))
        assertEquals(80, stateFlow.value.volume)
        assertTrue(volumeController.mute())
        assertTrue(volumeController.unmute())
        assertTrue(volumeController.toggleMute())
        verify { controller.setMuted(true) }
        verify { controller.setMuted(false) }
        verify { controller.toggleMute() }

        val playedItems = mutableListOf<Pair<Uuid, Long?>>()
        var lastSeek: Long? = null
        var lastSeekBy: Long? = null
        var stopped = false
        val target =
            DesktopRemotePlaybackTarget(
                playerController = controller,
                onPlayItem = { id, pos, _, _ -> playedItems.add(id to pos) },
                onPlay = {},
                onPause = {},
                onTogglePlayPause = {},
                onStop = { stopped = true },
                onSeekTo = { lastSeek = it },
                onSeekBy = { lastSeekBy = it },
                onNextTrack = {},
                onPreviousTrack = {},
                seekBackMs = { 10_000L },
                seekForwardMs = { 15_000L },
            )

        val itemId = Uuid.random()
        target.onRemotePlay(listOf(itemId), 0, 2_500L, PlayCommand.PLAY_NOW, null, 1, 2)
        assertEquals(listOf(itemId to 2_500L), playedItems)

        target.onRemotePlaystate(PlaystateCommand.SEEK, 12_000L)
        assertEquals(12_000L, lastSeek)

        target.onRemotePlaystate(PlaystateCommand.FAST_FORWARD, null)
        assertEquals(15_000L, lastSeekBy)

        target.onRemotePlaystate(PlaystateCommand.REWIND, null)
        assertEquals(-10_000L, lastSeekBy)

        target.onRemotePlaystate(PlaystateCommand.STOP, null)
        assertTrue(stopped)

        target.onRemoteAudioTrackSelected(3)
        target.onRemoteSubtitleTrackSelected(-1)
        verify { controller.selectAudioTrack(3) }
        verify { controller.selectSubtitleTrack(null) }
    }
}
