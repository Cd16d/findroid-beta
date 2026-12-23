package dev.jdtech.jellyfin.api

import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.monotonicNanos
import dev.jdtech.jellyfin.settings.domain.Constants
import io.ktor.client.HttpClient
import java.io.IOException
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.EventListener
import okhttp3.OkHttp
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.HttpClientOptions
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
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
import org.jellyfin.sdk.api.client.util.AuthorizationHeaderBuilder

private val utcTimeJson = Json { ignoreUnknownKeys = true }

internal fun parseUtcTimeResponseUtcMs(body: String): Pair<Double, Double> {
    val obj =
        utcTimeJson.parseToJsonElement(body) as? JsonObject
            ?: throw IOException("Invalid GetUtcTime JSON payload")
    val requestReceptionRaw =
        (obj["RequestReceptionTime"] ?: obj["requestReceptionTime"])
            ?.let { it as? JsonPrimitive }
            ?.takeIf { it.isString }
            ?.content ?: throw IOException("Missing RequestReceptionTime")
    val responseTransmissionRaw =
        (obj["ResponseTransmissionTime"] ?: obj["responseTransmissionTime"])
            ?.let { it as? JsonPrimitive }
            ?.takeIf { it.isString }
            ?.content ?: throw IOException("Missing ResponseTransmissionTime")

    val t1Instant = OffsetDateTime.parse(requestReceptionRaw).toInstant()
    val t2Instant = OffsetDateTime.parse(responseTransmissionRaw).toInstant()
    val t1UtcMs = t1Instant.epochSecond * 1000.0 + t1Instant.nano / 1_000_000.0
    val t2UtcMs = t2Instant.epochSecond * 1000.0 + t2Instant.nano / 1_000_000.0
    return t1UtcMs to t2UtcMs
}

/**
 * Shared JVM/Android Jellyfin API wrapper backed by `org.jellyfin.sdk:jellyfin-core` and a shared
 * [OkHttpClient]. Platform factories (`createAndroidJellyfinApi`, `createDesktopJellyfinApi`)
 * supply the platform-specific [Jellyfin] builder.
 */
