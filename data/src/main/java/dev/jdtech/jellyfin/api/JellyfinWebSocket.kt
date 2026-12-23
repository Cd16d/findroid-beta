package dev.jdtech.jellyfin.api

import android.os.SystemClock
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.client.request.url
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttp
import okhttp3.OkHttpClient
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.util.ApiSerializer
import org.jellyfin.sdk.api.client.util.AuthorizationHeaderBuilder
import org.jellyfin.sdk.model.api.ForceKeepAliveMessage
import org.jellyfin.sdk.model.api.InboundKeepAliveMessage
import org.jellyfin.sdk.model.api.InboundWebSocketMessage
import org.jellyfin.sdk.model.api.OutboundKeepAliveMessage
import org.jellyfin.sdk.model.api.OutboundWebSocketMessage
import timber.log.Timber

sealed interface JellyfinWebSocketState {
    data class Disconnected(val error: Throwable? = null) : JellyfinWebSocketState

    data object Connecting : JellyfinWebSocketState

    data object Connected : JellyfinWebSocketState
}

/**
 * Persistent Ktor-backed WebSocket manager for Jellyfin real-time messages (including SyncPlay).
 *
 * Uses [HttpClient] WebSockets over the shared [OkHttpClient] configuration (redirects, timeouts,
 * ping interval), buffers inbound frames through a non-conflated [SharedFlow], and reconnects with
 * bounded exponential backoff (max 30s).
 */
