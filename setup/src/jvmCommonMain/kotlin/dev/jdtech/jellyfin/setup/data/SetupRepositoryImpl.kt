package dev.jdtech.jellyfin.setup.data

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.cache.HomeCacheStore
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.cache.ensureUserAvatar
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.BrandingInfo
import dev.jdtech.jellyfin.models.DiscoveredServer
import dev.jdtech.jellyfin.models.ExceptionUiText
import dev.jdtech.jellyfin.models.ExceptionUiTexts
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.models.ServerAddress
import dev.jdtech.jellyfin.models.ServerWithAddresses
import dev.jdtech.jellyfin.models.UiText
import dev.jdtech.jellyfin.models.UiTextKey
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.setup.domain.SetupQuickConnectResult
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.discovery.RecommendedServerInfo
import org.jellyfin.sdk.discovery.RecommendedServerInfoScore
import org.jellyfin.sdk.discovery.RecommendedServerIssue
import org.jellyfin.sdk.model.api.AuthenticateUserByName
import org.jellyfin.sdk.model.api.AuthenticationResult
import org.jellyfin.sdk.model.api.QuickConnectDto

class SetupRepositoryImpl(
    private val jellyfinApi: JellyfinApi,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
    private val userAvatarStore: UserAvatarStore,
    private val homeCacheStore: HomeCacheStore,
    private val serverConnectionManager: ServerConnectionMonitor,
    private val accountSecurityManager: AccountSecurityManager,
) : SetupRepository {
    override fun discoverServers(): Flow<DiscoveredServer> {
        return jellyfinApi.jellyfin.discovery.discoverLocalServers().map {
            DiscoveredServer(id = it.id, name = it.name, address = it.address)
        }
    }

    override suspend fun getServers(): List<ServerWithAddresses> {
        return database.getServersWithAddresses()
    }

    override suspend fun getCurrentServer(): Server? {
        return appPreferences.getValue(appPreferences.currentServer)?.let { id ->
            database.getServer(id)
        }
    }

    override suspend fun deleteServer(serverId: String) {
        database.deleteServer(serverId)
        serverConnectionManager.notifyConfigChanged(serverId)
    }

    override suspend fun getIsQuickConnectEnabled(): Boolean =
        withContext(Dispatchers.IO) {
            jellyfinApi.authenticationApi.getQuickConnectEnabled().content
        }

    override suspend fun initiateQuickConnect(): SetupQuickConnectResult =
        withContext(Dispatchers.IO) {
            val result = jellyfinApi.authenticationApi.initiateQuickConnect().content
            SetupQuickConnectResult(
                secret = result.secret,
                code = result.code,
                authenticated = result.authenticated,
            )
        }

    override suspend fun getQuickConnectState(secret: String): SetupQuickConnectResult =
        withContext(Dispatchers.IO) {
            val result = jellyfinApi.authenticationApi.getQuickConnectState(secret).content
            SetupQuickConnectResult(
                secret = result.secret,
                code = result.code,
                authenticated = result.authenticated,
            )
        }

    override suspend fun verifyServerId(address: String): String? =
        withContext(Dispatchers.IO) {
            val tempApi =
                JellyfinApi(
                    jellyfinFactory = {
                        org.jellyfin.sdk.createJellyfin {
                            clientInfo = jellyfinApi.api.clientInfo
                            deviceInfo = jellyfinApi.api.deviceInfo
                            apiClientFactory = org.jellyfin.sdk.api.okhttp.OkHttpFactory(it)
                        }
                    },
                )
            tempApi.api.update(baseUrl = address)
            tempApi.systemApi.getPublicSystemInfo().content.id
        }

    override suspend fun updateActiveBaseUrl(address: String) {
        jellyfinApi.api.update(baseUrl = address)
    }

    override suspend fun setCurrentServer(serverId: String): Boolean {
        val serverWithAddressAndUser =
            database.getServerWithAddressAndUser(serverId) ?: return false
        val serverAddress = serverWithAddressAndUser.address ?: return false
        val user = serverWithAddressAndUser.user
        val isSwitchingSession =
            jellyfinApi.userId != null &&
                (jellyfinApi.api.baseUrl != serverAddress.address || jellyfinApi.userId != user?.id)

        if (isSwitchingSession) {
            jellyfinApi.runBeforeSessionSwitch()
        }

        jellyfinApi.apply {
            api.update(baseUrl = serverAddress.address, accessToken = user?.accessToken)
            userId = user?.id
        }
        homeCacheStore.setActiveKey(serverId, user?.id)
        serverConnectionManager.onActiveServerChanged(serverId)

        if (isSwitchingSession) {
            jellyfinApi.notifySessionChanged()
        }
        return true
    }

    override suspend fun addServer(address: String): Server {
        // Check if address is not blank
        if (address.isBlank()) {
            throw ExceptionUiText(
                UiText.StringKey(UiTextKey.ADD_SERVER_ERROR_EMPTY_ADDRESS),
            )
        }

        val candidates = jellyfinApi.jellyfin.discovery.getAddressCandidates(address)
        val recommended =
            jellyfinApi.jellyfin.discovery.getRecommendedServers(
                candidates,
                RecommendedServerInfoScore.OK,
            )
        val goodServers = mutableListOf<RecommendedServerInfo>()
        val okServers = mutableListOf<RecommendedServerInfo>()

        for (recommendedServerInfo in recommended) {
            when (recommendedServerInfo.score) {
                RecommendedServerInfoScore.GREAT -> {
                    return saveServerInDatabase(recommendedServerInfo)
                }
                RecommendedServerInfoScore.GOOD -> goodServers.add(recommendedServerInfo)
                RecommendedServerInfoScore.OK -> okServers.add(recommendedServerInfo)
                RecommendedServerInfoScore.BAD -> Unit
            }
        }

        when {
            goodServers.isNotEmpty() -> {
                return saveServerInDatabase(goodServers.first())
            }
            okServers.isNotEmpty() -> {
                val okServer = okServers.first()
                throw ExceptionUiTexts(createIssuesString(okServer))
            }
            else -> {
                throw ExceptionUiText(
                    UiText.StringKey(UiTextKey.ADD_SERVER_ERROR_NOT_FOUND),
                )
            }
        }
    }

    private suspend fun saveServerInDatabase(recommendedServerInfo: RecommendedServerInfo): Server {
        val serverInfo =
            recommendedServerInfo.systemInfo.getOrNull()
                ?: throw ExceptionUiText(
                    UiText.StringKey(UiTextKey.ADD_SERVER_ERROR_NO_ID),
                )

        Logger.d("SetupRepository", "Connecting to server: ${serverInfo.serverName}")

        val serverInDatabase = database.getServer(serverInfo.id!!)

        // Check if server is already in the database
        // If so only add a new address to that server if it's different
        val server =
            if (serverInDatabase != null) {
                val addresses = database.getServerWithAddresses(serverInDatabase.id).addresses
                // If address is not in database, add it
                if (addresses.none { it.address == recommendedServerInfo.address }) {
                    val serverAddress =
                        ServerAddress(
                            id = Uuid.random(),
                            serverId = serverInDatabase.id,
                            address = recommendedServerInfo.address,
                        )

                    database.insertServerAddress(serverAddress)
                }
                serverInDatabase
            } else {
                val serverAddress =
                    ServerAddress(
                        id = Uuid.random(),
                        serverId = serverInfo.id!!,
                        address = recommendedServerInfo.address,
                    )

                val server =
                    Server(
                        id = serverInfo.id!!,
                        name = serverInfo.serverName!!,
                        currentServerAddressId = serverAddress.id,
                        currentUserId = null,
                    )

                database.insertServer(server)
                database.insertServerAddress(serverAddress)
                server
            }

        jellyfinApi.apply {
            api.update(baseUrl = recommendedServerInfo.address, accessToken = null)
        }

        return server
    }

    /**
     * Create a presentable string of issues with a server
     *
     * @param server The server with issues
     * @return A presentable string of issues separated with \n
     */
    private fun createIssuesString(server: RecommendedServerInfo): Collection<UiText> {
        return server.issues.map {
            when (it) {
                is RecommendedServerIssue.OutdatedServerVersion -> {
                    UiText.StringKey(UiTextKey.ADD_SERVER_ERROR_OUTDATED, it.version)
                }
                is RecommendedServerIssue.InvalidProductName -> {
                    UiText.StringKey(
                        UiTextKey.ADD_SERVER_ERROR_NOT_JELLYFIN,
                        it.productName ?: "",
                    )
                }
                is RecommendedServerIssue.UnsupportedServerVersion -> {
                    UiText.StringKey(UiTextKey.ADD_SERVER_ERROR_VERSION, it.version)
                }
                is RecommendedServerIssue.SlowResponse -> {
                    UiText.StringKey(UiTextKey.ADD_SERVER_ERROR_SLOW, it.responseTime)
                }
                else -> {
                    UiText.StringKey(UiTextKey.UNKNOWN_ERROR)
                }
            }
        }
    }

    override suspend fun loadDisclaimer(): String? =
        withContext(Dispatchers.IO) {
            jellyfinApi.brandingApi.getBrandingOptions().content.loginDisclaimer
        }

    override suspend fun loadBrandingInfo(): BrandingInfo =
        withContext(Dispatchers.IO) {
            val baseUrl = getBaseUrl()
            BrandingInfo(splashscreenUrl = "$baseUrl/Branding/Splashscreen")
        }

    override suspend fun login(username: String, password: String) {
        withContext(Dispatchers.IO) {
            val authenticationResult by
                jellyfinApi.authenticationApi.authenticateUserByName(
                    data = AuthenticateUserByName(username = username, pw = password),
                )

            saveAuthenticationResult(authenticationResult)
        }
    }

    override suspend fun loginWithSecret(secret: String) {
        withContext(Dispatchers.IO) {
            val authenticationResult by
                jellyfinApi.authenticationApi.authenticateWithQuickConnect(
                    data = QuickConnectDto(secret = secret),
                )

            saveAuthenticationResult(authenticationResult)
        }
    }

    private suspend fun saveAuthenticationResult(authenticationResult: AuthenticationResult) {
        val authUserId = authenticationResult.user!!.id.toKotlinUuid()
        val existing = database.getUser(authUserId)
        val user =
            User(
                id = authUserId,
                name = authenticationResult.user!!.name!!,
                serverId = authenticationResult.serverId!!,
                accessToken = authenticationResult.accessToken!!,
                primaryImageTag = authenticationResult.user?.primaryImageTag,
                lockType =
                    existing?.lockType ?: dev.jdtech.jellyfin.models.AccountLockType.NONE.name,
                lockHash = existing?.lockHash,
                lockSalt = existing?.lockSalt,
                biometricEnabled = existing?.biometricEnabled ?: false,
                lockTimeout =
                    existing?.lockTimeout
                        ?: dev.jdtech.jellyfin.models.AccountLockTimeout.IMMEDIATE.name,
                failedUnlockAttempts = existing?.failedUnlockAttempts ?: 0,
                lockoutUntilEpochMs = existing?.lockoutUntilEpochMs ?: 0L,
            )

        val isSwitchingUser = jellyfinApi.userId != null && jellyfinApi.userId != user.id
        if (isSwitchingUser) {
            jellyfinApi.runBeforeSessionSwitch()
        }

        accountSecurityManager.switchUnlockedUser(user.id)
        database.insertUser(user)
        database.updateServerCurrentUser(authenticationResult.serverId!!, user.id)

        jellyfinApi.apply {
            api.update(accessToken = authenticationResult.accessToken)
            userId = authenticationResult.user?.id?.toKotlinUuid()
        }
        homeCacheStore.setActiveKey(authenticationResult.serverId!!, user.id)

        if (isSwitchingUser) {
            jellyfinApi.notifySessionChanged()
        }

        runCatching {
            userAvatarStore.ensureUserAvatar(
                userId = user.id,
                baseUrl = jellyfinApi.api.baseUrl.orEmpty(),
                serverTag = user.primaryImageTag,
                accessToken = user.accessToken,
            )
        }
    }

    override suspend fun getUsers(serverId: String): List<User> {
        return database.getUsers(serverId)
    }

    override suspend fun getPublicUsers(serverId: String): List<User> =
        withContext(Dispatchers.IO) {
            jellyfinApi.userApi.getPublicUsers().content.mapNotNull {
                User(
                    id = it.id.toKotlinUuid(),
                    name = it.name ?: return@mapNotNull null,
                    serverId = serverId,
                    primaryImageTag = it.primaryImageTag,
                )
            }
        }

    override suspend fun getCurrentUser(): User? {
        val currentServer = getCurrentServer() ?: return null
        return database.getServerCurrentUser(currentServer.id)
    }

    override suspend fun deleteUser(userId: Uuid) {
        database.deleteUserAndClearServer(userId)
        userAvatarStore.clearUserAvatar(userId)
        if (jellyfinApi.userId == userId) {
            jellyfinApi.apply {
                api.update(accessToken = null)
                this.userId = null
            }
        }
    }

    override suspend fun setCurrentUser(userId: Uuid): Boolean {
        val server = getCurrentServer() ?: return false
        val user = database.getUser(userId) ?: return false
        if (user.serverId != server.id) return false
        val isSwitchingUser = jellyfinApi.userId != null && jellyfinApi.userId != user.id

        if (isSwitchingUser) {
            jellyfinApi.runBeforeSessionSwitch()
        }

        server.currentUserId = user.id
        database.updateServer(server)

        jellyfinApi.apply {
            api.update(accessToken = user.accessToken)
            this.userId = user.id
        }
        homeCacheStore.setActiveKey(server.id, user.id)

        if (isSwitchingUser) {
            jellyfinApi.notifySessionChanged()
        }
        return true
    }

    override suspend fun setCurrentAddress(addressId: Uuid) {
        val server = getCurrentServer() ?: return
        val address = database.getAddress(id = addressId)
        if (address.serverId != server.id) {
            return
        }
        server.currentServerAddressId = address.id
        database.updateServer(server)
        jellyfinApi.apply { api.update(baseUrl = address.address) }
        serverConnectionManager.notifyConfigChanged(server.id)
    }

    override fun getBaseUrl(): String = jellyfinApi.api.baseUrl.orEmpty()
}
