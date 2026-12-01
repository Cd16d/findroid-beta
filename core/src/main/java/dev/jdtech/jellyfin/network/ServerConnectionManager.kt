package dev.jdtech.jellyfin.network

import android.content.Context
import android.os.SystemClock
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.data.ServerAddressResolver
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.di.ApplicationScope
import dev.jdtech.jellyfin.models.ServerAddress
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.NetworkConnectivity
import dev.jdtech.jellyfin.work.SyncWorker
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import timber.log.Timber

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
    val activeAddressId: UUID? = null,
    val activeAddressUrl: String? = null,
    val isActiveAddressLocal: Boolean = false,
)

/**
 * Monitors active network transports and server endpoint health, selecting the highest-priority
 * reachable address and transitioning automatically into Offline Mode when no endpoint responds.
 */
@Singleton
class ServerConnectionManager
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val jellyfinApi: JellyfinApi,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
    private val networkConnectivity: NetworkConnectivity,
    @param:ApplicationScope private val appScope: CoroutineScope,
) {
    private val _state =
        MutableStateFlow(ServerConnectionState(isOffline = !networkConnectivity.isOnline()))
    val state: StateFlow<ServerConnectionState> = _state.asStateFlow()

    private val started = AtomicBoolean(false)
    private val probeMutex = Mutex()
    private val configChangedTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    private val graceLock = Any()
    private var offlineGraceJob: Job? = null
    private var pendingOfflineServerId: String? = null

    private val lastFailureProbeElapsedMs = AtomicLong(0L)

    private val probeClient: OkHttpClient by lazy {
        okHttpClient
            .newBuilder()
            .connectTimeout(PROBE_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(PROBE_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(PROBE_CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val cellularProbeClient: OkHttpClient by lazy {
        okHttpClient
            .newBuilder()
            .connectTimeout(CELLULAR_PROBE_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(CELLULAR_PROBE_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(CELLULAR_PROBE_CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    @OptIn(FlowPreview::class)
    fun startMonitoring() {
        if (!started.compareAndSet(false, true)) return

        appScope.launch {
            merge(
                    appPreferences.observe(appPreferences.currentServer),
                    networkConnectivity.observeNetworkChanges(),
                    configChangedTrigger,
                )
                .debounce(PROBE_DEBOUNCE_MS)
                .collectLatest { runProbe(showChecking = false, allowOfflineGrace = true) }
        }
    }

    /** Immediately probes candidate endpoints for the active server and returns online status. */
    suspend fun probeNow(): Boolean {
        cancelOfflineGrace()
        runProbe(showChecking = true, allowOfflineGrace = false)
        return !_state.value.isOffline
    }

    /**
     * Clears stale connection state immediately when the user switches to [serverId] and schedules
     * a fresh endpoint probe.
     */
    fun onActiveServerChanged(serverId: String) {
        cancelOfflineGrace()
        if (_state.value.activeServerId != serverId) {
            _state.value =
                ServerConnectionState(
                    isOffline = !networkConnectivity.isOnline(),
                    isChecking = true,
                    activeServerId = serverId,
                )
        }
        configChangedTrigger.tryEmit(Unit)
    }

    /** Notifies the monitor that addresses or routing preferences changed for [serverId]. */
    fun notifyConfigChanged(serverId: String? = null) {
        val currentServerId = appPreferences.getValue(appPreferences.currentServer)
        if (serverId == null || serverId == currentServerId) {
            configChangedTrigger.tryEmit(Unit)
        }
    }

    /**
     * Triggers a rate-limited background probe when an online API request fails due to network
     * errors without an OS-level network callback.
     */
    fun onNetworkRequestFailure() {
        if (_state.value.isOffline) return
        val now = SystemClock.elapsedRealtime()
        val prev = lastFailureProbeElapsedMs.get()
        if (now - prev < FAILURE_PROBE_COOLDOWN_MS) return
        if (!lastFailureProbeElapsedMs.compareAndSet(prev, now)) return
        appScope.launch { runProbe(showChecking = false, allowOfflineGrace = true) }
    }

    /** Probes [url] via `GET /System/Info/Public` and verifies [expectedServerId] when provided. */
    suspend fun probeEndpoint(
        url: String,
        expectedServerId: String?,
        useCellularTimeouts: Boolean = !networkConnectivity.canReachLocalNetwork(),
    ): Boolean {
        val normalized = url.trim().trimEnd('/')
        if (normalized.isBlank()) return false
        val httpUrl = normalized.toHttpUrlOrNull() ?: return false
        val probeUrl =
            httpUrl
                .newBuilder()
                .addPathSegment("System")
                .addPathSegment("Info")
                .addPathSegment("Public")
                .query(null)
                .fragment(null)
                .build()

        val client = if (useCellularTimeouts) cellularProbeClient else probeClient
        val callTimeoutMs =
            if (useCellularTimeouts) CELLULAR_PROBE_CALL_TIMEOUT_MS else PROBE_CALL_TIMEOUT_MS

        return withTimeoutOrNull(callTimeoutMs + 300L) {
            suspendCancellableCoroutine { continuation ->
                val request =
                    Request.Builder()
                        .url(probeUrl)
                        .header("Accept", "application/json")
                        .get()
                        .build()
                val call = client.newCall(request)
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(
                    object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            Timber.d(e, "Endpoint probe failed for %s", normalized)
                            if (continuation.isActive) {
                                continuation.resume(false)
                            }
                        }

                        override fun onResponse(call: Call, response: Response) {
                            val matched = response.use { res ->
                                res.isSuccessful &&
                                    (expectedServerId == null ||
                                        run {
                                            val reportedId = runCatching {
                                                val body = res.body.string()
                                                JSONObject(body).optString("Id", "")
                                            }
                                                .getOrDefault("")
                                            reportedId.isNotBlank() &&
                                                reportedId
                                                    .replace("-", "")
                                                    .equals(
                                                        expectedServerId.replace("-", ""),
                                                        ignoreCase = true,
                                                    )
                                        })
                            }
                            if (continuation.isActive) {
                                continuation.resume(matched)
                            }
                        }
                    },
                )
            }
        } ?: false
    }

    private suspend fun runProbe(showChecking: Boolean, allowOfflineGrace: Boolean) {
        probeMutex.withLock {
            val serverId = appPreferences.getValue(appPreferences.currentServer)
            if (serverId == null) {
                cancelOfflineGrace()
                _state.value = ServerConnectionState(isOffline = false, isChecking = false)
                return
            }

            val serverWithAddresses =
                try {
                    database.getServerWithAddresses(serverId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            if (serverWithAddresses == null) {
                cancelOfflineGrace()
                _state.value =
                    ServerConnectionState(
                        isOffline = false,
                        isChecking = false,
                        activeServerId = serverId,
                    )
                return
            }

            if (showChecking) {
                _state.update { it.copy(isChecking = true) }
            }

            if (!networkConnectivity.isOnline()) {
                handleProbeFailure(serverId, allowOfflineGrace)
                return
            }

            val server = serverWithAddresses.server
            val candidates =
                ServerAddressResolver.resolveCandidates(
                    server = server,
                    addresses = serverWithAddresses.addresses,
                    canReachLocalNetwork = networkConnectivity.canReachLocalNetwork(),
                )

            for (candidate in candidates) {
                if (probeEndpoint(candidate.address, expectedServerId = server.id)) {
                    transitionToOnline(server.id, server.currentServerAddressId, candidate)
                    return
                }
            }

            handleProbeFailure(server.id, allowOfflineGrace)
        }
    }

    private fun handleProbeFailure(serverId: String, allowOfflineGrace: Boolean) {
        // Keep the current online state briefly across transport handoffs (e.g. Wi-Fi -> Cellular)
        // so transient break-before-make drops do not flash Offline Mode before cellular connects.
        if (allowOfflineGrace && !_state.value.isOffline) {
            scheduleOfflineGrace(serverId)
            return
        }
        cancelOfflineGrace()
        transitionToOffline(serverId)
    }

    private fun scheduleOfflineGrace(serverId: String) {
        synchronized(graceLock) {
            if (offlineGraceJob?.isActive == true && pendingOfflineServerId == serverId) {
                return
            }
            offlineGraceJob?.cancel()
            pendingOfflineServerId = serverId
            val graceMs =
                if (networkConnectivity.canReachLocalNetwork()) {
                    OFFLINE_GRACE_PERIOD_MS
                } else {
                    OFFLINE_GRACE_PERIOD_CELLULAR_MS
                }
            offlineGraceJob = appScope.launch {
                delay(graceMs)
                val launchedJob = this.coroutineContext[Job]
                synchronized(graceLock) {
                    if (offlineGraceJob === launchedJob) {
                        offlineGraceJob = null
                        pendingOfflineServerId = null
                    }
                }
                runProbe(showChecking = false, allowOfflineGrace = false)
            }
        }
    }

    private fun cancelOfflineGrace() {
        synchronized(graceLock) {
            offlineGraceJob?.cancel()
            offlineGraceJob = null
            pendingOfflineServerId = null
        }
    }

    private suspend fun transitionToOnline(
        serverId: String,
        previousAddressId: UUID?,
        winner: ServerAddress,
    ) {
        cancelOfflineGrace()
        val wasOffline = _state.value.isOffline
        if (jellyfinApi.api.baseUrl != winner.address) {
            Timber.i(
                "Switching active server address to %s (local=%s)",
                winner.address,
                winner.isLocal,
            )
            jellyfinApi.api.update(baseUrl = winner.address)
            jellyfinApi.webSocket.reconnectIfDesired("address_switched")
        }
        if (previousAddressId != winner.id) {
            try {
                database.updateServerCurrentAddress(serverId, winner.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
        }
        _state.value =
            ServerConnectionState(
                isOffline = false,
                isChecking = false,
                activeServerId = serverId,
                activeAddressId = winner.id,
                activeAddressUrl = winner.address,
                isActiveAddressLocal = winner.isLocal,
            )
        if (wasOffline) {
            enqueueSyncWorker()
        }
    }

    private fun transitionToOffline(serverId: String) {
        Timber.i("No reachable endpoints for server %s; activating Offline Mode", serverId)
        _state.value =
            ServerConnectionState(
                isOffline = true,
                isChecking = false,
                activeServerId = serverId,
                activeAddressId = null,
                activeAddressUrl = null,
                isActiveAddressLocal = false,
            )
    }

    private fun enqueueSyncWorker() {
        runCatching {
            val constraints =
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val syncWorkRequest =
                OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(
                    uniqueWorkName = "syncUserData",
                    existingWorkPolicy = ExistingWorkPolicy.KEEP,
                    request = syncWorkRequest,
                )
        }
    }

    companion object {
        private const val PROBE_CONNECT_TIMEOUT_MS = 2_000L
        private const val PROBE_READ_TIMEOUT_MS = 2_500L
        private const val PROBE_CALL_TIMEOUT_MS = 3_000L
        private const val CELLULAR_PROBE_CONNECT_TIMEOUT_MS = 4_500L
        private const val CELLULAR_PROBE_READ_TIMEOUT_MS = 5_000L
        private const val CELLULAR_PROBE_CALL_TIMEOUT_MS = 6_000L
        private const val PROBE_DEBOUNCE_MS = 300L
        private const val FAILURE_PROBE_COOLDOWN_MS = 5_000L
        private const val OFFLINE_GRACE_PERIOD_MS = 4_000L
        private const val OFFLINE_GRACE_PERIOD_CELLULAR_MS = 6_000L
    }
}
