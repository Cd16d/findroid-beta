package dev.jdtech.jellyfin.desktop.screens

import dev.jdtech.jellyfin.desktop.player.DesktopVideoQualityOption
import dev.jdtech.jellyfin.desktop.player.resolvePlaybackRequest
import dev.jdtech.jellyfin.models.AudioChannel
import dev.jdtech.jellyfin.models.AudioCodec
import dev.jdtech.jellyfin.models.DisplayProfile
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.models.Resolution
import dev.jdtech.jellyfin.models.VideoCodec
import dev.jdtech.jellyfin.models.VideoMetadata
import dev.jdtech.jellyfin.repository.JellyfinRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlin.uuid.Uuid
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopBrowseDetailHelpersTest {
    @Test
    fun `extractMetadataBadges emits UHD Vision HEVC TrueHD Atmos badges`() {
        val meta =
            VideoMetadata(
                size = 20_000_000_000L,
                videoTracks = listOf("HEVC"),
                audioTracks = listOf("TrueHD 7.1 Atmos"),
                subtitleTracks = emptyList(),
                resolution = listOf(Resolution.UHD),
                videoCodecs = listOf(VideoCodec.HEVC),
                displayProfiles = listOf(DisplayProfile.DOLBY_VISION),
                audioChannels = listOf(AudioChannel.CH_7_1),
                audioCodecs = listOf(AudioCodec.TRUEHD),
                isAtmos = listOf(true),
            )
        assertEquals(
            listOf("4K", "Vision", "HEVC", "TrueHD 7.1", "Atmos"),
            extractMetadataBadges(meta),
        )
    }

    @Test
    fun `extractMetadataBadges omits SDR and Atmos when absent`() {
        val meta =
            VideoMetadata(
                size = 1_000_000_000L,
                videoTracks = listOf("H.264"),
                audioTracks = listOf("AAC 2.0"),
                subtitleTracks = emptyList(),
                resolution = listOf(Resolution.HD),
                videoCodecs = listOf(VideoCodec.H264),
                displayProfiles = listOf(DisplayProfile.SDR),
                audioChannels = listOf(AudioChannel.CH_2_0),
                audioCodecs = listOf(AudioCodec.AAC),
                isAtmos = listOf(false),
            )
        assertEquals(listOf("HD", "H.264", "AAC 2.0"), extractMetadataBadges(meta))
    }

    @Test
    fun `shouldHideEpisodeSpoiler only hides unwatched episodes when enabled`() {
        assertTrue(shouldHideEpisodeSpoiler(hideEpisodeSpoilers = true, played = false))
        assertFalse(shouldHideEpisodeSpoiler(hideEpisodeSpoilers = true, played = true))
        assertFalse(shouldHideEpisodeSpoiler(hideEpisodeSpoilers = false, played = false))
        assertFalse(shouldHideEpisodeSpoiler(hideEpisodeSpoilers = false, played = true))
    }

    @Test
    fun `resolvePlaybackRequest honors mediaSourceIdOverride`() = runTest {
        val itemId = Uuid.random()
        val movie =
            FindroidMovie(
                id = itemId,
                name = "Test Movie",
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
                productionYear = 2024,
                endDate = null,
                trailer = null,
                images = FindroidImages(),
                chapters = emptyList(),
                trickplayInfo = null,
            )
        val source1 =
            FindroidSource(
                id = "src-1080p",
                name = "1080p",
                type = FindroidSourceType.REMOTE,
                path = "https://example.invalid/1080p.mkv",
                size = 100L,
                mediaStreams = emptyList(),
            )
        val source2 =
            FindroidSource(
                id = "src-4k",
                name = "4K Remux",
                type = FindroidSourceType.REMOTE,
                path = "https://example.invalid/4k.mkv",
                size = 200L,
                mediaStreams = emptyList(),
            )
        val repo =
            mockk<JellyfinRepository>(relaxed = true) {
                coEvery { getMediaSources(itemId, includePath = true) } returns
                    listOf(source1, source2)
                coEvery { getStreamUrl(itemId, "src-4k") } returns
                    "https://example.invalid/stream/4k"
                coEvery { getSegments(itemId) } returns emptyList()
            }

        val req =
            resolvePlaybackRequest(
                repository = repo,
                item = movie,
                quality = DesktopVideoQualityOption.ORIGINAL,
                maxBitrateKbps = 0,
                preferredAudioLang = null,
                preferredSubtitleLang = null,
                startPositionMs = 0L,
                backdropUrl = null,
                chapterFallbackFormatter = { "Chapter $it" },
                mediaSourceIdOverride = "src-4k",
            )

        assertNotNull(req)
        assertEquals("src-4k", req!!.mediaSourceId)
        assertEquals("https://example.invalid/stream/4k", req.streamUrl)
    }
}
