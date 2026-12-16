package dev.jdtech.jellyfin.player.cast

import androidx.mediarouter.media.MediaRouter
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.di.ApplicationScope
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.player.cast.models.CastConnectionState
import dev.jdtech.jellyfin.player.cast.models.Device
import dev.jdtech.jellyfin.player.cast.models.JellyfinSessionDevice
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Coordinates both Jellyfin remote sessions (available on all builds/protocols) and Google Cast
 * devices (available on proprietary builds with HTTPS) behind [CastSessionManager].
 */
@Singleton
class UnifiedCastSessionManager
@Inject
constructor(
    private val googleCastDelegate: GoogleCastSessionDelegate,
    private val jellyfinSessionController: JellyfinSessionController,
    private val jellyfinApi: JellyfinApi,
    private val serverConnectionManager: ServerConnectionManager,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : CastSessionManager {

    override val isSupported: Boolean
        get() = true

    override val isCastReady: StateFlow<Boolean> = googleCastDelegate.isCastReady

    private val _isCastAvailable = MutableStateFlow(computeAvailability())
    override val isCastAvailable: StateFlow<Boolean> = _isCastAvailable.asStateFlow()

    override val connectionState: StateFlow<CastConnectionState> =
        combine(
                jellyfinSessionController.connectionState,
                googleCastDelegate.connectionState,
            ) { jfState, gcState ->
                when {
                    jfState != CastConnectionState.DISCONNECTED -> jfState
                    else -> gcState
                }
            }
            .stateIn(
                scope = appScope,
                started = SharingStarted.Eagerly,
                initialValue = CastConnectionState.DISCONNECTED,
            )

    override val connectedDevice: StateFlow<Device?> =
        combine(
                jellyfinSessionController.connectedDevice,
                googleCastDelegate.connectedDevice,
            ) { jfDevice, gcDevice ->
                jfDevice ?: gcDevice
            }
            .stateIn(
                scope = appScope,
                started = SharingStarted.Eagerly,
                initialValue = null,
            )

    override val availableDevices: StateFlow<List<Device>> =
        combine(
                jellyfinSessionController.availableDevices,
                googleCastDelegate.isCastAvailable,
                googleCastDelegate.availableDevices,
            ) { jfDevices, isGoogleCastAvailable, gcDevices ->
                val castList = if (isGoogleCastAvailable) gcDevices else emptyList()
                jfDevices + castList
            }
            .stateIn(
                scope = appScope,
                started = SharingStarted.Eagerly,
                initialValue = emptyList(),
            )

    init {
        if (_isCastAvailable.value) {
            jellyfinSessionController.refreshNow()
        }
        appScope.launch {
            serverConnectionManager.state.collect {
                val available = computeAvailability()
                val becameAvailable = available && !_isCastAvailable.value
                _isCastAvailable.value = available
                if (becameAvailable) {
                    jellyfinSessionController.refreshNow()
                }
            }
        }
        appScope.launch {
            jellyfinApi.sessionChanges.collect {
                val available = computeAvailability()
                _isCastAvailable.value = available
                if (available) {
                    jellyfinSessionController.refreshNow()
                }
            }
        }
    }

    private fun computeAvailability(): Boolean =
        !serverConnectionManager.state.value.isOffline &&
            !jellyfinApi.api.accessToken.isNullOrBlank()

    override fun init() {
        googleCastDelegate.init()
    }

    override fun updateDiscovery(flags: Int) {
        googleCastDelegate.updateDiscovery(flags)
    }

    override fun setDeviceSheetVisible(visible: Boolean) {
        jellyfinSessionController.setSheetVisible(visible)
        val flags =
            if (visible) MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
            else MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY
        if (googleCastDelegate.isCastAvailable.value) {
            googleCastDelegate.updateDiscovery(flags)
        }
    }

    override fun resolveCastBaseUrl(): String? = googleCastDelegate.resolveCastBaseUrl()

    override fun connect(device: Device) {
        when (device) {
            is JellyfinSessionDevice -> {
                if (googleCastDelegate.connectionState.value != CastConnectionState.DISCONNECTED) {
                    googleCastDelegate.disconnect()
                }
                jellyfinSessionController.connect(device)
            }
            else -> {
                if (
                    jellyfinSessionController.connectionState.value !=
                        CastConnectionState.DISCONNECTED
                ) {
                    jellyfinSessionController.disconnect()
                }
                googleCastDelegate.connect(device)
            }
        }
    }

    override fun disconnect() {
        if (jellyfinSessionController.connectionState.value != CastConnectionState.DISCONNECTED) {
            jellyfinSessionController.disconnect()
        }
        if (googleCastDelegate.connectionState.value != CastConnectionState.DISCONNECTED) {
            googleCastDelegate.disconnect()
        }
    }

    override fun release() {
        googleCastDelegate.release()
    }
}
