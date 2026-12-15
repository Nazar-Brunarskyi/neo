package dev.neo.core.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** Providers add fields without warning; an unknown field must never crash the app. */
val NeoJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/**
 * The one HTTP client of the app. Takes the engine so tests can pass a MockEngine.
 */
fun neoHttpClient(engine: HttpClientEngine, json: Json): HttpClient = HttpClient(engine) {
    // Without this a 404 or a 500 counts as a successful response.
    expectSuccess = true

    install(ContentNegotiation) { json(json) }

    // Must be installed before HttpTimeout so that a timed-out attempt is retried.
    install(HttpRequestRetry) {
        retryOnServerErrors(maxRetries = 2)
        retryOnException(maxRetries = 2, retryOnTimeout = true)
        delayMillis { retry -> retry * 500L }
    }

    install(HttpTimeout) {
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 15_000
        requestTimeoutMillis = 30_000
    }
}
