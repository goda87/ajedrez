package com.goda87.ajedrez.network

import com.goda87.ajedrez.logging.Logger
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** The JSON configuration shared by every client: tolerant to fields the app does not model yet. */
public val AppJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true
}

/**
 * Builds the app's [HttpClient].
 *
 * The engine is a **parameter**, not an `expect`/`actual`: it is the shell's decision (OkHttp on Android,
 * Darwin on iOS, CIO on desktop, Js on the web) and this module has no reason to know it. Tests pass a
 * `MockEngine` the same way.
 */
public fun createHttpClient(
    engineFactory: HttpClientEngineFactory<HttpClientEngineConfig>,
    config: NetworkConfig,
    logger: Logger,
    logBodies: Boolean,
): HttpClient = HttpClient(engineFactory) { configure(config, logger, logBodies) }

/** [createHttpClient] over an already-built engine — what tests use with `MockEngine`. */
public fun createHttpClient(
    engine: HttpClientEngine,
    config: NetworkConfig,
    logger: Logger,
    logBodies: Boolean = false,
): HttpClient = HttpClient(engine) { configure(config, logger, logBodies) }

private fun HttpClientConfig<*>.configure(config: NetworkConfig, logger: Logger, logBodies: Boolean) {
    // Turns every non-2xx into a ResponseException, which the validator below maps to HttpError.
    expectSuccess = true

    defaultRequest {
        url(config.baseUrl)
        contentType(ContentType.Application.Json)
    }

    install(HttpTimeout) {
        requestTimeoutMillis = config.requestTimeoutMillis
    }

    install(ContentNegotiation) {
        json(AppJson)
    }

    install(Logging) {
        // Never bodies: the backend's responses carry session tokens. Headers are fine once Authorization is hidden.
        level = if (logBodies) LogLevel.HEADERS else LogLevel.INFO
        sanitizeHeader { header -> header.equals(HttpHeaders.Authorization, ignoreCase = true) }
        this.logger = object : io.ktor.client.plugins.logging.Logger {
            override fun log(message: String) = logger.debug(tag = "Http", message = redactTickets(message))
        }
    }

    HttpResponseValidator {
        handleResponseExceptionWithRequest { exception, request ->
            val response = (exception as? ResponseException)?.response ?: return@handleResponseExceptionWithRequest
            throw HttpError(
                code = response.status.value,
                body = response.bodyAsText(),
                // The path only: query strings can carry one-use tickets.
                endpoint = "${request.method.value} ${request.url.encodedPath}",
            )
        }
    }
}

/** Event-stream tickets travel in a query string (`?ticket=…`): logs keep the URL, never the ticket. */
internal fun redactTickets(message: String): String = TICKET.replace(message, "ticket=***")

private val TICKET = Regex("ticket=[^&\\s]+")
