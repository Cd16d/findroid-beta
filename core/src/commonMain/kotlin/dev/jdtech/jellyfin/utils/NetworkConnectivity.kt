package dev.jdtech.jellyfin.utils

import kotlinx.coroutines.flow.Flow

/** Reports whether the device currently has network connectivity. */
interface NetworkConnectivity {
    /** True when there is an active network capable of reaching the internet or local LAN/VPN. */
    fun isOnline(): Boolean

    /** True when the active network transport is Wi-Fi, Ethernet, or VPN. */
    fun canReachLocalNetwork(): Boolean

    /** Emits whenever the default network is gained, lost, or changes transport capabilities. */
    fun observeNetworkChanges(): Flow<Unit>

    /** True when the active network is metered; returns false if capabilities are unknown. */
    fun isMetered(): Boolean

    /** True when the active network is roaming; returns false if capabilities are unknown. */
    fun isRoaming(): Boolean

    /** True when the active network uses cellular transport without Wi-Fi or Ethernet. */
    fun isMobileNetwork(): Boolean = false
}
