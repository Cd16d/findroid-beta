package dev.jdtech.jellyfin.utils

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.FindroidMovie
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
}
