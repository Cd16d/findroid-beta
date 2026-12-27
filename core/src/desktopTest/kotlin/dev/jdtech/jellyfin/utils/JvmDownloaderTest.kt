package dev.jdtech.jellyfin.utils

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidEpisodeDto
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidMediaStream
import dev.jdtech.jellyfin.models.FindroidMediaStreamType
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeasonDto
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.download.DownloadStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.nio.file.Files
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JvmDownloaderTest {
    @Test
    fun getProgressReturnsNoneWhenUnknown() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val tmp = Files.createTempDirectory("findroid-dl-test").toFile()
        try {
            val database = mockk<ServerDatabaseDao>(relaxed = true)
            coEvery { database.getSourceByDownloadId(any()) } returns null
            val okioTmp = tmp.toOkioPath()
            val paths =
                object : PlatformPaths {
                    override val filesDir: Path = okioTmp
                    override val cacheDir: Path = okioTmp
                    override val noBackupFilesDir: Path = okioTmp
                    override val downloadsDir: Path = okioTmp
                    override val configDir: Path = okioTmp
                }
            val downloader =
                JvmDownloader(
                    database = database,
                    jellyfinRepository = mockk<JellyfinRepository>(relaxed = true),
                    jellyfinApi = mockk<JellyfinApi>(relaxed = true),
                    appPreferences = mockk<AppPreferences>(relaxed = true),
                    paths = paths,
                    userAvatarStore = mockk<UserAvatarStore>(relaxed = true),
                    scope = TestScope(dispatcher),
                    ioDispatcher = dispatcher,
                )

            val none = downloader.getProgress(null)
            assertEquals(DownloadStatus.NONE, none.status)
            assertEquals(0, none.progress)
            assertTrue(downloader.getActiveDownloads().isEmpty())
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun deleteItemRemovesFileAndSourceWhenLastReference() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val tmp = Files.createTempDirectory("findroid-dl-del").toFile()
        try {
            val mediaFile = File(tmp, "movie.mkv").apply { writeText("video-bytes") }
            val itemId = Uuid.random()
            val userId = Uuid.random()
            val source =
                FindroidSource(
                    id = "src-1",
                    name = "movie.mkv",
                    type = FindroidSourceType.LOCAL,
                    path = mediaFile.absolutePath,
                    size = 11L,
                    mediaStreams = emptyList(),
                    downloadId = 42L,
                )
            val movie = mockk<FindroidMovie>(relaxed = true) { every { id } returns itemId }
            val database = mockk<ServerDatabaseDao>(relaxed = true)
            coEvery { database.countUserDownloads(itemId) } returns 0
            coEvery { database.getSources(itemId) } returns
                listOf(
                    dev.jdtech.jellyfin.models.FindroidSourceDto(
                        id = source.id,
                        itemId = itemId,
                        name = source.name,
                        type = FindroidSourceType.LOCAL,
                        path = mediaFile.absolutePath,
                        downloadId = 42L,
                    ),
                )
            val repo =
                mockk<JellyfinRepository>(relaxed = true) {
                    every { getUserId() } returns userId
                }
            val okioTmp = tmp.toOkioPath()
            val paths =
                object : PlatformPaths {
                    override val filesDir: Path = okioTmp
                    override val cacheDir: Path = okioTmp
                    override val noBackupFilesDir: Path = okioTmp
                    override val downloadsDir: Path = okioTmp
                    override val configDir: Path = okioTmp
                }
            val downloader =
                JvmDownloader(
                    database = database,
                    jellyfinRepository = repo,
                    jellyfinApi = mockk<JellyfinApi>(relaxed = true),
                    appPreferences = mockk<AppPreferences>(relaxed = true),
                    paths = paths,
                    userAvatarStore = mockk<UserAvatarStore>(relaxed = true),
                    scope = TestScope(dispatcher),
                    ioDispatcher = dispatcher,
                )

            downloader.deleteItem(movie, source, userId)
            assertTrue(!mediaFile.exists())
            coVerify { database.deleteUserDownload(userId, itemId) }
            coVerify { database.deleteSource("src-1") }
            coVerify { database.deleteMovie(itemId) }
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun resolveDownloadUrlAndEstimateBytesHandlePresetsAndSmartFallback() {
        val itemId = Uuid.random()
        val tmp = Files.createTempDirectory("findroid-dl-preset").toFile()
        try {
            val okioTmp = tmp.toOkioPath()
            val paths =
                object : PlatformPaths {
                    override val filesDir: Path = okioTmp
                    override val cacheDir: Path = okioTmp
                    override val noBackupFilesDir: Path = okioTmp
                    override val downloadsDir: Path = okioTmp
                    override val configDir: Path = okioTmp
                }
            val prefs =
                mockk<AppPreferences>(relaxed = true) {
                    every { customTranscodePresetsJson } returns mockk(relaxed = true)
                    every {
                        getValue(
                            any<dev.jdtech.jellyfin.settings.domain.models.Preference<String>>(),
                        )
                    } returns ""
                }
            val downloader =
                JvmDownloader(
                    database = mockk(relaxed = true),
                    jellyfinRepository = mockk(relaxed = true),
                    jellyfinApi = mockk(relaxed = true),
                    appPreferences = prefs,
                    paths = paths,
                    userAvatarStore = mockk(relaxed = true),
                )

            val runtimeOneHour = 3_600L * 10_000_000L
            val movie =
                FindroidMovie(
                    id = itemId,
                    name = "Test",
                    originalTitle = null,
                    overview = "",
                    sources = emptyList(),
                    played = false,
                    favorite = false,
                    canPlay = true,
                    canDownload = true,
                    runtimeTicks = runtimeOneHour,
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
            val highSource =
                FindroidSource(
                    id = "src-4k",
                    name = "4K.mkv",
                    type = FindroidSourceType.REMOTE,
                    path = "https://example.invalid/4k.mkv",
                    size = 10_000_000_000L,
                    mediaStreams =
                        listOf(
                            FindroidMediaStream(
                                index = 0,
                                title = "Video",
                                displayTitle = "4K HEVC",
                                language = "eng",
                                type = FindroidMediaStreamType.VIDEO,
                                codec = "hevc",
                                isExternal = false,
                                isDefault = true,
                                path = "",
                                channelLayout = null,
                                videoRangeType = null,
                                height = 2160,
                                width = 3840,
                                videoDoViTitle = null,
                            ),
                        ),
                )
            val lowSource =
                highSource.copy(
                    id = "src-sd",
                    size = 400_000_000L,
                    mediaStreams =
                        listOf(
                            highSource.mediaStreams.first().copy(height = 480, width = 854),
                        ),
                )
            val directUrl = "https://example.invalid/direct"

            // Original preset returns direct URL unchanged
            assertEquals(
                directUrl,
                downloader.resolveDownloadUrl(
                    movie,
                    highSource,
                    directUrl,
                    "https://example.invalid/",
                    "original",
                ),
            )

            // 720p_mobile transcodes high bitrate 4K source with audioStreamIndex
            val transcodeUrl =
                downloader.resolveDownloadUrl(
                    movie,
                    highSource,
                    directUrl,
                    "https://example.invalid/",
                    "720p_mobile",
                    audioStreamIndex = 2,
                )
            assertTrue(
                transcodeUrl.startsWith("https://example.invalid/Videos/$itemId/stream.mp4?"),
            )
            assertTrue(transcodeUrl.contains("maxHeight=720"))
            assertTrue(transcodeUrl.contains("audioStreamIndex=2"))

            // Smart fallback skips transcoding when source already fits preset bounds
            assertEquals(
                directUrl,
                downloader.resolveDownloadUrl(
                    movie,
                    lowSource,
                    directUrl,
                    "https://example.invalid/",
                    "720p_mobile",
                ),
            )

            // Estimated transcode bytes for 1 hour of 720p_mobile (2.5 Mbps + 160 kbps)
            val expectedBytes = ((2_660_000L * 3600.0) / 8.0).toLong()
            assertEquals(
                expectedBytes,
                downloader.estimateDownloadBytes(movie, highSource, "720p_mobile", true),
            )
            assertEquals(
                highSource.size,
                downloader.estimateDownloadBytes(movie, highSource, "original", false),
            )
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun deleteLastEpisodeCleansUpEmptySeasonAndShow() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val tmp = Files.createTempDirectory("findroid-dl-ep-del").toFile()
        try {
            val mediaFile = File(tmp, "ep1.mkv").apply { writeText("ep-bytes") }
            val showId = Uuid.random()
            val seasonId = Uuid.random()
            val epId = Uuid.random()
            val userId = Uuid.random()
            val source =
                FindroidSource(
                    id = "src-ep",
                    name = "ep1.mkv",
                    type = FindroidSourceType.LOCAL,
                    path = mediaFile.absolutePath,
                    size = 8L,
                    mediaStreams = emptyList(),
                )
            val episode =
                mockk<FindroidEpisode>(relaxed = true) {
                    every { id } returns epId
                    every { this@mockk.seriesId } returns showId
                    every { this@mockk.seasonId } returns seasonId
                }
            val database = mockk<ServerDatabaseDao>(relaxed = true)
            coEvery { database.countUserDownloads(epId) } returns 0
            coEvery { database.getSources(epId) } returns
                listOf(
                    dev.jdtech.jellyfin.models.FindroidSourceDto(
                        id = source.id,
                        itemId = epId,
                        name = source.name,
                        type = FindroidSourceType.LOCAL,
                        path = mediaFile.absolutePath,
                    ),
                )
            coEvery { database.getEpisodesBySeasonId(seasonId) } returns emptyList()
            coEvery { database.getEpisodesByShowId(showId) } returns emptyList()
            val okioTmp = tmp.toOkioPath()
            val paths =
                object : PlatformPaths {
                    override val filesDir: Path = okioTmp
                    override val cacheDir: Path = okioTmp
                    override val noBackupFilesDir: Path = okioTmp
                    override val downloadsDir: Path = okioTmp
                    override val configDir: Path = okioTmp
                }
            val downloader =
                JvmDownloader(
                    database = database,
                    jellyfinRepository = mockk(relaxed = true),
                    jellyfinApi = mockk(relaxed = true),
                    appPreferences = mockk(relaxed = true),
                    paths = paths,
                    userAvatarStore = mockk(relaxed = true),
                    scope = TestScope(dispatcher),
                    ioDispatcher = dispatcher,
                )

            downloader.deleteItem(episode, source, userId)
            assertTrue(!mediaFile.exists())
            coVerify { database.deleteEpisode(epId) }
            coVerify { database.deleteSeason(seasonId) }
            coVerify { database.deleteShow(showId) }
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun deleteShowRemovesAllDownloadedEpisodesSeasonsAndShow() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val tmp = Files.createTempDirectory("findroid-dl-show-del").toFile()
        try {
            val mediaFile = File(tmp, "s1e1.mkv").apply { writeText("bytes") }
            val showId = Uuid.random()
            val seasonId = Uuid.random()
            val epId = Uuid.random()
            val userId = Uuid.random()
            val epDto =
                mockk<FindroidEpisodeDto>(relaxed = true) {
                    every { id } returns epId
                    every { this@mockk.seasonId } returns seasonId
                    every { this@mockk.seriesId } returns showId
                }
            val seasonDto =
                mockk<FindroidSeasonDto>(relaxed = true) { every { id } returns seasonId }
            val show = mockk<FindroidShow>(relaxed = true) { every { id } returns showId }
            val database = mockk<ServerDatabaseDao>(relaxed = true)
            coEvery { database.getDownloadedEpisodesByShowAndUser(showId, userId) } returns
                listOf(epDto)
            coEvery { database.countUserDownloads(epId) } returns 0
            coEvery { database.getSources(epId) } returns
                listOf(
                    dev.jdtech.jellyfin.models.FindroidSourceDto(
                        id = "src-s1e1",
                        itemId = epId,
                        name = "s1e1.mkv",
                        type = FindroidSourceType.LOCAL,
                        path = mediaFile.absolutePath,
                    ),
                )
            coEvery { database.getEpisodesBySeasonId(seasonId) } returns emptyList()
            coEvery { database.getEpisodesByShowId(showId) } returns emptyList()
            coEvery { database.getSeasonsByShowId(showId) } returns listOf(seasonDto)
            val okioTmp = tmp.toOkioPath()
            val paths =
                object : PlatformPaths {
                    override val filesDir: Path = okioTmp
                    override val cacheDir: Path = okioTmp
                    override val noBackupFilesDir: Path = okioTmp
                    override val downloadsDir: Path = okioTmp
                    override val configDir: Path = okioTmp
                }
            val downloader =
                JvmDownloader(
                    database = database,
                    jellyfinRepository = mockk(relaxed = true),
                    jellyfinApi = mockk(relaxed = true),
                    appPreferences = mockk(relaxed = true),
                    paths = paths,
                    userAvatarStore = mockk(relaxed = true),
                    scope = TestScope(dispatcher),
                    ioDispatcher = dispatcher,
                )

            downloader.deleteItem(
                show,
                FindroidSource("unused", "", FindroidSourceType.LOCAL, "", 0L, emptyList()),
                userId,
            )
            assertTrue(!mediaFile.exists())
            coVerify { database.deleteUserDownload(userId, epId) }
            coVerify { database.deleteEpisode(epId) }
            coVerify { database.deleteSeason(seasonId) }
            coVerify { database.deleteShow(showId) }
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun cancelDownloadRemovesOrphanedMovieRecord() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val tmp = Files.createTempDirectory("findroid-dl-cancel").toFile()
        try {
            val partFile = File(tmp, "m.mkv.download").apply { writeText("partial") }
            val movieId = Uuid.random()
            val userId = Uuid.random()
            val movie = mockk<FindroidMovie>(relaxed = true) { every { id } returns movieId }
            val database = mockk<ServerDatabaseDao>(relaxed = true)
            coEvery { database.getSourceByDownloadId(99L) } returns
                dev.jdtech.jellyfin.models.FindroidSourceDto(
                    id = "src-99",
                    itemId = movieId,
                    name = "m.mkv",
                    type = FindroidSourceType.LOCAL,
                    path = partFile.absolutePath,
                    downloadId = 99L,
                )
            coEvery { database.countUserDownloads(movieId) } returns 0
            coEvery { database.getSources(movieId) } returns emptyList()
            val repo =
                mockk<JellyfinRepository>(relaxed = true) { every { getUserId() } returns userId }
            val okioTmp = tmp.toOkioPath()
            val paths =
                object : PlatformPaths {
                    override val filesDir: Path = okioTmp
                    override val cacheDir: Path = okioTmp
                    override val noBackupFilesDir: Path = okioTmp
                    override val downloadsDir: Path = okioTmp
                    override val configDir: Path = okioTmp
                }
            val downloader =
                JvmDownloader(
                    database = database,
                    jellyfinRepository = repo,
                    jellyfinApi = mockk(relaxed = true),
                    appPreferences = mockk(relaxed = true),
                    paths = paths,
                    userAvatarStore = mockk(relaxed = true),
                    scope = TestScope(dispatcher),
                    ioDispatcher = dispatcher,
                )

            downloader.cancelDownload(movie, 99L)
            assertTrue(!partFile.exists())
            coVerify { database.deleteUserDownload(userId, movieId) }
            coVerify { database.deleteSource("src-99") }
            coVerify { database.deleteMovie(movieId) }
        } finally {
            tmp.deleteRecursively()
        }
    }
}