class JellyfinWebSocket(
    private val api: ApiClient,
    baseClient: OkHttpClient,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
) {
    private val wsHttpClient: HttpClient =
        KtorHttpClientFactory.create(
            baseClient
                .newBuilder()
                .followRedirects(api.httpClientOptions.followRedirects)
                .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(0L, TimeUnit.MILLISECONDS)
                .callTimeout(0L, TimeUnit.MILLISECONDS)
                .pingInterval(PING_INTERVAL_SECONDS, TimeUnit.SECONDS)
                .build(),
        )

    private val _state =
        MutableStateFlow<JellyfinWebSocketState>(JellyfinWebSocketState.Disconnected())
    val state: StateFlow<JellyfinWebSocketState> = _state.asStateFlow()

    private val _messages =
        MutableSharedFlow<OutboundWebSocketMessage>(
            extraBufferCapacity = 128,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    val messages: SharedFlow<OutboundWebSocketMessage> = _messages.asSharedFlow()

    private val lifecycleMutex = Mutex()
    private val socketIdGenerator = AtomicLong(0L)
    private val activeSocketId = AtomicLong(0L)

    @Volatile private var shouldBeConnected: Boolean = false
    @Volatile private var activeSession: DefaultClientWebSocketSession? = null
    @Volatile private var lastKeepAliveSentElapsedMs: Long = 0L
    @Volatile private var keepAliveLostTimeoutMs: Long = DEFAULT_KEEP_ALIVE_LOST_TIMEOUT_MS
    private var reconnectAttempt: Int = 0
    private var socketJob: Job? = null
    private var reconnectJob: Job? = null
    private var keepAliveJob: Job? = null
    private var openPromoteJob: Job? = null

    fun ensureStarted() {
        shouldBeConnected = true
        val baseUrl = api.baseUrl
        val token = api.accessToken
        if (baseUrl.isNullOrBlank() || token.isNullOrBlank()) return
        if (_state.value is JellyfinWebSocketState.Disconnected) {
            scope.launch {
                lifecycleMutex.withLock {
                    if (
                        shouldBeConnected &&
                            _state.value is JellyfinWebSocketState.Disconnected &&
                            reconnectJob?.isActive != true
                    ) {
                        openSocketLocked()
                    }
                }
            }
        }
    }

    fun reconnectNow(reason: String = "manual") {
        shouldBeConnected = true
        reconnectInternal(requireDesired = false, reason = reason)
    }

    fun reconnectIfDesired(reason: String = "manual") {
        reconnectInternal(requireDesired = true, reason = reason)
    }

    private fun reconnectInternal(requireDesired: Boolean, reason: String) {
        Timber.d(
            "JellyfinWebSocket reconnect (%s): %s",
            if (requireDesired) "ifDesired" else "now",
            reason,
        )
        scope.launch {
            lifecycleMutex.withLock {
                if (requireDesired && !shouldBeConnected) return@withLock
                reconnectJob?.cancel()
                reconnectJob = null
                reconnectAttempt = 0
                closeActiveSocketLocked()
                if (shouldBeConnected) {
                    openSocketLocked()
                }
            }
        }
    }

    fun stop() {
        shouldBeConnected = false
        scope.launch {
            lifecycleMutex.withLock {
                reconnectJob?.cancel()
                reconnectJob = null
                reconnectAttempt = 0
                closeActiveSocketLocked()
                _state.value = JellyfinWebSocketState.Disconnected()
            }
        }
    }

    suspend fun awaitConnected(timeoutMs: Long = DEFAULT_AWAIT_TIMEOUT_MS): Boolean {
        if (_state.value is JellyfinWebSocketState.Connected) return true
        shouldBeConnected = true
        if (_state.value is JellyfinWebSocketState.Disconnected) {
            reconnectNow("awaitConnected")
        }
        return withTimeoutOrNull(timeoutMs.milliseconds) {
            state.first { it is JellyfinWebSocketState.Connected }
        } != null
    }

    fun isKeepAliveOverdue(): Boolean {
        if (_state.value !is JellyfinWebSocketState.Connected) return false
        val lastSent = lastKeepAliveSentElapsedMs
        if (lastSent <= 0L) return false
        val thresholdMs =
            (keepAliveLostTimeoutMs - KEEP_ALIVE_OVERDUE_MARGIN_MS).coerceAtLeast(
                MIN_KEEP_ALIVE_OVERDUE_MS,
            )
        return (SystemClock.elapsedRealtime() - lastSent) >= thresholdMs
    }

    fun sendKeepAliveNow() {
        if (_state.value !is JellyfinWebSocketState.Connected) return
        val session = activeSession ?: return
        val payload = ApiSerializer.encodeSocketMessage(InboundKeepAliveMessage())
        val sent = session.outgoing.trySend(Frame.Text(payload)).isSuccess
        if (sent) {
            lastKeepAliveSentElapsedMs = SystemClock.elapsedRealtime()
        } else {
            Timber.d("JellyfinWebSocket immediate keepalive send failed")
            reconnectIfDesired("keepalive_send_failed")
        }
    }

    fun send(message: InboundWebSocketMessage): Boolean {
        if (_state.value !is JellyfinWebSocketState.Connected) return false
        val session = activeSession ?: return false
        val payload = ApiSerializer.encodeSocketMessage(message)
        return session.outgoing.trySend(Frame.Text(payload)).isSuccess
    }

    private fun closeActiveSocketLocked() {
        activeSocketId.incrementAndGet()
        openPromoteJob?.cancel()
        openPromoteJob = null
        keepAliveJob?.cancel()
        keepAliveJob = null
        socketJob?.cancel()
        socketJob = null
        lastKeepAliveSentElapsedMs = 0L
        val previous = activeSession
        activeSession = null
        if (previous != null) {
            scope.launch {
                runCatching { previous.close(CloseReason(CloseReason.Codes.NORMAL, "")) }
            }
        }
    }

    private fun openSocketLocked() {
        val baseUrl = api.baseUrl
        val accessToken = api.accessToken
        if (baseUrl.isNullOrBlank() || accessToken.isNullOrBlank()) {
            openPromoteJob?.cancel()
            openPromoteJob = null
            keepAliveJob?.cancel()
            keepAliveJob = null
            _state.value = JellyfinWebSocketState.Disconnected()
            return
        }

        val httpUrl =
            try {
                api.createUrl(
                    pathTemplate = SOCKET_PATH,
                    queryParameters =
                        mapOf(
                            "api_key" to accessToken,
                            "deviceId" to api.deviceInfo.id,
                        ),
                )
            } catch (e: Exception) {
                Timber.w(e, "Unable to construct WebSocket URL")
                _state.value = JellyfinWebSocketState.Disconnected(e)
                return
            }

        val wsUrl =
            when {
                httpUrl.startsWith("https://", ignoreCase = true) -> "wss://" + httpUrl.substring(8)
                httpUrl.startsWith("http://", ignoreCase = true) -> "ws://" + httpUrl.substring(7)
                else -> httpUrl
            }

        val authorization =
            AuthorizationHeaderBuilder.buildHeader(
                clientName = api.clientInfo.name,
                clientVersion = api.clientInfo.version,
                deviceId = api.deviceInfo.id,
                deviceName = api.deviceInfo.name,
                accessToken = accessToken,
            )

        val socketId = socketIdGenerator.incrementAndGet()
        activeSocketId.set(socketId)
        _state.value = JellyfinWebSocketState.Connecting
        val sanitizedEndpoint = "${baseUrl.trimEnd('/')}$SOCKET_PATH"
        Timber.i("JellyfinWebSocket connecting (id=%d) to %s", socketId, sanitizedEndpoint)

        socketJob = scope.launch {
            var terminalError: Throwable? = null
            try {
                val session = wsHttpClient.webSocketSession {
                    url(wsUrl)
                    header("Authorization", authorization)
                    header(
                        "User-Agent",
                        "${api.clientInfo.name}/${api.clientInfo.version} via Findroid (OkHttp/${OkHttp.VERSION})",
                    )
                    if (api.deviceInfo.languages.isNotEmpty()) {
                        header("Accept-Language", api.deviceInfo.languages.joinToString(","))
                    }
                }

                lifecycleMutex.withLock {
                    if (socketId != activeSocketId.get()) {
                        runCatching { session.close(CloseReason(CloseReason.Codes.NORMAL, "")) }
                        return@launch
                    }
                    activeSession = session
                    lastKeepAliveSentElapsedMs = SystemClock.elapsedRealtime()
                    openPromoteJob?.cancel()
                    openPromoteJob = scope.launch {
                        delay(OPEN_PROMOTE_FALLBACK_MS.milliseconds)
                        lifecycleMutex.withLock { promoteSocketConnectedLocked(socketId) }
                    }
                }

                for (frame in session.incoming) {
                    if (socketId != activeSocketId.get()) break
                    if (frame is Frame.Text) {
                        handleIncomingText(socketId, frame.readText())
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                terminalError = e
                Timber.w(e, "JellyfinWebSocket failed (id=%d)", socketId)
            } finally {
                handleSocketTerminated(socketId, error = terminalError)
            }
        }
    }

    private fun handleIncomingText(socketId: Long, text: String) {
        if (socketId != activeSocketId.get()) return
        if (_state.value !is JellyfinWebSocketState.Connected) {
            scope.launch { lifecycleMutex.withLock { promoteSocketConnectedLocked(socketId) } }
        }
        val decoded =
            try {
                ApiSerializer.decodeSocketMessage(text)
            } catch (e: Exception) {
                Timber.w(e, "Failed to decode WebSocket message")
                return
            }
        when (decoded) {
            is ForceKeepAliveMessage -> resetKeepAlive(socketId, decoded.data)
            is OutboundKeepAliveMessage -> Unit
            else -> _messages.tryEmit(decoded)
        }
    }

    private fun resetKeepAlive(socketId: Long, lostTimeoutSeconds: Int) {
        val clampedLostSeconds = lostTimeoutSeconds.coerceAtLeast(10)
        keepAliveLostTimeoutMs = clampedLostSeconds * 1_000L
        val intervalSeconds = (clampedLostSeconds / 2).toLong()
        scope.launch {
            lifecycleMutex.withLock {
                if (socketId != activeSocketId.get()) return@withLock
                keepAliveJob?.cancel()
                keepAliveJob = scope.launch {
                    val keepAlivePayload =
                        ApiSerializer.encodeSocketMessage(InboundKeepAliveMessage())
                    val initialSession = activeSession
                    if (initialSession != null && socketId == activeSocketId.get()) {
                        if (
                            initialSession.outgoing.trySend(Frame.Text(keepAlivePayload)).isSuccess
                        ) {
                            lastKeepAliveSentElapsedMs = SystemClock.elapsedRealtime()
                        } else {
                            Timber.d("JellyfinWebSocket initial keepalive send failed")
                            reconnectIfDesired("keepalive_send_failed")
                            return@launch
                        }
                    }
                    while (isActive && socketId == activeSocketId.get()) {
                        delay(intervalSeconds.seconds)
                        if (!isActive || socketId != activeSocketId.get()) break
                        val session = activeSession ?: break
                        val sent = session.outgoing.trySend(Frame.Text(keepAlivePayload)).isSuccess
                        if (sent) {
                            lastKeepAliveSentElapsedMs = SystemClock.elapsedRealtime()
                        } else {
                            Timber.d("JellyfinWebSocket keepalive send failed")
                            reconnectIfDesired("keepalive_send_failed")
                            break
                        }
                    }
                }
            }
        }
    }

    private fun promoteSocketConnectedLocked(socketId: Long) {
        if (socketId != activeSocketId.get()) return
        openPromoteJob?.cancel()
        openPromoteJob = null
        if (_state.value !is JellyfinWebSocketState.Connected) {
            Timber.i("JellyfinWebSocket connected (id=%d)", socketId)
            reconnectAttempt = 0
            reconnectJob?.cancel()
            reconnectJob = null
            _state.value = JellyfinWebSocketState.Connected
        }
    }

    private fun handleSocketTerminated(socketId: Long, error: Throwable?) {
        scope.launch {
            lifecycleMutex.withLock {
                if (socketId != activeSocketId.get()) return@withLock
                openPromoteJob?.cancel()
                openPromoteJob = null
                keepAliveJob?.cancel()
                keepAliveJob = null
                lastKeepAliveSentElapsedMs = 0L
                activeSession = null
                _state.value = JellyfinWebSocketState.Disconnected(error)
                if (shouldBeConnected) {
                    scheduleReconnectLocked()
                }
            }
        }
    }

    private fun scheduleReconnectLocked() {
        if (reconnectJob?.isActive == true) return
        val backoffIndex = reconnectAttempt.coerceAtMost(RECONNECT_BACKOFF_MS.lastIndex)
        val delayMs = RECONNECT_BACKOFF_MS[backoffIndex]
        reconnectAttempt++
        Timber.d("JellyfinWebSocket scheduling reconnect #%d in %d ms", reconnectAttempt, delayMs)
        reconnectJob = scope.launch {
            delay(delayMs.milliseconds)
            lifecycleMutex.withLock {
                reconnectJob = null
                if (shouldBeConnected && _state.value is JellyfinWebSocketState.Disconnected) {
                    openSocketLocked()
                }
            }
        }
    }

    companion object {
        private const val SOCKET_PATH = "/socket"
        private const val CONNECT_TIMEOUT_SECONDS = 10L
        private const val WRITE_TIMEOUT_SECONDS = 10L
        private const val PING_INTERVAL_SECONDS = 20L
        private const val OPEN_PROMOTE_FALLBACK_MS = 500L
        private const val DEFAULT_AWAIT_TIMEOUT_MS = 6_000L
        private const val DEFAULT_KEEP_ALIVE_LOST_TIMEOUT_MS = 60_000L
        private const val KEEP_ALIVE_OVERDUE_MARGIN_MS = 10_000L
        private const val MIN_KEEP_ALIVE_OVERDUE_MS = 15_000L
        private val RECONNECT_BACKOFF_MS =
            longArrayOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L, 30_000L)
    }
}
