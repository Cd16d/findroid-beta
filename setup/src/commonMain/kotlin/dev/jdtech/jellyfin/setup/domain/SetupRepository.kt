package dev.jdtech.jellyfin.setup.domain

import dev.jdtech.jellyfin.models.BrandingInfo
import dev.jdtech.jellyfin.models.DiscoveredServer
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.models.ServerWithAddresses
import dev.jdtech.jellyfin.models.User
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

/** Pure KMP snapshot of a Jellyfin Quick Connect initiation/polling response. */
data class SetupQuickConnectResult(
    val secret: String,
    val code: String,
    val authenticated: Boolean,
)

interface SetupRepository {
    fun discoverServers(): Flow<DiscoveredServer>

    suspend fun getServers(): List<ServerWithAddresses>

    suspend fun getCurrentServer(): Server?

    suspend fun deleteServer(serverId: String)

    suspend fun getIsQuickConnectEnabled(): Boolean

    suspend fun initiateQuickConnect(): SetupQuickConnectResult

    suspend fun getQuickConnectState(secret: String): SetupQuickConnectResult

    suspend fun setCurrentServer(serverId: String): Boolean

    suspend fun addServer(address: String): Server

    suspend fun verifyServerId(address: String): String? = null

    suspend fun updateActiveBaseUrl(address: String) = Unit

    suspend fun loadDisclaimer(): String?

    suspend fun loadBrandingInfo(): BrandingInfo?

    suspend fun login(username: String, password: String)

    suspend fun loginWithSecret(secret: String)

    suspend fun getUsers(serverId: String): List<User>

    suspend fun getPublicUsers(serverId: String): List<User>

    suspend fun getCurrentUser(): User?

    suspend fun deleteUser(userId: Uuid)

    suspend fun setCurrentUser(userId: Uuid): Boolean

    suspend fun setCurrentAddress(addressId: Uuid)

    fun getBaseUrl(): String
}
