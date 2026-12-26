package dev.jdtech.jellyfin.player.core.syncplay

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.repository.JellyfinRepository
import io.mockk.every
import io.mockk.mockk
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.PlayQueueUpdate
import org.jellyfin.sdk.model.api.PlayQueueUpdateReason
import org.jellyfin.sdk.model.api.SendCommand
import org.jellyfin.sdk.model.api.SendCommandType
import org.jellyfin.sdk.model.api.SyncPlayQueueItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncPlayQueueManagerTest {
    private fun createQueueManager(scope: kotlinx.coroutines.CoroutineScope): SyncPlayQueueManager {
        val jellyfinApi = mockk<JellyfinApi>(relaxed = true)
        val repository = mockk<JellyfinRepository>(relaxed = true)
        return SyncPlayQueueManager(
            jellyfinApi = jellyfinApi,
            repository = repository,
            appScope = scope,
        )
    }

    @Test
    fun `toActiveQueueAnchor and parsePlayQueueUpdate extract queue entries and start ticks`() =
        runTest {
            val queueManager = createQueueManager(backgroundScope)
            val itemId1 = Uuid.random()
            val playlistId1 = Uuid.random()
            val itemId2 = Uuid.random()
            val playlistId2 = Uuid.random()
            val lastUpdateEpochMs = 1_700_000_000_000L

            val update =
                mockk<PlayQueueUpdate>(relaxed = true) {
                    every { playlist } returns
                        listOf(
                            SyncPlayQueueItem(
                                itemId = itemId1.toJavaUuid(),
                                playlistItemId = playlistId1.toJavaUuid(),
                            ),
                            SyncPlayQueueItem(
                                itemId = itemId2.toJavaUuid(),
                                playlistItemId = playlistId2.toJavaUuid(),
                            ),
                        )
                    every { playingItemIndex } returns 1
                    every { startPositionTicks } returns 42_500L * 10_000L
                    every { lastUpdate } returns lastUpdateEpochMs.toSdkDateTime()
                    every { isPlaying } returns true
                    every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
                }

            val anchor = update.toActiveQueueAnchor()
            assertNotNull(anchor)
            assertEquals(itemId2, anchor!!.itemId)
            assertEquals(playlistId2, anchor.playlistItemId)
            assertEquals(42_500L, anchor.startPositionMs)
            assertEquals(lastUpdateEpochMs, anchor.serverUtcMs)
            assertTrue(anchor.isPlaying)

            val parsed = queueManager.parsePlayQueueUpdate(update, existingMedia = null)
            assertEquals(2, parsed.entries.size)
            assertEquals(itemId2, parsed.activeMedia?.itemId)
            assertEquals(42_500L, parsed.activeMedia?.groupPositionMs)
            assertTrue(parsed.activeMedia?.isGroupPlaying == true)
        }

    @Test
    fun `applyCommandToActiveMedia updates playback state and clears on STOP`() = runTest {
        val queueManager = createQueueManager(backgroundScope)
        val itemId = Uuid.random()
        val playlistId = Uuid.random()
        val nowMs = 1_700_000_100_000L
        val initialMedia =
            SyncPlayActiveGroupMedia(
                itemId = itemId,
                playlistItemId = playlistId,
                isGroupPlaying = false,
                groupPositionMs = 10_000L,
                anchorServerUtcMs = nowMs - 5_000L,
            )

        val unpauseCmd =
            mockk<SendCommand>(relaxed = true) {
                every { command } returns SendCommandType.UNPAUSE
                every { playlistItemId } returns playlistId.toJavaUuid()
                every { `when` } returns nowMs.toSdkDateTime()
                every { positionTicks } returns 25_000L * 10_000L
            }
        val playing =
            queueManager.applyCommandToActiveMedia(
                command = unpauseCmd,
                currentMedia = initialMedia,
                nowServerMs = nowMs,
            )
        assertNotNull(playing)
        assertTrue(playing!!.isGroupPlaying)
        assertEquals(25_000L, playing.groupPositionMs)

        val stopCmd =
            mockk<SendCommand>(relaxed = true) {
                every { command } returns SendCommandType.STOP
                every { playlistItemId } returns playlistId.toJavaUuid()
                every { `when` } returns (nowMs + 1_000L).toSdkDateTime()
            }
        val stopped =
            queueManager.applyCommandToActiveMedia(
                command = stopCmd,
                currentMedia = playing,
                nowServerMs = nowMs + 1_000L,
            )
        assertNull(stopped)
    }

    @Test
    fun `applyGroupStateToActiveMedia keeps group playing only when state is PLAYING`() = runTest {
        val queueManager = createQueueManager(backgroundScope)
        val media =
            SyncPlayActiveGroupMedia(
                itemId = Uuid.random(),
                playlistItemId = Uuid.random(),
                groupPositionMs = 10_000L,
                anchorServerUtcMs = 1_000L,
                isGroupPlaying = true,
            )

        val waiting =
            queueManager.applyGroupStateToActiveMedia(
                groupState = GroupStateType.WAITING,
                currentMedia = media,
                nowServerMs = 3_000L,
            )
        assertFalse(waiting!!.isGroupPlaying)
        assertEquals(12_000L, waiting.groupPositionMs)
        assertEquals(3_000L, waiting.anchorServerUtcMs)
        assertEquals(12_000L, waiting.computeLivePositionMs(nowServerUtcMs = 8_000L))

        val paused =
            queueManager.applyGroupStateToActiveMedia(
                groupState = GroupStateType.PAUSED,
                currentMedia = media,
                nowServerMs = 1_500L,
            )
        assertFalse(paused!!.isGroupPlaying)
        assertEquals(10_500L, paused.groupPositionMs)

        val playing =
            queueManager.applyGroupStateToActiveMedia(
                groupState = GroupStateType.PLAYING,
                currentMedia = paused,
                nowServerMs = 2_000L,
            )
        assertTrue(playing!!.isGroupPlaying)
    }

    @Test
    fun `groupSyncPlayParticipants deduplicates case-insensitively and counts devices`() {
        val grouped =
            groupSyncPlayParticipants(
                rawParticipants = listOf("Alice", "alice", "David", "Bob"),
                currentUsername = "david",
                avatarUrlProvider = { name -> "https://example.invalid/$name" },
            )

        assertEquals(3, grouped.size)
        assertEquals("Alice", grouped[0].username)
        assertEquals(2, grouped[0].sessionCount)
        assertFalse(grouped[0].isCurrentUser)
        assertEquals("https://example.invalid/Alice", grouped[0].avatarUrl)

        assertEquals("David", grouped[1].username)
        assertTrue(grouped[1].isCurrentUser)
        assertEquals(1, grouped[1].sessionCount)

        assertEquals("Bob", grouped[2].username)
    }

    @Test
    fun `reconcileSyncPlayParticipants preserves multi-session counts for deduplicated snapshots`() {
        val reconciled =
            reconcileSyncPlayParticipants(
                currentParticipants = listOf("David", "David", "Alice"),
                snapshotParticipants = listOf("Alice", "David", "Charlie"),
            )
        assertEquals(listOf("Alice", "David", "David", "Charlie"), reconciled)

        val nonDeduplicated =
            reconcileSyncPlayParticipants(
                currentParticipants = listOf("David", "David", "Alice"),
                snapshotParticipants = listOf("Alice", "Alice", "David"),
            )
        assertEquals(listOf("Alice", "Alice", "David"), nonDeduplicated)
    }

    @Test
    fun `SyncPlayState totalSessionCount sums sessionCount across participants`() {
        val state =
            SyncPlayState(
                activeGroup =
                    SyncPlayGroup(
                        groupId = Uuid.random(),
                        groupName = "Room",
                        state = GroupStateType.PLAYING,
                        participants = listOf("David", "David", "Alice"),
                    ),
                participants =
                    listOf(
                        SyncPlayParticipant(username = "David", sessionCount = 2),
                        SyncPlayParticipant(username = "Alice", sessionCount = 1),
                    ),
            )
        assertEquals(3, state.totalSessionCount)
    }
}
