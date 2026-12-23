package dev.jdtech.jellyfin.player.core.domain

import dev.jdtech.jellyfin.core.presentation.downloader.DownloadQueue
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.repository.JellyfinRepository
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlin.uuid.Uuid
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackManagerTest {
    private val repository = mockk<JellyfinRepository>(relaxed = true)
    private val downloadQueue = mockk<DownloadQueue>(relaxed = true)
    private val playbackManager =
        PlaybackManager(
            repository = repository,
            downloadQueue = lazyOf(downloadQueue),
        )

    @Test
    fun `episode transition stops ep1 and starts and reports ep2`() = runTest {
        val ep1 = Uuid.random()
        val ep2 = Uuid.random()

        playbackManager.startSession(
            itemId = ep1,
            positionMs = 1_000L,
            playMethod = FindroidPlayMethod.DIRECT_PLAY,
            mediaSourceId = "src-1",
            playSessionId = "session-1",
        )
        assertTrue(playbackManager.isReporting)
        assertEquals(ep1, playbackManager.currentItemId)

        playbackManager.reportProgress(positionMs = 30_000L, isPaused = false)

        val stopped =
            playbackManager.stopSession(
                positionMs = 45_000L,
                durationMs = 100_000L,
                expectedItemId = ep1,
            )
        assertTrue(stopped)
        assertFalse(playbackManager.isReporting)
        assertNull(playbackManager.currentItemId)

        playbackManager.startSession(
            itemId = ep2,
            positionMs = 0L,
            playMethod = FindroidPlayMethod.TRANSCODE,
            mediaSourceId = "src-2",
            playSessionId = "session-2",
        )
        assertTrue(playbackManager.isReporting)
        assertEquals(ep2, playbackManager.currentItemId)

        playbackManager.reportProgress(positionMs = 20_000L, isPaused = false)
        assertTrue(
            playbackManager.stopSession(
                positionMs = 95_000L,
                durationMs = 100_000L,
                expectedItemId = ep2,
            ),
        )

        coVerifyOrder {
            repository.postPlaybackStart(
                itemId = ep1,
                positionTicks = 1_000L * 10_000L,
                playMethod = FindroidPlayMethod.DIRECT_PLAY,
                mediaSourceId = "src-1",
                playSessionId = "session-1",
            )
            repository.postPlaybackProgress(
                itemId = ep1,
                positionTicks = 30_000L * 10_000L,
                isPaused = false,
                playMethod = FindroidPlayMethod.DIRECT_PLAY,
                mediaSourceId = "src-1",
                playSessionId = "session-1",
            )
            repository.postPlaybackStop(
                itemId = ep1,
                positionTicks = 45_000L * 10_000L,
                playedPercentage = 45,
                mediaSourceId = "src-1",
                playSessionId = "session-1",
            )
            repository.postPlaybackStart(
                itemId = ep2,
                positionTicks = 0L,
                playMethod = FindroidPlayMethod.TRANSCODE,
                mediaSourceId = "src-2",
                playSessionId = "session-2",
            )
            repository.postPlaybackProgress(
                itemId = ep2,
                positionTicks = 20_000L * 10_000L,
                isPaused = false,
                playMethod = FindroidPlayMethod.TRANSCODE,
                mediaSourceId = "src-2",
                playSessionId = "session-2",
            )
            repository.postPlaybackStop(
                itemId = ep2,
                positionTicks = 95_000L * 10_000L,
                playedPercentage = 95,
                mediaSourceId = "src-2",
                playSessionId = "session-2",
            )
        }
    }

    @Test
    fun `startSession switching items uses previousPositionMs and skips fake stop without valid duration`() =
        runTest {
            val ep1 = Uuid.random()
            val ep2 = Uuid.random()
            val ep3 = Uuid.random()

            playbackManager.startSession(
                itemId = ep1,
                positionMs = 0L,
                mediaSourceId = "src-1",
                playSessionId = "sess-1",
            )

            // Valid previousDurationMs + previousPositionMs stops ep1 accurately without using
            // ep2's position
            playbackManager.startSession(
                itemId = ep2,
                positionMs = 60_000L,
                mediaSourceId = "src-2",
                playSessionId = "sess-2",
                previousDurationMs = 120_000L,
                previousPositionMs = 24_000L,
            )

            coVerify(exactly = 1) {
                repository.postPlaybackStop(
                    itemId = ep1,
                    positionTicks = 24_000L * 10_000L,
                    playedPercentage = 20,
                    mediaSourceId = "src-1",
                    playSessionId = "sess-1",
                )
            }

            // Omitting previousDurationMs must NOT invent a 1ms duration that marks ep2 100%
            // watched
            playbackManager.startSession(
                itemId = ep3,
                positionMs = 5_000L,
                mediaSourceId = "src-3",
                playSessionId = "sess-3",
            )

            coVerify(exactly = 0) {
                repository.postPlaybackStop(
                    itemId = ep2,
                    positionTicks = any(),
                    playedPercentage = any(),
                    mediaSourceId = any(),
                    playSessionId = any(),
                )
            }
            assertEquals(ep3, playbackManager.currentItemId)
        }

    @Test
    fun `startSession for same active item does not duplicate postPlaybackStart`() = runTest {
        val ep1 = Uuid.random()

        playbackManager.startSession(
            itemId = ep1,
            positionMs = 2_000L,
            mediaSourceId = "src-1",
            playSessionId = "sess-1",
        )
        playbackManager.startSession(
            itemId = ep1,
            positionMs = 2_500L,
            playMethod = FindroidPlayMethod.TRANSCODE,
            mediaSourceId = "src-1b",
            playSessionId = "sess-1b",
        )

        coVerify(exactly = 1) {
            repository.postPlaybackStart(
                itemId = ep1,
                positionTicks = any(),
                playMethod = any(),
                mediaSourceId = any(),
                playSessionId = any(),
            )
        }
        assertEquals("sess-1b", playbackManager.currentPlaySessionId)
        assertEquals(FindroidPlayMethod.TRANSCODE, playbackManager.currentPlayMethod)
    }

    @Test
    fun `reportProgress ignores mismatched expectedItemId`() = runTest {
        val ep1 = Uuid.random()
        val ep2 = Uuid.random()

        playbackManager.startSession(
            itemId = ep1,
            positionMs = 0L,
            mediaSourceId = "src-1",
            playSessionId = "sess-1",
        )

        playbackManager.reportProgress(
            positionMs = 50_000L,
            isPaused = false,
            expectedItemId = ep2,
        )

        coVerify(exactly = 0) {
            repository.postPlaybackProgress(
                itemId = any(),
                positionTicks = any(),
                isPaused = any(),
                playMethod = any(),
                mediaSourceId = any(),
                playSessionId = any(),
            )
        }
    }

    @Test
    fun `stopSession respects expectedItemId before clearing active session`() = runTest {
        val ep1 = Uuid.random()
        val ep2 = Uuid.random()

        playbackManager.startSession(
            itemId = ep1,
            positionMs = 0L,
            mediaSourceId = "src-1",
            playSessionId = "sess-1",
        )

        val wrongStop =
            playbackManager.stopSession(
                positionMs = 10_000L,
                durationMs = 100_000L,
                expectedItemId = ep2,
            )
        assertFalse(wrongStop)
        assertTrue(playbackManager.isReporting)
        assertEquals(ep1, playbackManager.currentItemId)

        val rightStop =
            playbackManager.stopSession(
                positionMs = 50_000L,
                durationMs = 100_000L,
                expectedItemId = ep1,
            )
        assertTrue(rightStop)
        assertFalse(playbackManager.isReporting)
        assertNull(playbackManager.currentItemId)
    }

    @Test
    fun `updateActiveSessionParameters ignores mismatched itemId and updates matching itemId`() =
        runTest {
            val ep1 = Uuid.random()
            val ep2 = Uuid.random()

            playbackManager.startSession(
                itemId = ep1,
                positionMs = 0L,
                playMethod = FindroidPlayMethod.DIRECT_PLAY,
                mediaSourceId = "src-1",
                playSessionId = "sess-1",
            )

            playbackManager.updateActiveSessionParameters(
                playSessionId = "sess-ep2",
                mediaSourceId = "src-ep2",
                playMethod = FindroidPlayMethod.TRANSCODE,
                itemId = ep2,
            )
            assertEquals("sess-1", playbackManager.currentPlaySessionId)
            assertEquals(FindroidPlayMethod.DIRECT_PLAY, playbackManager.currentPlayMethod)

            playbackManager.updateActiveSessionParameters(
                playSessionId = "sess-ep1-new",
                mediaSourceId = "src-ep1-new",
                playMethod = FindroidPlayMethod.DIRECT_STREAM,
                itemId = ep1,
            )
            assertEquals("sess-ep1-new", playbackManager.currentPlaySessionId)
            assertEquals(FindroidPlayMethod.DIRECT_STREAM, playbackManager.currentPlayMethod)
        }
}
