package dev.jdtech.jellyfin.api

import android.content.Context
import dev.jdtech.jellyfin.settings.domain.Constants
import okhttp3.OkHttpClient
import org.jellyfin.sdk.api.okhttp.OkHttpFactory
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo

/** Creates an Android-backed [JellyfinApi] preserving the SDK's Android device ID behavior. */
fun createAndroidJellyfinApi(
    context: Context,
    requestTimeout: Long = Constants.NETWORK_DEFAULT_REQUEST_TIMEOUT,
    connectTimeout: Long = Constants.NETWORK_DEFAULT_CONNECT_TIMEOUT,
    socketTimeout: Long = Constants.NETWORK_DEFAULT_SOCKET_TIMEOUT,
    okHttpClient: OkHttpClient? = null,
    versionName: String = "",
): JellyfinApi {
    val appContext = context.applicationContext
    val clientName =
        appContext.applicationInfo.loadLabel(appContext.packageManager).toString()
    return JellyfinApi(
        jellyfinFactory = { sharedClient ->
            createJellyfin {
                clientInfo = ClientInfo(name = clientName, version = versionName)
                this.context = appContext
                apiClientFactory = OkHttpFactory(sharedClient)
            }
        },
        requestTimeout = requestTimeout,
        connectTimeout = connectTimeout,
        socketTimeout = socketTimeout,
        okHttpClient = okHttpClient,
    )
}