class JellyfinApi(
    jellyfinFactory: (OkHttpClient) -> Jellyfin,
    requestTimeout: Long = Constants.NETWORK_DEFAULT_REQUEST_TIMEOUT,
    connectTimeout: Long = Constants.NETWORK_DEFAULT_CONNECT_TIMEOUT,
    socketTimeout: Long = Constants.NETWORK_DEFAULT_SOCKET_TIMEOUT,
    okHttpClient: OkHttpClient? = null,
) {
    private val sharedOkHttpClient: OkHttpClient = okHttpClient ?: OkHttpClient()

    private val timeSyncClient: OkHttpClient by lazy {
        sharedOkHttpClient
            .newBuilder()
            // Dedicated pool and dispatcher keep SyncPlay NTP probes isolated from Coil/API
            // traffic.
            .connectionPool(ConnectionPool(1, TIME_SYNC_KEEP_ALIVE_SECONDS, TimeUnit.SECONDS))
            .dispatcher(Dispatcher())
            .followRedirects(api.httpClientOptions.followRedirects)
            .connectTimeout(TIME_SYNC_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIME_SYNC_IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIME_SYNC_IO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(TIME_SYNC_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    val jellyfin: Jellyfin = jellyfinFactory(sharedOkHttpClient)
    val api =
        jellyfin.createApi(
            httpClientOptions =
                HttpClientOptions(
                    requestTimeout = requestTimeout.toDuration(DurationUnit.MILLISECONDS),
                    connectTimeout = connectTimeout.toDuration(DurationUnit.MILLISECONDS),
                    socketTimeout = socketTimeout.toDuration(DurationUnit.MILLISECONDS),
                ),
        )
    val httpClient: HttpClient = KtorHttpClientFactory.create(sharedOkHttpClient)
    val webSocket: JellyfinWebSocket =
        JellyfinWebSocket(
            api = api,
            baseClient = sharedOkHttpClient,
        )
    @Volatile var userId: Uuid? = null

    /** Convenience accessor for Jellyfin SDK calls expecting [java.util.UUID]. */
    val javaUserId: UUID?
        get() = userId?.toJavaUuid()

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
                Logger.w(TAG, "Failed running pre-session-switch hook", e)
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

    /**
     * Executes a wire-timed `GET /GetUtcTime` probe on an isolated OkHttp pool and dispatcher,
     * capturing monotonic wire timestamps at `requestHeadersStart` and `responseHeadersStart`
     * before JSON decoding so shared-pool queuing and parsing overhead do not bias NTP offsets.
     */
    suspend fun probeUtcTime(): UtcTimeProbeResult {
        val url = api.createUrl("/GetUtcTime")
        val authorization =
            AuthorizationHeaderBuilder.buildHeader(
                clientName = api.clientInfo.name,
                clientVersion = api.clientInfo.version,
                deviceId = api.deviceInfo.id,
                deviceName = api.deviceInfo.name,
                accessToken = api.accessToken,
            )
        val request =
            Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache, no-store")
                .header("Authorization", authorization)
                .header(
                    "User-Agent",
                    "${api.clientInfo.name}/${api.clientInfo.version} via Findroid (OkHttp/${OkHttp.VERSION})",
                )
                .build()

        val sentWallMs = AtomicLong(0L)
        val sentMonoNs = AtomicLong(0L)
        val receivedMonoNs = AtomicLong(0L)

        val listener =
            object : EventListener() {
                override fun requestHeadersStart(call: Call) {
                    sentWallMs.set(System.currentTimeMillis())
                    sentMonoNs.set(monotonicNanos())
                    receivedMonoNs.set(0L)
                }

                override fun responseHeadersStart(call: Call) {
                    receivedMonoNs.set(monotonicNanos())
                }
            }

        val probeClient = timeSyncClient.newBuilder().eventListener(listener).build()
        val fallbackSentWallMs = System.currentTimeMillis().toDouble()
        val fallbackSentMonoNs = monotonicNanos()

        return suspendCancellableCoroutine { continuation ->
            val call = probeClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        continuation.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val fallbackReceivedMonoNs = monotonicNanos()
                        try {
                            response.use { res ->
                                if (!res.isSuccessful) {
                                    throw InvalidStatusException(res.code)
                                }
                                val body = res.body.string()
                                val (t1UtcMs, t2UtcMs) = parseUtcTimeResponseUtcMs(body)

                                val wireSentMonoNs = sentMonoNs.get()
                                val hasWireSent = wireSentMonoNs > 0L
                                val effectiveSentMonoNs =
                                    if (hasWireSent) wireSentMonoNs else fallbackSentMonoNs
                                val effectiveSentWallMs =
                                    when {
                                        hasWireSent -> sentWallMs.get().toDouble()
                                        res.sentRequestAtMillis > 0L ->
                                            res.sentRequestAtMillis.toDouble()
                                        else -> fallbackSentWallMs
                                    }
                                val wireReceivedMonoNs = receivedMonoNs.get()
                                val effectiveReceivedMonoNs =
                                    if (wireReceivedMonoNs > 0L) {
                                        wireReceivedMonoNs
                                    } else {
                                        fallbackReceivedMonoNs
                                    }

                                continuation.resume(
                                    UtcTimeProbeResult(
                                        requestSentWallMs = effectiveSentWallMs,
                                        requestSentMonoMs = effectiveSentMonoNs / 1_000_000.0,
                                        responseReceivedMonoMs =
                                            effectiveReceivedMonoNs / 1_000_000.0,
                                        requestReceptionTimeUtcMs = t1UtcMs,
                                        responseTransmissionTimeUtcMs = t2UtcMs,
                                    ),
                                )
                            }
                        } catch (e: Exception) {
                            continuation.resumeWithException(e)
                        }
                    }
                },
            )
        }
    }

    companion object {
        private const val TAG = "JellyfinApi"
        private const val TIME_SYNC_KEEP_ALIVE_SECONDS = 75L
        private const val TIME_SYNC_CONNECT_TIMEOUT_SECONDS = 5L
        private const val TIME_SYNC_IO_TIMEOUT_SECONDS = 5L
        private const val TIME_SYNC_CALL_TIMEOUT_SECONDS = 8L
    }
}
