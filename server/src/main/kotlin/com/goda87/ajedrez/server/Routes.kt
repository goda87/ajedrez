package com.goda87.ajedrez.server

import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

internal object Paths {
    const val HEALTH = "/health"
}

@Serializable
data class Health(val status: String)

/** For the Docker healthcheck and uptime alerts: up only if the database answers. */
internal fun Route.healthRoutes(dependencies: ServerDependencies) {
    get(Paths.HEALTH) {
        withContext(Dispatchers.IO) { dependencies.services.health() }
        call.respond(Health("ok"))
    }
}

internal fun Route.meRoutes(dependencies: ServerDependencies) {
    signedIn {
        get("/v1/me") {
            val principal = call.principal<DevicePrincipal>() ?: return@get call.respond(HttpStatusCode.Unauthorized)
            val me = withContext(Dispatchers.IO) { dependencies.services.me(principal) }
                ?: return@get call.respond(HttpStatusCode.Unauthorized)
            call.respond(me)
        }
    }
}
