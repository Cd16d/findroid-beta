package dev.jdtech.jellyfin.desktop.player

import dev.jdtech.jellyfin.models.FindroidChapter
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidMediaStream
import dev.jdtech.jellyfin.models.FindroidMediaStreamType
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidSegment
import dev.jdtech.jellyfin.models.FindroidSegmentType
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.models.FindroidTrickplayInfo
import dev.jdtech.jellyfin.repository.JellyfinRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopPlaybackHelperTest {
    @Test
    fun `DesktopVideoQualityOption parses keys and filters tiers by source height and bitrate`() {
        assertEquals(DesktopVideoQualityOption.ORIGINAL, DesktopVideoQualityOption.fromKey(null))
        assertEquals(DesktopVideoQualityOption.Q_720P, DesktopVideoQualityOption.fromKey("720p"))
        assertEquals(
            DesktopVideoQualityOption.ORIGINAL,
            DesktopVideoQualityOption.fromKey("unknown"),
        )

        val for1080p = DesktopVideoQualityOption.availableOptions(1080, 120_000).map { it.key }
        assertEquals(listOf("original", "auto", "1080p", "720p", "480p", "360p"), for1080p)

        val for720pCapped = DesktopVideoQualityOption.availableOptions(720, 4_000).map { it.key }
        assertEquals(listOf("original", "auto", "480p", "360p"), for720pCapped)
    }

    @Test
    fun `DesktopVideoQualityOption handles resolution tiers, fixed keys, and bitrate formatting`() {
        val tiers4k =
            DesktopVideoQualityOption.getAvailableResolutions(
                sourceWidth = 3840,
                sourceHeight = 2160,
                maxBitrateKbps = 0,
            )
        assertEquals(listOf("4K", "1080p", "720p", "360p", "240p"), tiers4k.map { it.name })

        val tiers1080pCapped =
            DesktopVideoQualityOption.getAvailableResolutions(
                sourceWidth = 1920,
                sourceHeight = 1080,
                maxBitrateKbps = 10_000,
            )
        assertEquals(listOf("1080p", "720p", "360p", "240p"), tiers1080pCapped.map { it.name })
        val tier1080p = tiers1080pCapped.first { it.name == "1080p" }
        assertTrue(tier1080p.bitratesBps.all { it <= 10_000_000 })

        val fixed = DesktopVideoQualityOption.fromKey("1080p_10000000")
        assertTrue(fixed.isFixed)
        assertEquals("1080p", fixed.resolutionName)
        assertEquals(10_000_000, fixed.maxBitrateBps)
        assertEquals(1920, fixed.maxWidth)
        assertEquals(1080, fixed.maxHeight)
        assertEquals("1080p • 10 Mbps", fixed.displayLabel)

        val created = DesktopVideoQualityOption.createFixedOption("720p", 1_500_000)
        assertEquals("720p_1500000", created.key)
        assertEquals("720p • 1.5 Mbps", created.displayLabel)

        assertEquals("10 Mbps", DesktopVideoQualityOption.formatBitrate(10_000_000))
        assertEquals("1.5 Mbps", DesktopVideoQualityOption.formatBitrate(1_500_000))
        assertEquals("720 kbps", DesktopVideoQualityOption.formatBitrate(720_000))
        assertEquals("", DesktopVideoQualityOption.formatBitrate(0))

        // Wait: "720p" legacy shorthand resolves to Q_720P with 5 Mbps for backwards compatibility
        val fromLegacy = DesktopVideoQualityOption.fromKey("720p")
        assertEquals(DesktopVideoQualityOption.Q_720P, fromLegacy)
        assertEquals("720p • 5 Mbps", fromLegacy.displayLabel)
    }

    @Test
    fun `selectPreferredStreamIndex matches ISO 639-1 and 639-2 aliases and falls back to default`() {
        val streams =
            listOf(
                stream(
                    index = 1,
                    type = FindroidMediaStreamType.AUDIO,
                    lang = "eng",
                    isDefault = true,
                ),
                stream(
                    index = 2,
                    type = FindroidMediaStreamType.AUDIO,
                    lang = "ita",
                    isDefault = false,
                ),
                stream(
                    index = 3,
                    type = FindroidMediaStreamType.SUBTITLE,
                    lang = "eng",
                    isDefault = true,
                ),
                stream(
                    index = 4,
                    type = FindroidMediaStreamType.SUBTITLE,
                    lang = "fre",
                    isDefault = false,
                ),
            )

        assertEquals(2, selectPreferredStreamIndex(streams, FindroidMediaStreamType.AUDIO, "it"))
        assertEquals(1, selectPreferredStreamIndex(streams, FindroidMediaStreamType.AUDIO, "jpn"))
        assertEquals(
            4,
            selectPreferredStreamIndex(streams, FindroidMediaStreamType.SUBTITLE, "fra"),
        )
        assertNull(selectPreferredStreamIndex(streams, FindroidMediaStreamType.SUBTITLE, "jpn"))
    }

    @Test
    fun `computeTrickplayCoord calculates sheet index and crop coordinates with safe clamping`() {
        val info =
            FindroidTrickplayInfo(
                width = 320,
                height = 180,
                tileWidth = 10,
                tileHeight = 5,
                thumbnailCount = 120,
                interval = 10_000,
                bandwidth = 500_000,
            )

        val first = computeTrickplayCoord(info, -5_000L)
        assertNotNull(first)
        assertEquals(0, first!!.sheetIndex)
        assertEquals(0, first.col)
        assertEquals(0, first.row)
        assertEquals(0, first.srcX)
        assertEquals(0, first.srcY)

        // Position 525s -> index 52 -> sheet 1, indexInSheet 2 -> col 2, row 0
        val secondSheet = computeTrickplayCoord(info, 525_000L)
        assertNotNull(secondSheet)
        assertEquals(1, secondSheet!!.sheetIndex)
        assertEquals(2, secondSheet.col)
        assertEquals(0, secondSheet.row)
        assertEquals(640, secondSheet.srcX)
        assertEquals(0, secondSheet.srcY)

        // Past end clamps to thumbnailCount - 1 = 119 -> sheet 2, indexInSheet 19 -> col 9, row 1
        val last = computeTrickplayCoord(info, 9_999_999L)
        assertNotNull(last)
        assertEquals(2, last!!.sheetIndex)
        assertEquals(9, last.col)
        assertEquals(1, last.row)
        assertEquals(2880, last.srcX)
        assertEquals(180, last.srcY)

        // Invalid zero interval returns null safely
        assertNull(computeTrickplayCoord(info.copy(interval = 0), 10_000L))
    }

    @Test
    fun `buildTranscodingDeviceProfile creates HLS video profile with capped bitrate`() {
        val wrapper = buildTranscodingDeviceProfile(maxBitrateBps = 5_000_000)
        assertEquals(5_000_000, wrapper.sdkProfile.maxStreamingBitrate)
        assertEquals(1, wrapper.sdkProfile.transcodingProfiles.size)
        val tp = wrapper.sdkProfile.transcodingProfiles.first()
        assertEquals(MediaStreamProtocol.HLS, tp.protocol)
        assertTrue(tp.videoCodec.contains("h264"))
    }

    @Test
    fun `resolvePlayableItem resolves show to nextUp or first episode and movie to itself`() =
        runTest {
            val repo = mockk<JellyfinRepository>()
            val showId = Uuid.random()
            val seasonId = Uuid.random()
            val show =
                FindroidShow(
                    id = showId,
                    name = "Severance",
                    originalTitle = null,
                    overview = "",
                    sources = emptyList(),
                    seasons = emptyList(),
                    genres = emptyList(),
                    people = emptyList(),
                    runtimeTicks = 0L,
                    communityRating = null,
                    officialRating = null,
                    status = "",
                    productionYear = 2022,
                    endDate = null,
                    trailer = null,
                    unplayedItemCount = 1,
                    played = false,
                    favorite = false,
                    canPlay = true,
                    canDownload = true,
                    images = FindroidImages(),
                    chapters = emptyList(),
                    providerIds = emptyMap(),
                )
            val ep1 =
                FindroidEpisode(
                    id = Uuid.random(),
                    name = "Good News About Hell",
                    originalTitle = null,
                    overview = "",
                    indexNumber = 1,
                    indexNumberEnd = null,
                    parentIndexNumber = 1,
                    sources = emptyList(),
                    played = false,
                    favorite = false,
                    canPlay = true,
                    canDownload = true,
                    runtimeTicks = 0L,
                    playbackPositionTicks = 0L,
                    premiereDate = null,
                    seriesId = showId,
                    seriesName = "Severance",
                    seasonId = seasonId,
                    seasonName = "Season 1",
                    communityRating = null,
                    people = emptyList(),
                    missing = false,
                    images = FindroidImages(),
                    chapters = emptyList(),
                    trickplayInfo = null,
                )
            val season1 =
                FindroidSeason(
                    id = seasonId,
                    name = "Season 1",
                    seriesId = showId,
                    seriesName = "Severance",
                    originalTitle = null,
                    overview = "",
                    sources = emptyList(),
                    indexNumber = 1,
                    episodes = emptyList(),
                    unplayedItemCount = 1,
                    played = false,
                    favorite = false,
                    canPlay = true,
                    canDownload = true,
                    images = FindroidImages(),
                    chapters = emptyList(),
                )

            coEvery { repo.getNextUp(showId) } returns listOf(ep1)
            assertEquals(ep1, resolvePlayableItem(repo, show))

            coEvery { repo.getNextUp(showId) } returns emptyList()
            coEvery { repo.getSeasons(showId) } returns listOf(season1)
            coEvery { repo.getEpisodes(seriesId = showId, seasonId = seasonId) } returns listOf(ep1)
            assertEquals(ep1, resolvePlayableItem(repo, show))

            coEvery { repo.getSeasons(showId) } returns emptyList()
            assertNull(resolvePlayableItem(repo, show))

            val movie =
                FindroidMovie(
                    id = Uuid.random(),
                    name = "El Dorado",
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
                    productionYear = 2000,
                    endDate = null,
                    trailer = null,
                    images = FindroidImages(),
                    chapters = emptyList(),
                    trickplayInfo = null,
                    providerIds = emptyMap(),
                )
            assertEquals(movie, resolvePlayableItem(repo, movie))
        }

    @Test
    fun `resolvePlaybackRequest preserves FindroidChapter millisecond timestamps`() = runTest {
        val repo = mockk<JellyfinRepository>()
        val movieId = Uuid.random()
        val movie =
            FindroidMovie(
                id = movieId,
                name = "El Dorado",
                originalTitle = null,
                overview = "",
                sources = emptyList(),
                played = false,
                favorite = false,
                canPlay = true,
                canDownload = true,
                runtimeTicks = 5_400_000_000L,
                playbackPositionTicks = 0L,
                premiereDate = null,
                people = emptyList(),
                genres = emptyList(),
                communityRating = null,
                officialRating = null,
                status = "",
                productionYear = 2000,
                endDate = null,
                trailer = null,
                images = FindroidImages(),
                chapters =
                    listOf(
                        FindroidChapter(startPosition = 0L, name = "Opening"),
                        FindroidChapter(startPosition = 325_000L, name = "Scene 2"),
                    ),
                trickplayInfo = null,
                providerIds = emptyMap(),
            )
        val source =
            FindroidSource(
                id = "src-1",
                name = "1080p",
                type = FindroidSourceType.REMOTE,
                path = "",
                size = 100L,
                mediaStreams = emptyList(),
            )
        coEvery { repo.getMediaSources(movieId, includePath = true) } returns listOf(source)
        coEvery { repo.getStreamUrl(movieId, "src-1") } returns "https://example.com/stream.mkv"
        coEvery { repo.getSegments(movieId) } returns emptyList()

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
            )
        assertNotNull(req)
        assertEquals(0L, req!!.chapters[0].startPositionMs)
        assertEquals(325_000L, req.chapters[1].startPositionMs)
    }

    @Test
    fun `resolvePlaybackRequest preserves FindroidSegment millisecond timestamps`() = runTest {
        val repo = mockk<JellyfinRepository>()
        val movieId = Uuid.random()
        val movie =
            FindroidMovie(
                id = movieId,
                name = "El Dorado",
                originalTitle = null,
                overview = "",
                sources = emptyList(),
                played = false,
                favorite = false,
                canPlay = true,
                canDownload = true,
                runtimeTicks = 5_400_000_000L,
                playbackPositionTicks = 0L,
                premiereDate = null,
                people = emptyList(),
                genres = emptyList(),
                communityRating = null,
                officialRating = null,
                status = "",
                productionYear = 2000,
                endDate = null,
                trailer = null,
                images = FindroidImages(),
                chapters = emptyList(),
                trickplayInfo = null,
                providerIds = emptyMap(),
            )
        val source =
            FindroidSource(
                id = "src-1",
                name = "1080p",
                type = FindroidSourceType.REMOTE,
                path = "",
                size = 100L,
                mediaStreams = emptyList(),
            )
        coEvery { repo.getMediaSources(movieId, includePath = true) } returns listOf(source)
        coEvery { repo.getStreamUrl(movieId, "src-1") } returns "https://example.com/stream.mkv"
        coEvery { repo.getSegments(movieId) } returns
            listOf(
                FindroidSegment(
                    FindroidSegmentType.INTRO,
                    startTicks = 15_000L,
                    endTicks = 95_000L,
                ),
                FindroidSegment(
                    FindroidSegmentType.OUTRO,
                    startTicks = 1_200_000L,
                    endTicks = 1_320_000L,
                ),
            )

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
            )
        assertNotNull(req)
        assertEquals(2, req!!.segments.size)
        assertEquals(15_000L, req.segments[0].startMs)
        assertEquals(95_000L, req.segments[0].endMs)
        assertEquals(1_200_000L, req.segments[1].startMs)
        assertEquals(1_320_000L, req.segments[1].endMs)
    }

    @Test
    fun `formatPlayerTitleAndSubtitle formats episodes with series name and SxxExx code`() {
        val episode =
            FindroidEpisode(
                id = Uuid.random(),
                name = "Chafa",
                originalTitle = null,
                overview = "",
                indexNumber = 1,
                indexNumberEnd = null,
                parentIndexNumber = 1,
                sources = emptyList(),
                played = false,
                favorite = false,
                canPlay = true,
                canDownload = true,
                runtimeTicks = 0L,
                playbackPositionTicks = 0L,
                premiereDate = null,
                seriesId = Uuid.random(),
                seriesName = "Echo",
                seasonId = Uuid.random(),
                seasonName = "Season 1",
                communityRating = null,
                people = emptyList(),
                missing = false,
                images = FindroidImages(),
                chapters = emptyList(),
                trickplayInfo = null,
            )
        assertEquals("Echo" to "S01E01 · Chafa", formatPlayerTitleAndSubtitle(episode))

        val movie =
            FindroidMovie(
                id = Uuid.random(),
                name = "El Dorado",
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
                productionYear = 2000,
                endDate = null,
                trailer = null,
                images = FindroidImages(),
                chapters = emptyList(),
                trickplayInfo = null,
                providerIds = emptyMap(),
            )
        assertEquals("El Dorado" to null, formatPlayerTitleAndSubtitle(movie))
    }

    @Test
    fun `resolvePlaybackRequest prefers preloaded valid local source without network getMediaSources`() =
        runTest {
            val tempFile = File.createTempFile("findroid-local-test-", ".mkv")
            try {
                tempFile.writeBytes(byteArrayOf(1, 2, 3, 4))
                val itemId = Uuid.random()
                val localSource =
                    FindroidSource(
                        id = "local-1",
                        name = "Downloaded",
                        type = FindroidSourceType.LOCAL,
                        path = tempFile.absolutePath,
                        size = tempFile.length(),
                        mediaStreams = emptyList(),
                    )
                val movie =
                    FindroidMovie(
                        id = itemId,
                        name = "Offline Movie",
                        originalTitle = null,
                        overview = "",
                        sources = listOf(localSource),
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
                        providerIds = emptyMap(),
                    )
                val repo = mockk<JellyfinRepository>(relaxed = true)
                coEvery { repo.getSegments(itemId) } returns emptyList()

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
                    )
                assertNotNull(req)
                assertTrue(req!!.isLocalFile)
                assertEquals(tempFile.absolutePath, req.streamUrl)
                coVerify(exactly = 0) {
                    repo.getMediaSources(any(), any(), any(), any(), any(), any(), any(), any())
                }
            } finally {
                tempFile.delete()
            }
        }

    @Test
    fun `resolvePlaybackRequest prefers valid local source appended after remote source for ORIGINAL`() =
        runTest {
            val tempFile = File.createTempFile("findroid-local-append-", ".mkv")
            try {
                tempFile.writeBytes(byteArrayOf(5, 6, 7, 8))
                val itemId = Uuid.random()
                val remoteSource =
                    FindroidSource(
                        id = "remote-1",
                        name = "Remote",
                        type = FindroidSourceType.REMOTE,
                        path = "https://example.invalid/stream.mkv",
                        size = 100L,
                        mediaStreams = emptyList(),
                    )
                val localSource =
                    FindroidSource(
                        id = "local-2",
                        name = "Downloaded",
                        type = FindroidSourceType.LOCAL,
                        path = tempFile.absolutePath,
                        size = tempFile.length(),
                        mediaStreams = emptyList(),
                    )
                val movie =
                    FindroidMovie(
                        id = itemId,
                        name = "Hybrid Movie",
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
                        providerIds = emptyMap(),
                    )
                val repo = mockk<JellyfinRepository>(relaxed = true)
                coEvery { repo.getMediaSources(itemId, includePath = true) } returns
                    listOf(remoteSource, localSource)
                coEvery { repo.getSegments(itemId) } returns emptyList()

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
                    )
                assertNotNull(req)
                assertTrue(req!!.isLocalFile)
                assertEquals(tempFile.absolutePath, req.streamUrl)
            } finally {
                tempFile.delete()
            }
        }

    @Test
    fun `resolvePlaybackRequest keeps remote transcode when quality is 720p even if local file exists`() =
        runTest {
            val tempFile = File.createTempFile("findroid-local-transcode-", ".mkv")
            try {
                tempFile.writeBytes(byteArrayOf(9, 10, 11, 12))
                val itemId = Uuid.random()
                val localSource =
                    FindroidSource(
                        id = "local-3",
                        name = "Downloaded",
                        type = FindroidSourceType.LOCAL,
                        path = tempFile.absolutePath,
                        size = tempFile.length(),
                        mediaStreams = emptyList(),
                    )
                val remoteSource =
                    FindroidSource(
                        id = "remote-3",
                        name = "Remote",
                        type = FindroidSourceType.REMOTE,
                        path = "https://example.invalid/720p.m3u8",
                        transcodingUrl = "https://example.invalid/720p.m3u8",
                        size = 500L,
                        mediaStreams = emptyList(),
                    )
                val movie =
                    FindroidMovie(
                        id = itemId,
                        name = "Transcode Movie",
                        originalTitle = null,
                        overview = "",
                        sources = listOf(localSource),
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
                        providerIds = emptyMap(),
                    )
                val repo = mockk<JellyfinRepository>(relaxed = true)
                coEvery { repo.getMediaSources(itemId, includePath = true) } returns
                    listOf(remoteSource, localSource)
                coEvery {
                    repo.getMediaSources(
                        itemId = itemId,
                        includePath = true,
                        maxStreamingBitrate = any(),
                        audioStreamIndex = any(),
                        subtitleStreamIndex = any(),
                        mediaSourceId = "remote-3",
                        deviceProfile = any(),
                        enableDirectPlay = false,
                    )
                } returns listOf(remoteSource)
                coEvery { repo.getSegments(itemId) } returns emptyList()

                val req =
                    resolvePlaybackRequest(
                        repository = repo,
                        item = movie,
                        quality = DesktopVideoQualityOption.Q_720P,
                        maxBitrateKbps = 0,
                        preferredAudioLang = null,
                        preferredSubtitleLang = null,
                        startPositionMs = 0L,
                        backdropUrl = null,
                        chapterFallbackFormatter = { "Chapter $it" },
                    )
                assertNotNull(req)
                assertEquals(false, req!!.isLocalFile)
                assertEquals("https://example.invalid/720p.m3u8", req.streamUrl)
            } finally {
                tempFile.delete()
            }
        }

    @Test
    fun `calculateDesktopTrickplayCardWidth clamps aspect ratio matching Android`() {
        val info16x9 =
            FindroidTrickplayInfo(
                width = 320,
                height = 180,
                tileWidth = 10,
                tileHeight = 10,
                thumbnailCount = 10,
                interval = 10_000,
                bandwidth = 0,
            )
        assertEquals(
            110f * (320f / 180f),
            calculateDesktopTrickplayCardWidth(info16x9, null).value,
            0.05f,
        )
        assertEquals(
            110f * 2.75f,
            calculateDesktopTrickplayCardWidth(info16x9.copy(width = 800, height = 100), null)
                .value,
            0.05f,
        )
        assertEquals(
            110f * 0.75f,
            calculateDesktopTrickplayCardWidth(null, 0.2f).value,
            0.05f,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `DesktopTrickplayCache persists sheets to disk, serves sync hits, and retries transient failures`() =
        runTest {
            val cacheDir = Files.createTempDirectory("findroid-trickplay-test").toFile()
            try {
                val pngBytes = createSampleTrickplayPng(640, 180)
                assertTrue(pngBytes.size >= 128)
                val itemId = Uuid.random()
                val info =
                    FindroidTrickplayInfo(
                        width = 320,
                        height = 180,
                        tileWidth = 2,
                        tileHeight = 1,
                        thumbnailCount = 4,
                        interval = 10_000,
                        bandwidth = 100_000,
                    )

                // Transient failure on first sheet call succeeds on retry
                val repo1 = mockk<JellyfinRepository>()
                var sheet0Attempts = 0
                coEvery { repo1.getTrickplayData(itemId, 320, 0) } answers
                    {
                        sheet0Attempts++
                        if (sheet0Attempts == 1) null else pngBytes
                    }
                coEvery { repo1.getTrickplayData(itemId, 320, 1) } returns pngBytes

                val cache1 =
                    DesktopTrickplayCache(
                        repository = repo1,
                        itemId = itemId,
                        info = info,
                        mediaSourceId = "src1",
                        cacheDir = cacheDir,
                    )
                assertNull(cache1.getCachedThumbnail(0L))
                val frame1 = cache1.getThumbnail(15_000L)
                assertNotNull(frame1)
                assertEquals(320, frame1!!.srcOffset.x)
                assertEquals(320, frame1.srcSize.width)
                assertEquals(180, frame1.srcSize.height)
                assertEquals(2, sheet0Attempts)
                // Subsequent lookup is served synchronously from memory
                assertNotNull(cache1.getCachedThumbnail(5_000L))
                cache1.release()

                // A fresh cache instance loads sheet 0 straight from disk without calling network
                val repo2 = mockk<JellyfinRepository>()
                coEvery { repo2.getTrickplayData(any(), any(), any()) } returns null
                val dispatcher = StandardTestDispatcher(testScheduler)
                val cache2 =
                    DesktopTrickplayCache(
                        repository = repo2,
                        itemId = itemId,
                        info = info,
                        mediaSourceId = "src1",
                        cacheDir = cacheDir,
                        dispatcher = dispatcher,
                    )
                val frameFromDisk = cache2.getThumbnail(0L)
                advanceUntilIdle()
                assertNotNull(frameFromDisk)
                coVerify(exactly = 0) { repo2.getTrickplayData(itemId, 320, 0) }
                cache2.release()
            } finally {
                cacheDir.deleteRecursively()
            }
        }

    private fun createSampleTrickplayPng(width: Int, height: Int): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until height) {
            for (x in 0 until width) {
                img.setRGB(x, y, ((x % 256) shl 16) or ((y % 256) shl 8) or ((x + y) % 256))
            }
        }
        val baos = ByteArrayOutputStream()
        ImageIO.write(img, "png", baos)
        return baos.toByteArray()
    }

    private fun stream(
        index: Int,
        type: FindroidMediaStreamType,
        lang: String,
        isDefault: Boolean,
    ): FindroidMediaStream =
        FindroidMediaStream(
            title = "",
            displayTitle = null,
            language = lang,
            type = type,
            codec = "aac",
            isExternal = false,
            path = null,
            channelLayout = null,
            videoRangeType = null,
            height = null,
            width = null,
            videoDoViTitle = null,
            index = index,
            isDefault = isDefault,
        )
}
