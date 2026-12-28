package dev.jdtech.jellyfin.api

import dev.jdtech.jellyfin.platform.PlatformDeviceInfo
import dev.jdtech.jellyfin.settings.domain.Constants
import okhttp3.OkHttpClient
import org.jellyfin.sdk.api.okhttp.OkHttpFactory
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo

/** Creates a desktop JVM [JellyfinApi] backed by [deviceInfo] and [OkHttpFactory]. */
fun createDesktopJellyfinApi(
    deviceInfo: PlatformDeviceInfo,
    versionName: String = "",
    requestTimeout: Long = Constants.NETWORK_DEFAULT_REQUEST_TIMEOUT,
    connectTimeout: Long = Constants.NETWORK_DEFAULT_CONNECT_TIMEOUT,
    socketTimeout: Long = Constants.NETWORK_DEFAULT_SOCKET_TIMEOUT,
    okHttpClient: OkHttpClient? = null,
): JellyfinApi =
    JellyfinApi(
        jellyfinFactory = { sharedClient ->
            createJellyfin {
                clientInfo = ClientInfo(name = deviceInfo.clientName, version = versionName)
                this.deviceInfo =
                    DeviceInfo(
                        id = deviceInfo.deviceId,
                        name = deviceInfo.deviceName,
                    )
                apiClientFactory = OkHttpFactory(sharedClient)
            }
        },
        requestTimeout = requestTimeout,
        connectTimeout = connectTimeout,
        socketTimeout = socketTimeout,
        okHttpClient = okHttpClient,
    )
