package dev.jdtech.jellyfin.desktop.account

import dev.jdtech.jellyfin.account.UserAccountRepository
import dev.jdtech.jellyfin.api.createDesktopJellyfinApi
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.desktop.screens.encodeCroppedAvatarJpeg
import dev.jdtech.jellyfin.desktop.screens.loadAndCropAvatarToJpeg
import dev.jdtech.jellyfin.models.AccountLockTimeout
import dev.jdtech.jellyfin.models.AccountLockType
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.models.ServerAddress
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.network.ServerConnectionState
import dev.jdtech.jellyfin.platform.DesktopPlatformDeviceInfo
import dev.jdtech.jellyfin.platform.DesktopPlatformPaths
import dev.jdtech.jellyfin.platform.JvmPlatformBridges
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import io.ktor.client.HttpClient
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.lang.reflect.Proxy
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopAccountSecurityViewModelsTest {
    private val testDispatcher = StandardTestDispatcher()
    private val serverId = "server-1"
    private val userId = Uuid.parse("a1b2c3d4-e5f6-4789-abcd-0123456789ef")
    private val unhyphenatedUserId = "a1b2c3d4e5f64789abcd0123456789ef"

    private lateinit var tempDir: File
    private lateinit var usersMap: MutableMap<Uuid, User>
    private lateinit var userFlows: MutableMap<Uuid, MutableStateFlow<User?>>
    private lateinit var database: ServerDatabaseDao
    private lateinit var setupRepository: SetupRepository
    private lateinit var connectionMonitor: ServerConnectionMonitor
    private lateinit var appPreferences: AppPreferences
    private lateinit var securityManager: AccountSecurityManager
    private lateinit var avatarStore: UserAvatarStore
    private lateinit var deletedUsers: MutableList<Uuid>
    private var fakeClockMs = 1_000_000L

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        JvmPlatformBridges.install()
        tempDir = Files.createTempDirectory("findroid-account-test").toFile()
        fakeClockMs = 1_000_000L
        usersMap = mutableMapOf()
        userFlows = mutableMapOf()
        deletedUsers = mutableListOf()

        val server =
            Server(
                id = serverId,
                name = "Test Jellyfin",
                currentServerAddressId = Uuid.random(),
                currentUserId = userId,
            )
        val serverAddress =
            ServerAddress(
                id = server.currentServerAddressId!!,
                serverId = serverId,
                address = "https://jellyfin.example.com",
            )
        val initialUser =
            User(
                id = userId,
                name = "David",
                serverId = serverId,
                accessToken = "active-token-123",
            )
        usersMap[userId] = initialUser
        userFlows[userId] = MutableStateFlow(initialUser)

        database =
            Proxy.newProxyInstance(
                ServerDatabaseDao::class.java.classLoader,
                arrayOf(ServerDatabaseDao::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "getServer" -> if (args?.get(0) == serverId) server else null
                    "getServerCurrentAddress" ->
                        if (args?.get(0) == serverId) serverAddress else null
                    "getServerAddressesOrdered" -> listOf(serverAddress)
                    "getUser" -> usersMap[args?.get(0) as Uuid]
                    "observeUser" -> {
                        val id = args?.get(0) as Uuid
                        userFlows.getOrPut(id) { MutableStateFlow(usersMap[id]) }
                    }
                    "updateUserSecurity" -> {
                        val id = args!![0] as Uuid
                        val current = usersMap[id] ?: return@newProxyInstance Unit
                        val updated =
                            current.copy(
                                lockType = args[1] as String,
                                lockHash = args[2] as String?,
                                lockSalt = args[3] as String?,
                                biometricEnabled = args[4] as Boolean,
                                lockTimeout = args[5] as String,
                                failedUnlockAttempts = 0,
                                lockoutUntilEpochMs = 0L,
                            )
                        usersMap[id] = updated
                        userFlows[id]?.value = updated
                        Unit
                    }
                    "updateUserLockTimeout" -> {
                        val id = args!![0] as Uuid
                        val current = usersMap[id] ?: return@newProxyInstance Unit
                        val updated = current.copy(lockTimeout = args[1] as String)
                        usersMap[id] = updated
                        userFlows[id]?.value = updated
                        Unit
                    }
                    "updateUserLockout" -> {
                        val id = args!![0] as Uuid
                        val current = usersMap[id] ?: return@newProxyInstance Unit
                        val updated =
                            current.copy(
                                failedUnlockAttempts = args[1] as Int,
                                lockoutUntilEpochMs = args[2] as Long,
                            )
                        usersMap[id] = updated
                        userFlows[id]?.value = updated
                        Unit
                    }
                    "updateUserAccessToken" -> {
                        val id = args!![0] as Uuid
                        val current = usersMap[id] ?: return@newProxyInstance Unit
                        val updated = current.copy(accessToken = args[1] as String)
                        usersMap[id] = updated
                        userFlows[id]?.value = updated
                        Unit
                    }
                    "updateUserProfile" -> {
                        val id = args!![0] as Uuid
                        val current = usersMap[id] ?: return@newProxyInstance Unit
                        val updated =
                            current.copy(
                                name = args[1] as String,
                                primaryImageTag = args[2] as String?,
                            )
                        usersMap[id] = updated
                        userFlows[id]?.value = updated
                        Unit
                    }
                    else -> null
                }
            } as ServerDatabaseDao

        setupRepository =
            Proxy.newProxyInstance(
                SetupRepository::class.java.classLoader,
                arrayOf(SetupRepository::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "getBaseUrl" -> "https://jellyfin.example.com"
                    "deleteUser" -> {
                        val id = args!![0] as Uuid
                        deletedUsers.add(id)
                        usersMap.remove(id)
                        userFlows[id]?.value = null
                        Unit
                    }
                    else -> null
                }
            } as SetupRepository

        val connState = MutableStateFlow(ServerConnectionState(isOffline = false))
        connectionMonitor =
            object : ServerConnectionMonitor {
                override val state: StateFlow<ServerConnectionState> = connState

                override fun startMonitoring() = Unit

                override suspend fun probeNow(): Boolean = true

                override fun onActiveServerChanged(serverId: String) = Unit

                override fun notifyConfigChanged(serverId: String?) = Unit

                override fun onNetworkRequestFailure() = Unit

                override suspend fun probeEndpoint(
                    url: String,
                    expectedServerId: String?,
                    useCellularTimeouts: Boolean?,
                ): Boolean = true
            }

        appPreferences = AppPreferences.inMemory()
        appPreferences.setValue(appPreferences.currentServer, serverId)
        securityManager = AccountSecurityManager(database, clock = { fakeClockMs })

        val paths = DesktopPlatformPaths("FindroidTest-${tempDir.name}")
        avatarStore =
            UserAvatarStore(
                paths = paths,
                httpClient = HttpClient(),
                database = database,
                appPreferences = appPreferences,
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
    }

    private fun createUserAccountRepository(
        authCode: Int = 200,
        passwordUpdateCode: Int = 204,
    ): UserAccountRepository {
        val okHttp =
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val (code, body) =
                        when (req.url.encodedPath) {
                            "/Users/AuthenticateByName" ->
                                authCode to
                                    if (authCode == 200) {
                                        """{"User":{"Id":"$unhyphenatedUserId","Name":"David"},"AccessToken":"temp-tok"}"""
                                    } else {
                                        ""
                                    }
                            "/Users/Password" -> passwordUpdateCode to ""
                            "/Sessions/Logout" -> 204 to ""
                            else -> 404 to ""
                        }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("Mock")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()
        val paths = DesktopPlatformPaths("FindroidTest-${tempDir.name}")
        val api =
            createDesktopJellyfinApi(
                deviceInfo = DesktopPlatformDeviceInfo(paths, "Findroid Test"),
                versionName = "1.2.1",
                requestTimeout = 5_000L,
                connectTimeout = 5_000L,
                socketTimeout = 5_000L,
                okHttpClient = okHttp,
            )
        api.api.update(baseUrl = "https://jellyfin.example.com", accessToken = "active-token-123")
        api.userId = userId
        return UserAccountRepository(database, api, okHttp, avatarStore, appPreferences)
    }

    private fun TestScope.createUnlockViewModel(
        authCode: Int = 200,
    ): DesktopAccountUnlockViewModel =
        DesktopAccountUnlockViewModel(
                database = database,
                accountSecurityManager = securityManager,
                userAccountRepository = createUserAccountRepository(authCode = authCode),
                setupRepository = setupRepository,
                userAvatarStore = avatarStore,
                serverConnectionManager = connectionMonitor,
            )
            .also { it.clock = { fakeClockMs } }

    private suspend fun TestScope.awaitUntil(
        timeoutMs: Long = 10_000L,
        predicate: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate()) {
            testScheduler.runCurrent()
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Timed out waiting for condition")
            }
            Thread.sleep(15L)
        }
        testScheduler.runCurrent()
    }

    @Test
    fun `correct 4-digit PIN unlocks account`() =
        runTest(testDispatcher) {
            securityManager.setLock(userId, AccountLockType.PIN, "2468")
            val vm = createUnlockViewModel()
            vm.initialize(usersMap[userId]!!)
            testScheduler.runCurrent()

            var received: DesktopAccountUnlockEvent? = null
            val job = backgroundScope.launch { received = vm.events.first() }
            vm.onDigitPressed(2)
            vm.onDigitPressed(4)
            vm.onDigitPressed(6)
            vm.onDigitPressed(8)

            awaitUntil { received != null }
            assertEquals(DesktopAccountUnlockEvent.Unlocked(userId), received)
            assertEquals("", vm.state.value.enteredPin)
            assertNull(vm.state.value.attemptsRemaining)
            job.cancel()
            vm.reset()
        }

    @Test
    fun `wrong PIN decrements remaining attempts and 5th attempt triggers lockout`() =
        runTest(testDispatcher) {
            securityManager.setLock(userId, AccountLockType.PIN, "1234")
            val vm = createUnlockViewModel()
            vm.initialize(usersMap[userId]!!)
            testScheduler.runCurrent()

            repeat(4) { attempt ->
                val expectedRemaining = 4 - attempt
                listOf(9, 9, 9, 9).forEach(vm::onDigitPressed)
                awaitUntil { vm.state.value.attemptsRemaining == expectedRemaining }
                assertTrue(vm.state.value.showForgotPin)
                assertEquals(expectedRemaining, vm.state.value.attemptsRemaining)
                assertEquals("", vm.state.value.enteredPin)
            }

            // 5th wrong attempt triggers 30s lockout cooldown.
            listOf(9, 9, 9, 9).forEach(vm::onDigitPressed)
            awaitUntil { vm.state.value.lockoutRemainingSeconds > 0 }
            assertTrue(vm.state.value.lockoutRemainingSeconds > 0)
            assertNull(vm.state.value.attemptsRemaining)
            vm.reset()
        }

    @Test
    fun `forgot PIN password recovery clears lock on valid password and reports error on invalid`() =
        runTest(testDispatcher) {
            securityManager.setLock(userId, AccountLockType.PIN, "4321")

            val failVm = createUnlockViewModel(authCode = 401)
            failVm.initialize(usersMap[userId]!!)
            failVm.openForgotDialog()
            failVm.verifyJellyfinPasswordAndUnlock("bad-pw")
            awaitUntil { failVm.state.value.passwordError != null }
            assertEquals(UnlockPasswordError.WRONG_PASSWORD, failVm.state.value.passwordError)
            assertTrue(usersMap[userId]!!.isLocked)

            val okVm = createUnlockViewModel(authCode = 200)
            okVm.initialize(usersMap[userId]!!)
            okVm.openForgotDialog()
            var unlocked: DesktopAccountUnlockEvent? = null
            val job = backgroundScope.launch { unlocked = okVm.events.first() }
            okVm.verifyJellyfinPasswordAndUnlock("good-pw")
            awaitUntil { !usersMap[userId]!!.isLocked && unlocked != null }
            assertFalse(usersMap[userId]!!.isLocked)
            assertEquals(DesktopAccountUnlockEvent.Unlocked(userId), unlocked)
            job.cancel()
            failVm.reset()
            okVm.reset()
        }

    @Test
    fun `account management configures PIN, timeout, and 2-step password change`() =
        runTest(testDispatcher) {
            val vm =
                DesktopAccountManagementViewModel(
                    database = database,
                    userAccountRepository = createUserAccountRepository(),
                    accountSecurityManager = securityManager,
                    setupRepository = setupRepository,
                    userAvatarStore = avatarStore,
                    appPreferences = appPreferences,
                    serverConnectionManager = connectionMonitor,
                )
            vm.load(userId)
            advanceUntilIdle()

            vm.setPin("1357")
            awaitUntil { usersMap[userId]!!.isLocked }
            assertTrue(usersMap[userId]!!.isLocked)

            vm.setLockTimeout(AccountLockTimeout.FIVE_MINUTES)
            awaitUntil {
                usersMap[userId]!!.resolvedLockTimeout == AccountLockTimeout.FIVE_MINUTES
            }
            assertEquals(AccountLockTimeout.FIVE_MINUTES, usersMap[userId]!!.resolvedLockTimeout)

            vm.verifyCurrentPassword("current-pw")
            awaitUntil { vm.state.value.passwordStep == 2 }
            assertEquals(2, vm.state.value.passwordStep)

            vm.changePassword("", "")
            assertEquals(AccountPasswordError.EMPTY, vm.state.value.passwordError)

            vm.changePassword("new-pw", "different")
            assertEquals(AccountPasswordError.MISMATCH, vm.state.value.passwordError)

            var passwordEvent: DesktopAccountManagementEvent? = null
            val job = backgroundScope.launch { passwordEvent = vm.events.first() }
            vm.changePassword("new-pw", "new-pw")
            awaitUntil { vm.state.value.passwordStep == 1 && passwordEvent != null }
            assertEquals(1, vm.state.value.passwordStep)
            assertEquals(DesktopAccountManagementEvent.PasswordUpdated, passwordEvent)
            job.cancel()

            vm.disablePin()
            awaitUntil { !usersMap[userId]!!.isLocked }
            assertFalse(usersMap[userId]!!.isLocked)
        }

    @Test
    fun `avatar cropper produces a square JPEG within max size bounds`() {
        val rect = BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB)
        val g = rect.createGraphics()
        g.color = Color.BLUE
        g.fillRect(0, 0, 800, 400)
        g.dispose()

        val jpegBytes = encodeCroppedAvatarJpeg(rect, maxSizePx = 256)
        assertTrue(jpegBytes.isNotEmpty())
        val decoded = ImageIO.read(jpegBytes.inputStream())
        assertNotNull(decoded)
        assertEquals(256, decoded.width)
        assertEquals(256, decoded.height)

        val tempFile = File(tempDir, "sample.png")
        ImageIO.write(rect, "png", tempFile)
        val fromFile = loadAndCropAvatarToJpeg(tempFile, maxSizePx = 512)
        assertNotNull(fromFile)
        val decodedFile = ImageIO.read(fromFile!!.inputStream())
        assertEquals(400, decodedFile.width)
        assertEquals(400, decodedFile.height)
    }
}
