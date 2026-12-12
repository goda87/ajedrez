package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.MeResponse
import com.goda87.ajedrez.api.Role
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.options
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.days

class ServerBaseTest {
    @Test
    fun healthAnswersWithoutAToken() {
        TestServer().run { client ->
            val response = client.get(Paths.HEALTH)
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(Health("ok"), response.body())
        }
    }

    @Test
    fun meNeedsAToken() {
        val server = TestServer()
        server.run { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/v1/me").status)
            assertEquals(ApiError(ErrorCodes.UNAUTHORIZED), client.getAs("/v1/me", "not-a-token").body())
        }
    }

    @Test
    fun aDeviceTokenSignsItsProfileIn() {
        val server = TestServer()
        val alba = server.profile(nickname = "Alba")
        val token = server.token(alba)
        server.run { client ->
            val me = client.getAs("/v1/me", token).body<MeResponse>()
            assertEquals(MeResponse(alba, "Alba", "knight-red", Role.CHILD), me)
        }
    }

    @Test
    fun aRevokedTokenNoLongerWorks() {
        val server = TestServer()
        val token = server.token(server.profile())
        val session = server.dependencies.tokens.authenticate(token)
        server.dependencies.tokens.revoke(session?.sessionId.orEmpty())
        server.run { client -> assertEquals(HttpStatusCode.Unauthorized, client.getAs("/v1/me", token).status) }
    }

    @Test
    fun aTokenUnusedForHalfAYearExpiresButUseKeepsItAlive() {
        val server = TestServer()
        val token = server.token(server.profile())
        server.clock.instant += 179.days
        server.run { client ->
            assertEquals(HttpStatusCode.OK, client.getAs("/v1/me", token).status, "used: alive for 180 more days")
            server.clock.instant += 179.days
            assertEquals(HttpStatusCode.OK, client.getAs("/v1/me", token).status)
            server.clock.instant += DeviceTokens.UNUSED_FOR
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/v1/me", token).status)
        }
    }

    @Test
    fun onlyTheTokensHashIsStored() {
        val server = TestServer()
        val profile = server.profile()
        val token = server.token(profile)
        val stored = server.dependencies.database.deviceSessionQueries
            .activeSession(DeviceTokens.hash(token), 0)
            .executeAsOne()
        assertEquals(profile, stored.profile_id)
        val raw = server.dependencies.database.deviceSessionQueries
            .activeSession(token, 0)
            .executeAsOneOrNull()
        assertEquals(null, raw, "the token itself is not a key")
    }

    @Test
    fun aDeletedProfileIsSignedOut() {
        val server = TestServer()
        val profile = server.profile()
        val token = server.token(profile)
        server.dependencies.database.profileQueries.deleteProfile(server.clock.now().toEpochMilliseconds(), profile)
        server.run { client -> assertEquals(HttpStatusCode.Unauthorized, client.getAs("/v1/me", token).status) }
    }

    @Test
    fun ownerOnlyRoutesRefuseEveryoneElse() {
        val server = TestServer()
        val owner = server.token(server.profile(Role.OWNER))
        val parent = server.token(server.profile(Role.PARENT))
        server.run(extraRoutes = {
            signedIn { withRole(Role.OWNER) { get("/test/owner") { call.respond(HttpStatusCode.OK) } } }
        }) { client ->
            assertEquals(HttpStatusCode.OK, client.getAs("/test/owner", owner).status)
            assertEquals(HttpStatusCode.Forbidden, client.getAs("/test/owner", parent).status)
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/test/owner").status)
        }
    }

