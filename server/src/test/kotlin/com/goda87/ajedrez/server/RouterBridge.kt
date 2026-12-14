package com.goda87.ajedrez.server

import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.util.toMap

/**
 * Whether this test run answers through :server:core's `ApiRouter` (the Cloudflare host's API) instead of the Ktor
 * routes: `./gradlew :server:routerTest` runs the whole suite that way, so both hosts are held to the same tests.
 */
val throughRouter: Boolean = System.getProperty("ajedrez.host") == "router"

/**
 * Every REST call goes to the router, as the Durable Object does with each `fetch`. The WebSocket stays Ktor's:
 * the Durable Object has its own (Hibernation API), checked in `server/workers`.
 */
fun Application.routerModule(dependencies: ServerDependencies) {
    val config = dependencies.config
    if (config.behindProxy) install(XForwardedHeaders) { useLastProxy() }
    install(WebSockets)
    val router = ApiRouter(dependencies.services, dependencies.tickets, ApiConfig(config.allowedOrigins, config.limits))
    routing {
        eventSocket(dependencies)
        route("{...}") {
            handle {
                val request = call.request
                val headers = request.headers.toMap().mapValues { it.value.joinToString(", ") }
                val response = router.handle(
                    ApiRequest(
                        method = request.httpMethod.value,
                        path = request.path(),
                        query = request.queryParameters.toMap().mapValues { it.value.first() },
                        headers = headers,
                        body = call.receiveText().takeIf(String::isNotEmpty),
                        clientAddress = request.origin.remoteHost,
                    ),
                )
                response.headers.filterKeys { it != "Content-Type" }.forEach { (name, value) ->
                    call.response.header(name, value)
                }
                val status = HttpStatusCode.fromValue(response.status)
                val body = response.body
                if (body == null) {
                    call.respond(status)
                } else {
                    call.respondText(body, ContentType.Application.Json, status)
                }
            }
        }
    }
}
