package be.npmiddenkust.athena

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

internal expect fun createPlatformHttpClient(
    block: HttpClientConfig<*>.() -> Unit
): HttpClient

object AthenaHttpClient {
    private const val DEFAULT_CONNECT_TIMEOUT_MS = 15_000L
    private const val DEFAULT_SOCKET_TIMEOUT_MS = 20_000L
    private const val DEFAULT_REQUEST_TIMEOUT_MS = 30_000L

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val shared: HttpClient by lazy {
        createClient(
            connectTimeoutMillis = DEFAULT_CONNECT_TIMEOUT_MS,
            socketTimeoutMillis = DEFAULT_SOCKET_TIMEOUT_MS,
            requestTimeoutMillis = DEFAULT_REQUEST_TIMEOUT_MS
        )
    }

    fun clientFor(
        readTimeoutSeconds: Long = DEFAULT_SOCKET_TIMEOUT_MS / 1000L,
        callTimeoutSeconds: Long = DEFAULT_REQUEST_TIMEOUT_MS / 1000L,
        connectTimeoutSeconds: Long = DEFAULT_CONNECT_TIMEOUT_MS / 1000L
    ): HttpClient {
        val connectMs = connectTimeoutSeconds * 1000L
        val socketMs = readTimeoutSeconds * 1000L
        val requestMs = callTimeoutSeconds * 1000L
        if (connectMs == DEFAULT_CONNECT_TIMEOUT_MS &&
            socketMs == DEFAULT_SOCKET_TIMEOUT_MS &&
            requestMs == DEFAULT_REQUEST_TIMEOUT_MS
        ) {
            return shared
        }
        return shared.config {
            install(HttpTimeout) {
                connectTimeoutMillis = connectMs
                socketTimeoutMillis = socketMs
                requestTimeoutMillis = requestMs
            }
        }
    }

    private fun createClient(
        connectTimeoutMillis: Long,
        socketTimeoutMillis: Long,
        requestTimeoutMillis: Long
    ): HttpClient = createPlatformHttpClient {
        install(ContentNegotiation) {
            json(json)
        }
        install(HttpTimeout) {
            this.connectTimeoutMillis = connectTimeoutMillis
            this.socketTimeoutMillis = socketTimeoutMillis
            this.requestTimeoutMillis = requestTimeoutMillis
        }
    }
}
