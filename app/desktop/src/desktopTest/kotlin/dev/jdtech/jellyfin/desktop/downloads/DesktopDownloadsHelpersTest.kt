package dev.jdtech.jellyfin.desktop.downloads

import dev.jdtech.jellyfin.desktop.screens.groupDownloadedItems
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidMovie
import kotlin.uuid.Uuid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopDownloadsHelpersTest {
    private fun makeEpisode(
        id: Uuid = Uuid.random(),
        seriesId: Uuid,
        seriesName: String,
        seasonId: Uuid,
        seasonNumber: Int,
        indexNumber: Int,
        played: Boolean = false,
        missing: Boolean = false,
        canPlay: Boolean = true,
    ): FindroidEpisode =
        FindroidEpisode(
            id = id,
            name = "Episode $indexNumber",
            originalTitle = null,
            overview = "",
            indexNumber = indexNumber,
            indexNumberEnd = null,
            parentIndexNumber = seasonNumber,
            sources = emptyList(),
            played = played,
            favorite = false,
            canPlay = canPlay,
            canDownload = true,
            runtimeTicks = 0L,
            playbackPositionTicks = 0L,
            premiereDate = null,
            seriesId = seriesId,
            seriesName = seriesName,
            seasonId = seasonId,
            seasonName = "Season $seasonNumber",
            communityRating = null,
            people = emptyList(),
            missing = missing,
            images = FindroidImages(),
            chapters = emptyList(),
            trickplayInfo = null,
        )

    @Test
    fun `groupDownloadedItems separates movies and sorts show seasons and episodes`() {
        val showId = Uuid.random()
        val s1Id = Uuid.random()
        val s2Id = Uuid.random()
        val movie =
            FindroidMovie(
                id = Uuid.random(),
                name = "Arrival",
                originalTitle = null,
                overview = "",
                sources = emptyList(),
                played = false,
                favorite = false,
                canPlay = true,
                canDownload = true,
                runtimeTicks = 0L,
                playbackPositionTicks = 0L,
                premiereDate = null,
                people = emptyList(),
                genres = emptyList(),
                communityRating = null,
                officialRating = null,
                status = "",
                productionYear = 2016,
                endDate = null,
                trailer = null,
                images = FindroidImages(),
                chapters = emptyList(),
                trickplayInfo = null,
            )
        val ep2s1 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Dark",
                seasonId = s1Id,
                seasonNumber = 1,
                indexNumber = 2,
            )
        val ep1s2 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Dark",
                seasonId = s2Id,
                seasonNumber = 2,
                indexNumber = 1,
            )
        val ep1s1 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Dark",
                seasonId = s1Id,
                seasonNumber = 1,
                indexNumber = 1,
            )

        val grouped = groupDownloadedItems(listOf(ep2s1, movie, ep1s2, ep1s1))

        assertEquals(1, grouped.movies.size)
        assertEquals("Arrival", grouped.movies.first().name)
        assertEquals(1, grouped.shows.size)
        val show = grouped.shows.first()
        assertEquals("Dark", show.seriesName)
        assertEquals(3, show.episodeCount)
        assertEquals(listOf(1, 2), show.seasons.map { it.seasonNumber })
        assertEquals(listOf(1, 2), show.seasons.first().episodes.map { it.indexNumber })
        assertTrue(grouped.other.isEmpty())
    }

    @Test
    fun `selectSmartDownloadCandidates skips played missing and already downloaded episodes`() {
        val showId = Uuid.random()
        val seasonId = Uuid.random()
        val ep1 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Show",
                seasonId = seasonId,
                seasonNumber = 1,
                indexNumber = 1,
                played = true,
            )
        val ep2 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Show",
                seasonId = seasonId,
                seasonNumber = 1,
                indexNumber = 2,
                played = true,
            )
        val ep3 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Show",
                seasonId = seasonId,
                seasonNumber = 1,
                indexNumber = 3,
                missing = true,
            )
        val ep4 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Show",
                seasonId = seasonId,
                seasonNumber = 1,
                indexNumber = 4,
            )
        val ep5 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Show",
                seasonId = seasonId,
                seasonNumber = 1,
                indexNumber = 5,
            )
        val ep6 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Show",
                seasonId = seasonId,
                seasonNumber = 1,
                indexNumber = 6,
            )
        val ep7 =
            makeEpisode(
                seriesId = showId,
                seriesName = "Show",
                seasonId = seasonId,
                seasonNumber = 1,
                indexNumber = 7,
            )

        val selected =
            selectSmartDownloadCandidates(
                seasonEpisodes = listOf(ep7, ep1, ep3, ep5, ep2, ep4, ep6),
                finishedEpisodeId = ep1.id,
                downloadedIds = setOf(ep4.id),
                count = 2,
            )

        assertEquals(listOf(ep5.id, ep6.id), selected.map { it.id })
    }

    @Test
    fun `isWithinSmartDownloadStorageLimit enforces limit when positive`() {
        val oneGb = 1024L * 1024L * 1024L
        assertTrue(isWithinSmartDownloadStorageLimit(usedBytes = 100L * oneGb, limitGb = 0))
        assertTrue(isWithinSmartDownloadStorageLimit(usedBytes = oneGb - 1L, limitGb = 1))
        assertFalse(isWithinSmartDownloadStorageLimit(usedBytes = oneGb, limitGb = 1))
        assertFalse(isWithinSmartDownloadStorageLimit(usedBytes = 2L * oneGb, limitGb = 1))
    }
}
