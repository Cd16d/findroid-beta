package dev.jdtech.jellyfin.desktop.account

import dev.jdtech.jellyfin.account.UserAccountRepository
import dev.jdtech.jellyfin.api.createDesktopJellyfinApi
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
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
import java.io.File
import java.lang.reflect.Proxy
import java.nio.file.Files
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopBiometricAuthenticatorTest {
    private val testDispatcher = StandardTestDispatcher()
    private val serverId = "server-1"
    private val userId = Uuid.parse("b1b2c3d4-e5f6-4789-abcd-0123456789ef")

    private lateinit var tempDir: File
    private lateinit var usersMap: MutableMap<Uuid, User>
    private lateinit var userFlows: MutableMap<Uuid, MutableStateFlow<User?>>
    private lateinit var database: ServerDatabaseDao
    private lateinit var setupRepository: SetupRepository
    private lateinit var connectionMonitor: ServerConnectionMonitor
    private lateinit var appPreferences: AppPreferences
    private lateinit var securityManager: AccountSecurityManager
    private lateinit var avatarStore: UserAvatarStore
    private lateinit var userAccountRepository: UserAccountRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        JvmPlatformBridges.install()
        tempDir = Files.createTempDirectory("findroid-biometric-test").toFile()
        usersMap = mutableMapOf()
        userFlows = mutableMapOf()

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
        val initialUser = User(id = userId, name = "David", serverId = serverId)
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
                    "updateUserBiometric" -> {
                        val id = args!![0] as Uuid
                        val current = usersMap[id] ?: return@newProxyInstance Unit
                        val updated = current.copy(biometricEnabled = args[1] as Boolean)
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
                    else -> null
                }
            } as ServerDatabaseDao

        setupRepository =
            Proxy.newProxyInstance(
                SetupRepository::class.java.classLoader,
                arrayOf(SetupRepository::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getBaseUrl" -> "https://jellyfin.example.com"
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
        securityManager = AccountSecurityManager(database, clock = { 1_000_000L })
        val paths = DesktopPlatformPaths("FindroidBioTest-${tempDir.name}")
        avatarStore =
            UserAvatarStore(
                paths = paths,
                httpClient = HttpClient(),
                database = database,
                appPreferences = appPreferences,
            )
        val okHttp = OkHttpClient()
        val api =
            createDesktopJellyfinApi(
                deviceInfo = DesktopPlatformDeviceInfo(paths, "Findroid Test"),
                versionName = "1.2.1",
                requestTimeout = 5_000L,
                connectTimeout = 5_000L,
                socketTimeout = 5_000L,
                okHttpClient = okHttp,
            )
        api.api.update(baseUrl = "https://jellyfin.example.com", accessToken = "token")
        api.userId = userId
        userAccountRepository =
            UserAccountRepository(database, api, okHttp, avatarStore, appPreferences)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
    }

    private fun createUnlockViewModel(
        available: Boolean = true,
        result: BiometricVerifyResult = BiometricVerifyResult.VERIFIED,
    ): DesktopAccountUnlockViewModel =
        DesktopAccountUnlockViewModel(
            database = database,
            accountSecurityManager = securityManager,
            userAccountRepository = userAccountRepository,
            setupRepository = setupRepository,
            userAvatarStore = avatarStore,
            serverConnectionManager = connectionMonitor,
            biometricAvailabilityProvider = { available },
            biometricAuthenticator = { result },
        )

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
    fun `parseAvailabilityOutput handles all WinRT availability enum values`() {
        assertTrue(DesktopBiometricAuthenticator.parseAvailabilityOutput("Available"))
        assertTrue(DesktopBiometricAuthenticator.parseAvailabilityOutput("\r\n  available  \n"))
        assertTrue(DesktopBiometricAuthenticator.parseAvailabilityOutput("warning\nAvailable\n"))
        assertFalse(DesktopBiometricAuthenticator.parseAvailabilityOutput("DeviceNotPresent"))
        assertFalse(DesktopBiometricAuthenticator.parseAvailabilityOutput("NotConfiguredForUser"))
        assertFalse(DesktopBiometricAuthenticator.parseAvailabilityOutput("DisabledByPolicy"))
        assertFalse(DesktopBiometricAuthenticator.parseAvailabilityOutput("DeviceBusy"))
        assertFalse(DesktopBiometricAuthenticator.parseAvailabilityOutput(""))
        assertFalse(DesktopBiometricAuthenticator.parseAvailabilityOutput("   \n\t  "))
    }

    @Test
    fun `parseVerificationOutput handles all WinRT verification outcomes`() {
        assertEquals(
            BiometricVerifyResult.VERIFIED,
            DesktopBiometricAuthenticator.parseVerificationOutput("Verified"),
        )
        assertEquals(
            BiometricVerifyResult.VERIFIED,
            DesktopBiometricAuthenticator.parseVerificationOutput("info\n  verified \r\n"),
        )
        assertEquals(
            BiometricVerifyResult.CANCELED,
            DesktopBiometricAuthenticator.parseVerificationOutput("Canceled"),
        )
        assertEquals(
            BiometricVerifyResult.NOT_AVAILABLE,
            DesktopBiometricAuthenticator.parseVerificationOutput("DeviceNotPresent"),
        )
        assertEquals(
            BiometricVerifyResult.NOT_AVAILABLE,
            DesktopBiometricAuthenticator.parseVerificationOutput("NotConfiguredForUser"),
        )
        assertEquals(
            BiometricVerifyResult.NOT_AVAILABLE,
            DesktopBiometricAuthenticator.parseVerificationOutput("DisabledByPolicy"),
        )
        assertEquals(
            BiometricVerifyResult.FAILED,
            DesktopBiometricAuthenticator.parseVerificationOutput("RetriesExhausted"),
        )
        assertEquals(
            BiometricVerifyResult.FAILED,
            DesktopBiometricAuthenticator.parseVerificationOutput("UnknownStatus"),
        )
        assertEquals(
            BiometricVerifyResult.FAILED,
            DesktopBiometricAuthenticator.parseVerificationOutput("   "),
        )
    }

    @Test
    fun `triggerBiometricUnlock emits Unlocked on success`() =
        runTest(testDispatcher) {
            securityManager.setLock(userId, AccountLockType.PIN, "1234", biometricEnabled = true)
            val vm =
                createUnlockViewModel(available = true, result = BiometricVerifyResult.VERIFIED)
            vm.initialize(usersMap[userId]!!)
            awaitUntil { vm.state.value.isBiometricAvailable }

            var received: DesktopAccountUnlockEvent? = null
            val job = backgroundScope.launch { received = vm.events.first() }
            vm.triggerBiometricUnlock("Verify identity")

            awaitUntil { received != null && !vm.state.value.isBiometricInProgress }
            assertEquals(DesktopAccountUnlockEvent.Unlocked(userId), received)
            assertFalse(vm.state.value.biometricError)
            assertTrue(securityManager.isUserUnlocked(userId))
            job.cancel()
            vm.reset()
        }

    @Test
    fun `triggerBiometricUnlock sets error on failure and clears availability when unavailable`() =
        runTest(testDispatcher) {
            securityManager.setLock(userId, AccountLockType.PIN, "1234", biometricEnabled = true)

            val failVm =
                createUnlockViewModel(available = true, result = BiometricVerifyResult.FAILED)
            failVm.initialize(usersMap[userId]!!)
            awaitUntil { failVm.state.value.isBiometricAvailable }
            failVm.triggerBiometricUnlock("Verify identity")
            awaitUntil {
                failVm.state.value.biometricError && !failVm.state.value.isBiometricInProgress
            }
            assertTrue(failVm.state.value.biometricError)
            assertTrue(failVm.state.value.isBiometricAvailable)
            failVm.reset()

            val unavailableVm =
                createUnlockViewModel(
                    available = true,
                    result = BiometricVerifyResult.NOT_AVAILABLE,
                )
            unavailableVm.initialize(usersMap[userId]!!)
            awaitUntil { unavailableVm.state.value.isBiometricAvailable }
            unavailableVm.triggerBiometricUnlock("Verify identity")
            awaitUntil {
                !unavailableVm.state.value.isBiometricAvailable &&
                    !unavailableVm.state.value.isBiometricInProgress
            }
            assertFalse(unavailableVm.state.value.isBiometricAvailable)
            assertFalse(unavailableVm.state.value.biometricError)
            unavailableVm.reset()
        }
}
