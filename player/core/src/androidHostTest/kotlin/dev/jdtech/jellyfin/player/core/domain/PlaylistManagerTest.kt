package dev.jdtech.jellyfin.player.core.domain

import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.repository.JellyfinRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlin.uuid.Uuid
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistManagerTest {
    private val seriesId = Uuid.random()

    private fun createSource(itemId: Uuid): FindroidSource =
        FindroidSource(
            id = "source_$itemId",
            name = "source",
            type = FindroidSourceType.REMOTE,
            path = "https://example.com/$itemId.mkv",
            size = 1024L,
            mediaStreams = emptyList(),
            supportsDirectPlay = true,
            supportsDirectStream = true,
            supportsTranscoding = false,
            container = "mkv",
        )

    private fun createSeason(indexNumber: Int, id: Uuid = Uuid.random()): FindroidSeason =
        FindroidSeason(
            id = id,
            name = if (indexNumber == 0) "Specials" else "Season $indexNumber",
            seriesId = seriesId,
            seriesName = "Test Show",
            originalTitle = null,
            overview = "",
            sources = emptyList(),
            indexNumber = indexNumber,
            episodes = emptyList(),
            played = false,
            favorite = false,
            canPlay = true,
            canDownload = false,
            unplayedItemCount = null,
            images = FindroidImages(),
        )

    private fun createEpisode(
        seasonId: Uuid,
        seasonIndex: Int,
        episodeIndex: Int,
        missing: Boolean = false,
        id: Uuid = Uuid.random(),
    ): FindroidEpisode =
        FindroidEpisode(
            id = id,
            name = "Episode $episodeIndex",
            originalTitle = null,
            overview = "",
            indexNumber = episodeIndex,
            indexNumberEnd = null,
            parentIndexNumber = seasonIndex,
            sources = emptyList(),
            played = false,
            favorite = false,
            canPlay = !missing,
            canDownload = false,
            runtimeTicks = 1_000_000L,
            playbackPositionTicks = 0L,
            premiereDate = null,
            seriesId = seriesId,
            seriesName = "Test Show",
            seasonId = seasonId,
            seasonName = if (seasonIndex == 0) "Specials" else "Season $seasonIndex",
            communityRating = null,
            people = emptyList(),
            missing = missing,
            images = FindroidImages(),
            chapters = emptyList(),
            trickplayInfo = null,
        )

    private fun mockEpisodeRepository(
        seasons: List<FindroidSeason>,
        episodesBySeason: Map<Uuid, List<FindroidEpisode>>,
    ): JellyfinRepository {
        val repository = mockk<JellyfinRepository>(relaxed = true)
        coEvery { repository.getBaseUrl() } returns "https://example.com"
        coEvery { repository.getSeasons(seriesId, any()) } returns seasons
        episodesBySeason.values.flatten().forEach { ep ->
            coEvery { repository.getEpisode(ep.id) } returns ep
            coEvery {
                repository.getMediaSources(
                    itemId = ep.id,
                    includePath = any(),
                    maxStreamingBitrate = any(),
                    audioStreamIndex = any(),
                    subtitleStreamIndex = any(),
                    mediaSourceId = any(),
                    deviceProfile = any(),
                    enableDirectPlay = any(),
                )
            } returns listOf(createSource(ep.id))
        }
        episodesBySeason.forEach { (seasonId, eps) ->
            coEvery {
                repository.getEpisodes(seriesId, seasonId, any(), any(), any(), any())
            } returns eps
        }
        return repository
    }

    @Test
    fun `last episode of final season has no next item`() = runTest {
        val season1 = createSeason(1)
        val ep1 = createEpisode(season1.id, 1, 1)
        val ep2 = createEpisode(season1.id, 1, 2)
        val repository =
            mockEpisodeRepository(
                seasons = listOf(season1),
                episodesBySeason = mapOf(season1.id to listOf(ep1, ep2)),
            )
        val manager = PlaylistManager(repository)

        val initial = manager.getInitialItem(ep2.id, FindroidItemKind.EPISODE)
        manager.cacheSeasons(listOf(season1))
        assertNotNull(initial)
        assertFalse(manager.hasNextInPlaylist(ep2.id))
        assertNull(manager.getNextPlayerItem())
    }

    @Test
    fun `last episode of season 0 specials does not jump to season 1`() = runTest {
        val specials = createSeason(0)
        val season1 = createSeason(1)
        val specialEp = createEpisode(specials.id, 0, 1)
        val s1Ep1 = createEpisode(season1.id, 1, 1)
        val repository =
            mockEpisodeRepository(
                seasons = listOf(specials, season1),
                episodesBySeason =
                    mapOf(
                        specials.id to listOf(specialEp),
                        season1.id to listOf(s1Ep1),
                    ),
            )
        val manager = PlaylistManager(repository)

        manager.getInitialItem(specialEp.id, FindroidItemKind.EPISODE)
        manager.cacheSeasons(listOf(specials, season1))
        assertFalse(manager.hasNextInPlaylist(specialEp.id))
        assertNull(manager.getNextPlayerItem())
    }

    @Test
    fun `last episode of season 1 marks empty season 2 exhausted and disables next`() = runTest {
        val season1 = createSeason(1)
        val season2 = createSeason(2)
        val s1Ep1 = createEpisode(season1.id, 1, 1)
        val s2Missing = createEpisode(season2.id, 2, 1, missing = true)
        val repository =
            mockEpisodeRepository(
                seasons = listOf(season1, season2),
                episodesBySeason =
                    mapOf(
                        season1.id to listOf(s1Ep1),
                        season2.id to listOf(s2Missing),
                    ),
            )
        val manager = PlaylistManager(repository)

        manager.getInitialItem(s1Ep1.id, FindroidItemKind.EPISODE)
        manager.cacheSeasons(listOf(season1, season2))
        assertNull(manager.getNextPlayerItem())
        assertFalse(manager.hasNextInPlaylist(s1Ep1.id))
    }

    @Test
    fun `last episode of season 1 advances to season 2 episode 1 when playable`() = runTest {
        val season1 = createSeason(1)
        val season2 = createSeason(2)
        val s1Ep1 = createEpisode(season1.id, 1, 1)
        val s2Ep1 = createEpisode(season2.id, 2, 1)
        val repository =
            mockEpisodeRepository(
                seasons = listOf(season1, season2),
                episodesBySeason =
                    mapOf(
                        season1.id to listOf(s1Ep1),
                        season2.id to listOf(s2Ep1),
                    ),
            )
        val manager = PlaylistManager(repository)

        manager.getInitialItem(s1Ep1.id, FindroidItemKind.EPISODE)
        manager.cacheSeasons(listOf(season1, season2))
        assertTrue(manager.hasNextInPlaylist(s1Ep1.id))
        val next = manager.getNextPlayerItem()
        assertNotNull(next)
        assertEquals(s2Ep1.id, next?.itemId)
    }
}
