package dev.jdtech.jellyfin.cache

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import io.ktor.client.HttpClient
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import org.junit.Assert.fail
import org.junit.Test

class UserAvatarStoreTest {
    @Test
    fun `preloadActiveServerAvatars rethrows CancellationException`() = runTest {
        val db = mockk<ServerDatabaseDao>()
        val prefs = mockk<AppPreferences>(relaxed = true)
        val paths = mockk<PlatformPaths>(relaxed = true)
        val http = mockk<HttpClient>(relaxed = true)
        every { prefs.getValue(prefs.currentServer) } returns "srv-1"
        coEvery { db.getUsers("srv-1") } throws CancellationException("cancelled")

        val store = UserAvatarStore(paths, http, db, prefs)
        try {
            store.preloadActiveServerAvatars()
            fail("Expected CancellationException to be rethrown")
        } catch (_: CancellationException) {
            // Expected
        }
    }

    @Test
    fun `syncAllUsersForServer rethrows CancellationException`() = runTest {
        val db = mockk<ServerDatabaseDao>()
        val prefs = mockk<AppPreferences>(relaxed = true)
        val paths = mockk<PlatformPaths>(relaxed = true)
        val http = mockk<HttpClient>(relaxed = true)
        val tempDir = File(System.getProperty("java.io.tmpdir"), "findroid-avatar-${Uuid.random()}")
        every { paths.filesDir } returns tempDir.absolutePath.toPath()
        val user =
            User(
                id = Uuid.random(),
                name = "Alice",
                serverId = "srv-1",
                accessToken = "tok",
                primaryImageTag = "tag1",
            )
        coEvery { db.getUsers("srv-1") } returns listOf(user)
        coEvery { db.updateUserProfile(user.id, "Alice", "tag2") } throws
            CancellationException("cancelled")
        val store = UserAvatarStore(paths, http, db, prefs)
        try {
            store.syncAllUsersForServer(
                serverId = "srv-1",
                baseUrl = "https://example.invalid",
                currentUserTagOverride = user.id to "tag2",
            )
            fail("Expected CancellationException to be rethrown")
        } catch (_: CancellationException) {
            // Expected
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
