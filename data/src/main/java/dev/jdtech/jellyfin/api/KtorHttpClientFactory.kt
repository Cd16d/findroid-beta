package dev.jdtech.jellyfin.api

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Creates a Ktor [HttpClient] backed by the shared [OkHttpClient] so timeouts, headers, and
 * [dev.jdtech.jellyfin.utils.NetworkPriorityManager] interception remain consistent across REST,
 * WebSocket, and custom download traffic.
 */
object KtorHttpClientFactory {
    fun create(baseOkHttpClient: OkHttpClient): HttpClient =
        HttpClient(OkHttp) {
            engine { preconfigured = baseOkHttpClient }
            install(WebSockets)
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
}
