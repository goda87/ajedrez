package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.AddChildRequest
import com.goda87.ajedrez.api.ClubMemberRequest
import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.ProfileUpdate
import com.goda87.ajedrez.api.ReportRequest
import com.goda87.ajedrez.api.Role
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.patch
import io.ktor.server.routing.post

// Managing the family's online profiles and reporting (plan 5.4). Every check is in `Profiles`.

internal fun Route.profileRoutes(dependencies: ServerDependencies) {
    val profiles = dependencies.profiles
    signedIn {
        withRole(Role.OWNER, Role.PARENT) {
            post("/v1/family/children") {
                val child = call.receive<AddChildRequest>()
                call.respond(HttpStatusCode.Created, io { profiles.addChild(call.devicePrincipal(), child) })
            }
            delete("/v1/family") {
                io { profiles.eraseFamily(call.devicePrincipal()) }
                call.respond(HttpStatusCode.NoContent)
            }
            patch("/v1/profiles/{id}") {
                val update = call.receive<ProfileUpdate>()
                val id = call.parameters["id"].orEmpty()
                call.respond(io { profiles.update(call.devicePrincipal(), id, update) })
            }
            delete("/v1/profiles/{id}") {
                io { profiles.erase(call.devicePrincipal(), call.parameters["id"].orEmpty()) }
                call.respond(HttpStatusCode.NoContent)
            }
            post("/v1/clubs/{clubId}/members") {
                val request = call.receive<ClubMemberRequest>()
                io { profiles.join(call.devicePrincipal(), call.parameters["clubId"].orEmpty(), request.profileId) }
                call.respond(HttpStatusCode.NoContent)
            }
            delete("/v1/clubs/{clubId}/members/{profileId}") {
                val principal = call.devicePrincipal()
                val clubId = call.parameters["clubId"].orEmpty()
                val profileId = call.parameters["profileId"].orEmpty()
                io {
                    val admin = dependencies.clubRoleOf(principal, clubId) == ClubRole.CLUB_ADMIN
                    profiles.leave(principal, clubId, profileId, isClubAdmin = admin)
                }
                call.respond(HttpStatusCode.NoContent)
            }
        }
        post("/v1/reports") {
            val request = call.receive<ReportRequest>()
            io { profiles.report(call.devicePrincipal(), request) }
            call.respond(HttpStatusCode.NoContent)
        }
    }
}
