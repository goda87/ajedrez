package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.ClubSummary
import com.goda87.ajedrez.api.CreateInviteRequest
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.FamilyMember
import com.goda87.ajedrez.api.LinkCodeRequest
import com.goda87.ajedrez.api.LinkDeviceRequest
import com.goda87.ajedrez.api.LinkedDevice
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.server.db.ServerDatabase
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
                io {
                    // Only the admins of its club; to anyone else it does not exist.
                    val club = invites.clubOf(inviteId)
                    if (club == null || dependencies.clubRoleOf(principal, club) != ClubRole.CLUB_ADMIN) {
                        throw ApiProblem.notFound()
                    }
                    invites.revoke(inviteId)
                }
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}

internal fun Route.clubRoutes(dependencies: ServerDependencies) {
    val db = dependencies.database
    signedIn {
        get("/v1/clubs") {
            val principal = call.devicePrincipal()
            val clubs = io { clubsOf(principal, db) }
            call.respond(clubs)
        }
        // Siblings play each other without sharing a club: the family is an implicit club.
        get("/v1/family") {
            val principal = call.devicePrincipal()
            val family = io {
                if (principal.role == Role.CHILD) {
                    db.profileQueries.childrenOfAccount(principal.accountId).executeAsList()
                        .map { FamilyMember(it.id, it.nickname, it.avatar_id, Role.CHILD) }
                } else {
                    db.profileQueries.profilesOfAccount(principal.accountId).executeAsList()
                        .map { FamilyMember(it.id, it.nickname, it.avatar_id, Role.valueOf(it.role)) }
                }
            }
            call.respond(family)
        }
        route("/v1/clubs/{clubId}") {
            inClub(ClubRole.MEMBER, dependencies) {
                get("/members") {
                    val principal = call.devicePrincipal()
                    val clubId = call.parameters["clubId"].orEmpty()
                    val members = io {
                        db.clubQueries.membersVisibleTo(
                            clubId = clubId,
                            viewerIsOwner = principal.role == Role.OWNER,
                            viewerAccountId = principal.accountId,
                            viewerChildId = principal.profileId.takeIf { principal.role == Role.CHILD },
                        ).executeAsList()
                            .map { ProfileCard(it.id, it.nickname, it.avatar_id) }
                    }
                    call.respond(members)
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
    val db = dependencies.database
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
                val unusedSince = (dependencies.clock.now() - DeviceTokens.UNUSED_FOR).toEpochMilliseconds()
                val devices = io {
                    db.deviceSessionQueries.activeSessionsOfAccount(principal.accountId, unusedSince).executeAsList()
                        .map {
                            LinkedDevice(
                                id = it.id,
                                profileId = it.profile_id,
                                nickname = it.nickname,
                                platform = it.platform,
                                createdAt = it.created_at,
                                lastSeenAt = it.last_seen_at,
                                current = it.id == principal.sessionId,
                            )
                        }
                }
                call.respond(devices)
            }
            delete("/v1/devices/{sessionId}") {
                val principal = call.devicePrincipal()
                val sessionId = call.parameters["sessionId"].orEmpty()
                val revoked = io {
                    db.deviceSessionQueries.revokeSessionOfAccount(
                        now = dependencies.clock.now().toEpochMilliseconds(),
                        id = sessionId,
                        accountId = principal.accountId,
                    ).value
                }
                // Another family's session, or one already gone: nothing to see here.
                if (revoked != 1L) throw ApiProblem.notFound()
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}

/** The clubs [principal] may know about, with which of their family are in each. */
private fun clubsOf(principal: DevicePrincipal, db: ServerDatabase): List<ClubSummary> {
    // A child sees their own clubs, not their siblings'.
    if (principal.role == Role.CHILD) {
        return db.clubQueries.clubsOfProfile(principal.profileId).executeAsList()
            .map { ClubSummary(it.id, it.name, listOf(principal.profileId)) }
    }
    val ofFamily = db.clubQueries.clubsOfAccount(principal.accountId).executeAsList().map {
        ClubSummary(it.id, it.name, it.profile_ids.orEmpty().split(',').filter(String::isNotEmpty))
    }
    if (principal.role != Role.OWNER) return ofFamily
    val profiles = ofFamily.associate { it.id to it.profileIds }
    return db.clubQueries.allClubs().executeAsList().map { ClubSummary(it.id, it.name, profiles[it.id].orEmpty()) }
}

/** Under [signedIn] there always is one; failing closed all the same. */
internal fun RoutingCall.devicePrincipal(): DevicePrincipal =
    principal<DevicePrincipal>() ?: throw ApiProblem(HttpStatusCode.Unauthorized, ErrorCodes.UNAUTHORIZED)

internal suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
