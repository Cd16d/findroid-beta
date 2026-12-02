package dev.jdtech.jellyfin.api

import android.content.Context
import dev.jdtech.jellyfin.data.BuildConfig
import dev.jdtech.jellyfin.settings.domain.Constants
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import org.jellyfin.sdk.api.client.HttpClientOptions
import org.jellyfin.sdk.api.client.extensions.authenticationApi
import org.jellyfin.sdk.api.client.extensions.brandingApi
import org.jellyfin.sdk.api.client.extensions.deviceApi
import org.jellyfin.sdk.api.client.extensions.filterApi
import org.jellyfin.sdk.api.client.extensions.genreApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.mediaSegmentApi
import org.jellyfin.sdk.api.client.extensions.searchApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.showApi
import org.jellyfin.sdk.api.client.extensions.studioApi
import org.jellyfin.sdk.api.client.extensions.suggestionApi
import org.jellyfin.sdk.api.client.extensions.syncPlayApi
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.api.client.extensions.trickPlayApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.api.client.extensions.userDataApi
import org.jellyfin.sdk.api.client.extensions.userViewApi
import org.jellyfin.sdk.api.client.extensions.videoApi
import org.jellyfin.sdk.api.client.extensions.yearApi
import org.jellyfin.sdk.api.okhttp.OkHttpFactory
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import timber.log.Timber

/**
 * Jellyfin API class using org.jellyfin.sdk:jellyfin-platform-android
 *
 * @param androidContext The context
 * @param requestTimeout The HTTP request timeout in milliseconds
 * @param connectTimeout The HTTP connect timeout in milliseconds
 * @param socketTimeout The socket timeout in milliseconds
 * @param okHttpClient Optional shared [OkHttpClient] instance
 * @constructor Creates a new [JellyfinApi] instance
 */
class JellyfinApi(
    androidContext: Context,
    requestTimeout: Long = Constants.NETWORK_DEFAULT_REQUEST_TIMEOUT,
    connectTimeout: Long = Constants.NETWORK_DEFAULT_CONNECT_TIMEOUT,
    socketTimeout: Long = Constants.NETWORK_DEFAULT_SOCKET_TIMEOUT,
    okHttpClient: OkHttpClient? = null,
) {
    private val sharedOkHttpClient: OkHttpClient = okHttpClient ?: OkHttpClient()

    val jellyfin = createJellyfin {
        clientInfo =
            ClientInfo(
                name =
                    androidContext.applicationInfo
                        .loadLabel(androidContext.packageManager)
                        .toString(),
                version = BuildConfig.VERSION_NAME,
            )
        context = androidContext
        apiClientFactory = OkHttpFactory(sharedOkHttpClient)
    }
    val api =
        jellyfin.createApi(
            httpClientOptions =
                HttpClientOptions(
                    requestTimeout = requestTimeout.toDuration(DurationUnit.MILLISECONDS),
                    connectTimeout = connectTimeout.toDuration(DurationUnit.MILLISECONDS),
                    socketTimeout = socketTimeout.toDuration(DurationUnit.MILLISECONDS),
                ),
        )
    val webSocket: JellyfinWebSocket =
        JellyfinWebSocket(
            api = api,
            baseClient = sharedOkHttpClient,
        )
    @Volatile var userId: UUID? = null

    private val beforeSessionSwitchHooks = CopyOnWriteArrayList<suspend () -> Unit>()
    private val _sessionChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val sessionChanges: SharedFlow<Unit> = _sessionChanges.asSharedFlow()

    fun addBeforeSessionSwitchHook(hook: suspend () -> Unit) {
        beforeSessionSwitchHooks.addIfAbsent(hook)
    }

    suspend fun runBeforeSessionSwitch() {
        for (hook in beforeSessionSwitchHooks) {
            try {
                hook()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed running pre-session-switch hook")
            }
        }
    }

    fun notifySessionChanged() {
        webSocket.reconnectIfDesired("session_switched")
        _sessionChanges.tryEmit(Unit)
    }

    val authenticationApi = api.authenticationApi
    val brandingApi = api.brandingApi
    val deviceApi = api.deviceApi
    val filterApi = api.filterApi
    val genreApi = api.genreApi
    val libraryApi = api.libraryApi
    val mediaInfoApi = api.mediaInfoApi
    val mediaSegmentApi = api.mediaSegmentApi
    val searchApi = api.searchApi
    val sessionApi = api.sessionApi
    val showApi = api.showApi
    val studioApi = api.studioApi
    val suggestionApi = api.suggestionApi
    val syncPlayApi = api.syncPlayApi
    val systemApi = api.systemApi
    val trickPlayApi = api.trickPlayApi
    val userApi = api.userApi
    val userDataApi = api.userDataApi
    val userViewApi = api.userViewApi
    val videoApi = api.videoApi
    val yearApi = api.yearApi

    companion object {
        @Volatile private var INSTANCE: JellyfinApi? = null

        fun getInstance(
            context: Context,
            requestTimeout: Long = Constants.NETWORK_DEFAULT_REQUEST_TIMEOUT,
            connectTimeout: Long = Constants.NETWORK_DEFAULT_CONNECT_TIMEOUT,
            socketTimeout: Long = Constants.NETWORK_DEFAULT_SOCKET_TIMEOUT,
            okHttpClient: OkHttpClient? = null,
        ): JellyfinApi {
            synchronized(this) {
                var instance = INSTANCE
                if (instance == null) {
                    instance =
                        JellyfinApi(
                            androidContext = context.applicationContext,
                            requestTimeout = requestTimeout,
                            connectTimeout = connectTimeout,
                            socketTimeout = socketTimeout,
                            okHttpClient = okHttpClient,
                        )
                    INSTANCE = instance
                }
                return instance
            }
        }
    }
}
