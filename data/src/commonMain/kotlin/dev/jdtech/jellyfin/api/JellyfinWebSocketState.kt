package dev.jdtech.jellyfin.api

/** Connection lifecycle state for the Jellyfin real-time WebSocket stream. */
sealed interface JellyfinWebSocketState {
    data class Disconnected(val error: Throwable? = null) : JellyfinWebSocketState

    data object Connecting : JellyfinWebSocketState

    data object Connected : JellyfinWebSocketState
}