    @Test
    fun aClubIsInvisibleToWhoeverIsNotInIt() {
        val server = TestServer()
        val owner = server.profile(Role.OWNER)
        val admin = server.profile(Role.PARENT)
        val member = server.profile()
        val outsider = server.profile()
        val club = server.club(createdBy = owner)
        server.join(club, admin, ClubRole.CLUB_ADMIN)
        server.join(club, member)
        server.run(extraRoutes = {
            signedIn {
                route("/test/clubs/{clubId}") {
                    inClub(ClubRole.MEMBER, server.dependencies) {
                        get { call.respond(call.attributes[ClubRoleKey].name) }
                    }
                    inClub(ClubRole.CLUB_ADMIN, server.dependencies) {
                        get("/admin") { call.respond(HttpStatusCode.OK) }
                    }
                }
            }
        }) { client ->
            val path = "/test/clubs/$club"
            assertEquals("MEMBER", client.getAs(path, server.token(member)).body<String>())
            assertEquals(HttpStatusCode.NotFound, client.getAs(path, server.token(outsider)).status)
            assertEquals(
                client.getAs("/test/clubs/no-such-club", server.token(member)).body<ApiError>(),
                client.getAs(path, server.token(outsider)).body<ApiError>(),
                "an outsider cannot tell a club from no club",
            )
            assertEquals(HttpStatusCode.Forbidden, client.getAs("$path/admin", server.token(member)).status)
            assertEquals(HttpStatusCode.OK, client.getAs("$path/admin", server.token(admin)).status)
            assertEquals(HttpStatusCode.OK, client.getAs("$path/admin", server.token(owner)).status)
            assertEquals(
                HttpStatusCode.NotFound,
                client.getAs("/test/clubs/no-such-club/admin", server.token(owner)).status,
            )
        }
    }

    @Test
    fun errorsNeverShowInternals() {
        TestServer().run(extraRoutes = { get("/test/boom") { error("database password is hunter2") } }) { client ->
            val response = client.get("/test/boom")
            assertEquals(HttpStatusCode.InternalServerError, response.status)
            assertEquals(ApiError(ErrorCodes.INTERNAL), response.body())
        }
    }

    @Test
    fun tooManyRequestsFromOneAddressAreRefused() {
        TestServer(ServerConfig(limits = RateLimits(perMinute = 3))).run { client ->
            repeat(3) { assertEquals(HttpStatusCode.OK, client.get(Paths.HEALTH).status) }
            val refused = client.get(Paths.HEALTH)
            assertEquals(HttpStatusCode.TooManyRequests, refused.status)
            assertEquals(ApiError(ErrorCodes.TOO_MANY_REQUESTS), refused.body())
        }
    }

    @Test
    fun codeEntriesHaveTheirOwnStricterLimit() {
        TestServer(ServerConfig(limits = RateLimits(codesPerMinute = 2))).run(extraRoutes = {
            codeEntry { get("/test/invites/{code}") { call.respond(HttpStatusCode.OK) } }
        }) { client ->
            repeat(2) { assertEquals(HttpStatusCode.OK, client.get("/test/invites/TORRE-7KQ2").status) }
            assertEquals(HttpStatusCode.TooManyRequests, client.get("/test/invites/TORRE-7KQ3").status)
            assertEquals(HttpStatusCode.OK, client.get(Paths.HEALTH).status, "the rest of the API still answers")
        }
    }

    @Test
    fun forwardedAddressesAreIgnoredUnlessBehindAProxy() {
        TestServer(ServerConfig(limits = RateLimits(perMinute = 1))).run { client ->
            client.get(Paths.HEALTH) { header("X-Forwarded-For", "203.0.113.1") }
            val second = client.get(Paths.HEALTH) { header("X-Forwarded-For", "203.0.113.2") }
            assertEquals(HttpStatusCode.TooManyRequests, second.status, "a made-up address does not dodge the limit")
        }
    }

    @Test
    fun behindAProxyEachForwardedAddressHasItsOwnLimit() {
        TestServer(ServerConfig(behindProxy = true, limits = RateLimits(perMinute = 1))).run { client ->
            assertEquals(
                HttpStatusCode.OK,
                client.get(Paths.HEALTH) {
                    header("X-Forwarded-For", "203.0.113.1")
                }.status,
            )
            assertEquals(
                HttpStatusCode.OK,
                client.get(Paths.HEALTH) {
                    header("X-Forwarded-For", "203.0.113.2")
                }.status,
            )
            val again = client.get(Paths.HEALTH) { header("X-Forwarded-For", "203.0.113.1") }
            assertEquals(HttpStatusCode.TooManyRequests, again.status)
        }
    }

