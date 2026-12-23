package dev.jdtech.jellyfin.network

import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.StateFlow

enum class EndpointCheckStatus {
    UNKNOWN,
    CHECKING,
    REACHABLE,
    UNREACHABLE,
}

data class ServerConnectionState(
    val isOffline: Boolean = false,
    val isChecking: Boolean = false,
    val activeServerId: String? = null,
    val activeAddressId: Uuid? = null,
    val activeAddressUrl: String? = null,
    val isActiveAddressLocal: Boolean = false,
)

/** Pure KMP contract for observing and probing server connectivity from shared ViewModels. */
interface ServerConnectionMonitor {
    val state: StateFlow<ServerConnectionState>

    fun startMonitoring()

    suspend fun probeNow(): Boolean

    fun onActiveServerChanged(serverId: String)

    fun notifyConfigChanged(serverId: String? = null)

    fun onNetworkRequestFailure()

    suspend fun probeEndpoint(
        url: String,
        expectedServerId: String?,
        useCellularTimeouts: Boolean? = null,
    ): Boolean
}
