package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.CreateInviteRequest
import com.goda87.ajedrez.api.LinkCodeRequest
import com.goda87.ajedrez.api.LinkDeviceRequest
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.Role
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Accounts, clubs, invitations and devices (plan 5.2). Every list of people is filtered by the circle — shared
// club or same family — in its SQL query (docs/SAFETY_PRIVACY.md).

internal fun Route.inviteRoutes(dependencies: ServerDependencies) {
    val invites = dependencies.invites
    codeEntry {
        // Anonymous for a new family; signed in as the family's adult to bring more children. A token that does
        // not check out is refused rather than treated as anonymous: it would start a second family.
        authenticate(AuthProviders.DEVICE, optional = true) {
            post("/v1/invites/{code}/redeem") {
                val code = call.parameters["code"].orEmpty()
                val request = call.receive<RedeemInviteRequest>()
                val caller = call.principal<DevicePrincipal>()
                val response = io { invites.redeem(code, request, caller) }
                call.respond(HttpStatusCode.Created, response)
            }
        }
    }
    signedIn {
        withRole(Role.OWNER, Role.PARENT) {
            delete("/v1/invites/{inviteId}") {
                val principal = call.devicePrincipal()
                val inviteId = call.parameters["inviteId"].orEmpty()
                io { dependencies.services.revokeInvite(principal, inviteId) }
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}

internal fun Route.clubRoutes(dependencies: ServerDependencies) {
    val services = dependencies.services
    signedIn {
        get("/v1/clubs") {
            val principal = call.devicePrincipal()
            call.respond(io { services.clubsOf(principal) })
        }
        // Siblings play each other without sharing a club: the family is an implicit club.
        get("/v1/family") {
            val principal = call.devicePrincipal()
            call.respond(io { services.family(principal) })
        }
        route("/v1/clubs/{clubId}") {
            inClub(ClubRole.MEMBER, dependencies) {
                get("/members") {
                    val principal = call.devicePrincipal()
                    val clubId = call.parameters["clubId"].orEmpty()
                    call.respond(io { services.members(principal, clubId) })
                }
            }
            inClub(ClubRole.CLUB_ADMIN, dependencies) {
                post("/invites") {
                    val principal = call.devicePrincipal()
                    val clubId = call.parameters["clubId"].orEmpty()
                    val request = call.receive<CreateInviteRequest>()
                    val invite = io {
                        dependencies.invites.create(clubId, principal.profileId, request.maxUses, request.validForDays)
                    }
                    call.respond(HttpStatusCode.Created, invite)
                }
                get("/invites") {
                    val clubId = call.parameters["clubId"].orEmpty()
                    call.respond(io { dependencies.invites.list(clubId) })
                }
            }
        }
    }
}

internal fun Route.deviceRoutes(dependencies: ServerDependencies) {
    val links = dependencies.deviceLinks
    val services = dependencies.services
    codeEntry {
        post("/v1/devices/link") {
            val request = call.receive<LinkDeviceRequest>()
            call.respond(HttpStatusCode.Created, io { links.link(request) })
        }
    }
    signedIn {
        // Signing out: this device's session only.
        delete("/v1/me/session") {
            val principal = call.devicePrincipal()
            io { dependencies.tokens.revoke(principal.sessionId) }
            call.respond(HttpStatusCode.NoContent)
        }
        withRole(Role.OWNER, Role.PARENT) {
            post("/v1/devices/link-code") {
                val principal = call.devicePrincipal()
                val request = call.receive<LinkCodeRequest>()
                call.respond(HttpStatusCode.Created, io { links.createCode(principal, request.profileIds) })
            }
            get("/v1/devices") {
                val principal = call.devicePrincipal()
                call.respond(io { services.devices(principal) })
            }
            delete("/v1/devices/{sessionId}") {
                val principal = call.devicePrincipal()
                val sessionId = call.parameters["sessionId"].orEmpty()
                io { services.revokeDevice(principal, sessionId) }
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}

/** Under [signedIn] there always is one; failing closed all the same. */
internal fun RoutingCall.devicePrincipal(): DevicePrincipal =
    principal<DevicePrincipal>() ?: throw ApiProblem.unauthorized()

internal suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
