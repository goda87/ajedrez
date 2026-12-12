package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.Role
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.application.isHandled
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.AuthenticationChecked
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RouteSelector
import io.ktor.server.routing.RouteSelectorEvaluation
import io.ktor.server.routing.RoutingResolveContext
import io.ktor.util.AttributeKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object AuthProviders {
    const val DEVICE = "device"
}

internal fun Application.installAuthentication(dependencies: ServerDependencies) {
    install(Authentication) {
        bearer(AuthProviders.DEVICE) {
            authenticate { credential ->
                withContext(Dispatchers.IO) { dependencies.tokens.authenticate(credential.token) }
            }
        }
    }
}

/** Routes for a signed-in device: anything else gets 401. */
internal fun Route.signedIn(build: Route.() -> Unit): Route = authenticate(AuthProviders.DEVICE, build = build)

/** Inside [signedIn]: only these server roles; anyone else gets 403. */
internal fun Route.withRole(vararg roles: Role, build: Route.() -> Unit): Route = transparentChild("role").apply {
    install(RoleCheck) { allowed = roles.toSet() }
    build()
}

/**
 * Inside [signedIn], under a path with `{clubId}`: only the club's members, or its admins when [role] is
 * [ClubRole.CLUB_ADMIN]. The owner may act in any club.
 *
 * A profile outside the club gets **404**, not 403: whether a club exists is itself none of their business
 * (docs/SAFETY_PRIVACY.md, "nobody sees anyone they share no club with"). A member asking for an admin action
 * gets 403. The member's role is in [clubRoleOf] for the handler.
 */
internal fun Route.inClub(role: ClubRole, dependencies: ServerDependencies, build: Route.() -> Unit): Route =
    transparentChild("club").apply {
        install(ClubCheck) {
            required = role
            database = dependencies
        }
        build()
    }

internal val ClubRoleKey = AttributeKey<ClubRole>("clubRole")

internal class RoleCheckConfig {
    var allowed: Set<Role> = emptySet()
}

internal class ClubCheckConfig {
    var required: ClubRole = ClubRole.MEMBER
    lateinit var database: ServerDependencies
}

private val RoleCheck = createRouteScopedPlugin("RoleCheck", ::RoleCheckConfig) {
    val allowed = pluginConfig.allowed
    on(AuthenticationChecked) { call ->
        val principal = call.signedInOrRefuse() ?: return@on
        if (principal.role !in allowed) call.respond(HttpStatusCode.Forbidden, ApiError(ErrorCodes.FORBIDDEN))
    }
}

private val ClubCheck = createRouteScopedPlugin("ClubCheck", ::ClubCheckConfig) {
    val required = pluginConfig.required
    val dependencies = pluginConfig.database
    on(AuthenticationChecked) { call ->
        val principal = call.signedInOrRefuse() ?: return@on
        val clubId = call.parameters["clubId"]
        val role = clubId?.let {
            withContext(Dispatchers.IO) { dependencies.clubRoleOf(principal, it) }
        }
        when {
            role == null -> {
                call.respond(HttpStatusCode.NotFound, ApiError(ErrorCodes.NOT_FOUND))
            }

            required == ClubRole.CLUB_ADMIN && role != ClubRole.CLUB_ADMIN -> {
                call.respond(HttpStatusCode.Forbidden, ApiError(ErrorCodes.FORBIDDEN))
            }

            else -> {
                call.attributes.put(ClubRoleKey, role)
            }
        }
    }
}

/**
 * The checks fail closed: used outside [signedIn] by mistake they refuse with 401 instead of letting the call
 * through, and when an outer check already answered they do nothing.
 */
private suspend fun ApplicationCall.signedInOrRefuse(): DevicePrincipal? {
    if (isHandled) return null
    val principal = principal<DevicePrincipal>()
    if (principal == null) respond(HttpStatusCode.Unauthorized, ApiError(ErrorCodes.UNAUTHORIZED))
    return principal
}

private fun Route.transparentChild(name: String): Route = createChild(
    object : RouteSelector() {
        override suspend fun evaluate(context: RoutingResolveContext, segmentIndex: Int) =
            RouteSelectorEvaluation.Transparent

        override fun toString() = "($name)"
    },
)