    @Test
    fun behindAProxyOnlyTheAddressItAppendedCounts() {
        TestServer(ServerConfig(behindProxy = true, limits = RateLimits(perMinute = 1))).run { client ->
            // Cloudflare and Caddy append the real address to whatever the client sent.
            client.get(Paths.HEALTH) { header("X-Forwarded-For", "198.51.100.1, 203.0.113.1") }
            val spoofed = client.get(Paths.HEALTH) { header("X-Forwarded-For", "198.51.100.2, 203.0.113.1") }
            assertEquals(HttpStatusCode.TooManyRequests, spoofed.status, "a made-up first address dodges nothing")
        }
    }

    @Test
    fun checksFailClosedOutsideSignedIn() {
        val server = TestServer()
        val owner = server.profile(Role.OWNER)
        val club = server.club(owner)
        server.run(extraRoutes = {
            // Mistakes: no signedIn { } around them.
            withRole(Role.OWNER) { get("/test/forgot-sign-in") { call.respond(HttpStatusCode.OK) } }
            route("/test/forgot/{clubId}") {
                inClub(ClubRole.MEMBER, server.dependencies) { get { call.respond(HttpStatusCode.OK) } }
            }
        }) { client ->
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/test/forgot-sign-in").status)
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/test/forgot/$club").status)
        }
    }

    @Test
    fun nestedChecksAnswerOnce() {
        val server = TestServer()
        val owner = server.profile(Role.OWNER)
        val child = server.profile()
        val club = server.club(owner)
        server.join(club, child)
        server.run(extraRoutes = {
            signedIn {
                route("/test/nested/{clubId}") {
                    withRole(Role.PARENT, Role.OWNER) {
                        inClub(ClubRole.CLUB_ADMIN, server.dependencies) { get { call.respond(HttpStatusCode.OK) } }
                    }
                }
            }
        }) { client ->
            val refused = client.getAs("/test/nested/$club", server.token(child))
            assertEquals(HttpStatusCode.Forbidden, refused.status)
            assertEquals(ApiError(ErrorCodes.FORBIDDEN), refused.body())
            assertEquals(HttpStatusCode.OK, client.getAs("/test/nested/$club", server.token(owner)).status)
        }
    }

    @Test
    fun onlyTheWebAppsOriginMayCallFromABrowser() {
        val config = ServerConfig.fromEnvironment(mapOf("AJEDREZ_ALLOWED_ORIGINS" to "https://ajedrez.example/"))
        TestServer(config).run { client ->
            val allowed = client.options("/v1/me") {
                header(HttpHeaders.Origin, "https://ajedrez.example")
                header(HttpHeaders.AccessControlRequestMethod, "GET")
                header(HttpHeaders.AccessControlRequestHeaders, "Authorization")
            }
            assertEquals("https://ajedrez.example", allowed.headers[HttpHeaders.AccessControlAllowOrigin])
            val other = client.options("/v1/me") {
                header(HttpHeaders.Origin, "https://evil.example")
                header(HttpHeaders.AccessControlRequestMethod, "GET")
            }
            assertEquals(null, other.headers[HttpHeaders.AccessControlAllowOrigin])
        }
    }

    @Test
    fun aMisspelledOriginStopsTheServerFromStarting() {
        assertEquals(AllowedOrigin("http", "localhost:8080"), AllowedOrigin.parse("http://localhost:8080"))
        listOf("ajedrez.example", "https://ajedrez.example/app", "ftp://ajedrez.example").forEach {
            assertFailsWith<IllegalArgumentException>(it) { AllowedOrigin.parse(it) }
        }
    }

    @Test
    fun logsMaskTypedCodes() {
        assertEquals("/v1/invites/***/redeem", redactPath("/v1/invites/TORRE-7KQ2/redeem"))
        assertEquals("/v1/devices/link-codes/***", redactPath("/v1/devices/link-codes/123456"))
        assertEquals("/v1/me", redactPath("/v1/me"))
        assertFalse("TORRE" in redactPath("/v1/invites/TORRE-7KQ2"))
    }
}
