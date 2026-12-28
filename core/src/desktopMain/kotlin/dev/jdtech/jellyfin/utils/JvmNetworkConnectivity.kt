package dev.jdtech.jellyfin.utils

import java.net.NetworkInterface
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Desktop JVM [NetworkConnectivity] inspecting active network interfaces periodically. */
class JvmNetworkConnectivity : NetworkConnectivity {
    private fun activeInterfaces(): List<NetworkInterface> = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter {
            it.isUp && !it.isLoopback && !it.isVirtual
        }
    }
        .getOrDefault(emptyList())

    override fun isOnline(): Boolean =
        activeInterfaces().any { iface ->
            iface.inetAddresses.toList().any { !it.isLoopbackAddress }
        }

    override fun canReachLocalNetwork(): Boolean = isOnline()

    override fun observeNetworkChanges(): Flow<Unit> = flow {
        while (true) {
            emit(isOnline())
            delay(POLL_INTERVAL_MS)
        }
    }
        .distinctUntilChanged()
        .map {}

    override fun isMetered(): Boolean = false

    override fun isRoaming(): Boolean = false

    override fun isMobileNetwork(): Boolean = false

    private companion object {
        const val POLL_INTERVAL_MS = 10_000L
    }
}
