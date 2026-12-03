package dev.jdtech.jellyfin.account

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.ServerAddress
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.util.UUID
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UserAccountRepositoryTest {
    private val userId = UUID.fromString("a1b2c3d4-e5f6-4789-abcd-0123456789ef")
    private val unhyphenatedUserId = "a1b2c3d4e5f64789abcd0123456789ef"
    private val activeDeviceId = "device-main-123"
    private val activeToken = "active-token-xyz"

    private lateinit var database: ServerDatabaseDao
    private lateinit var apiClient: ApiClient
    private lateinit var jellyfinApi: JellyfinApi
    private lateinit var avatarStore: UserAvatarStore
    private lateinit var appPreferences: AppPreferences

    @Before
    fun setup() {
        database = mockk(relaxed = true)
        coEvery { database.getUser(userId) } returns
            User(
                id = userId,
                name = "Davide",
                serverId = "server-1",
                accessToken = activeToken,
            )
        coEvery { database.getServerCurrentAddress("server-1") } returns
            ServerAddress(
                id = UUID.randomUUID(),
                serverId = "server-1",
                address = "https://jellyfin.example.com",
            )

        apiClient = mockk(relaxed = true)
        every { apiClient.baseUrl } returns "https://jellyfin.example.com"
        every { apiClient.clientInfo } returns ClientInfo(name = "Findroid", version = "1.0.0")
        every { apiClient.deviceInfo } returns DeviceInfo(id = activeDeviceId, name = "S24 Ultra")

        jellyfinApi = mockk(relaxed = true)
        every { jellyfinApi.api } returns apiClient
        every { jellyfinApi.userId } returns userId

        avatarStore = mockk(relaxed = true)
        appPreferences = mockk(relaxed = true)
        every { appPreferences.getValue(appPreferences.currentServer) } returns "server-1"
    }

    @Test
    fun `verifyJellyfinPassword accepts unhyphenated Jellyfin GUID and preserves active token`() =
        runTest {
            val capturedRequests = mutableListOf<Pair<String, String>>()
            val client =
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val req = chain.request()
                        val auth = req.header("Authorization").orEmpty()
                        capturedRequests += req.url.encodedPath to auth
                        val body =
                            when (req.url.encodedPath) {
                                "/Users/AuthenticateByName" ->
                                    """{"User":{"Id":"$unhyphenatedUserId","Name":"Davide"},"AccessToken":"temp-verify-token"}"""
                                "/Sessions/Logout" -> ""
                                else -> ""
                            }
                        Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(body.toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                    .build()

            val repo =
                UserAccountRepository(database, jellyfinApi, client, avatarStore, appPreferences)

            val result = repo.verifyJellyfinPassword(userId, "secret-pw")

            assertTrue(result.isSuccess)
            assertTrue(result.getOrThrow())
            assertEquals(
                listOf("/Users/AuthenticateByName", "/Sessions/Logout"),
                capturedRequests.map { it.first },
            )
            val verifyAuthHeader = capturedRequests[0].second
            val logoutAuthHeader = capturedRequests[1].second
            assertFalse(verifyAuthHeader.contains("DeviceId=\"$activeDeviceId\""))
            assertTrue(verifyAuthHeader.contains("$activeDeviceId-verify-"))
            assertTrue(logoutAuthHeader.contains("Token=\"temp-verify-token\""))
            coVerify(exactly = 0) { database.updateUserAccessToken(any(), any()) }
            verify(exactly = 0) { apiClient.update(any(), any(), any(), any()) }
        }

    @Test
    fun `verifyJellyfinPassword returns false on 401 without touching active session`() = runTest {
        val client =
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(401)
                        .message("Unauthorized")
                        .body("".toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

        val repo = UserAccountRepository(database, jellyfinApi, client, avatarStore, appPreferences)

        val result = repo.verifyJellyfinPassword(userId, "wrong-pw")

        assertTrue(result.isSuccess)
        assertFalse(result.getOrThrow())
        coVerify(exactly = 0) { database.updateUserAccessToken(any(), any()) }
        verify(exactly = 0) { apiClient.update(any(), any(), any(), any()) }
    }

    @Test
    fun `updateUserPassword refreshes active token when server returns unhyphenated GUID`() =
        runTest {
            val paths = mutableListOf<String>()
            var authDeviceHeader = ""
            val client =
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val req = chain.request()
                        paths += req.url.encodedPath
                        if (req.url.encodedPath == "/Users/AuthenticateByName") {
                            authDeviceHeader = req.header("Authorization").orEmpty()
                        }
                        val (code, body) =
                            when (req.url.encodedPath) {
                                "/Users/Password" -> 204 to ""
                                "/Users/AuthenticateByName" ->
                                    200 to
                                        """{"User":{"Id":"$unhyphenatedUserId","Name":"Davide"},"AccessToken":"refreshed-token-123"}"""
                                else -> 404 to ""
                            }
                        Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(code)
                            .message("OK")
                            .body(body.toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                    .build()

            val repo =
                UserAccountRepository(database, jellyfinApi, client, avatarStore, appPreferences)

            val result = repo.updateUserPassword(userId, "old-pw", "new-pw")

            assertTrue(result.isSuccess)
            assertEquals(listOf("/Users/Password", "/Users/AuthenticateByName"), paths)
            assertNotEquals("", authDeviceHeader)
            assertTrue(authDeviceHeader.contains("DeviceId=\"$activeDeviceId\""))
            coVerify(exactly = 1) { database.updateUserAccessToken(userId, "refreshed-token-123") }
            verify(exactly = 1) { apiClient.update(any(), "refreshed-token-123", any(), any()) }
        }
}
