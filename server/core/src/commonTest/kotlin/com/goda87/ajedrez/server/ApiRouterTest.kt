package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ChallengeView
import com.goda87.ajedrez.api.ClubSummary
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.EventTicket
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.MeResponse
import com.goda87.ajedrez.api.MoveRequest
import com.goda87.ajedrez.api.NewChild
import com.goda87.ajedrez.api.PlayerColor
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.RedeemInviteResponse
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.api.Terms
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * The router on its own, on the JVM (JDBC) and on Node (the Durable Object's driver over `node:sqlite`). The Ktor
 * suite also runs through it (`:server:routerTest`); these cover what that suite checks with Ktor-only routes, and
 * the admin route only this host has.
 */
class ApiRouterTest {
    private fun TestApi.club(name: String = "4ºB"): String =
        admin("club", "create", name).single().substringAfterLast(": ")

    private fun TestApi.invite(club: String): String =
        admin("invite", "create", club, "--uses", "5", "--days", "3").first().substringAfterLast(": ")

    /** A new family with one child in [club], as the app redeems it: the child's session. */
    private fun TestApi.child(club: String, nickname: String): Pair<String, String> {
        val redeem = RedeemInviteRequest(
            termsVersion = Terms.CURRENT_VERSION,
            parentalConsent = true,
            platform = "web",
            newChildren = listOf(NewChild(nickname, "knight-red")),
        )
        val response = send("POST", "/v1/invites/${invite(club)}/redeem", redeem)
        assertEquals(Status.CREATED, response.status, response.body)
        val session = response.decode<RedeemInviteResponse>().sessions.single { it.role == Role.CHILD }
        return session.profileId to session.token
    }

    @Test
    fun healthAnswersAndIsNotLogged() {
        val api = TestApi()
        val response = api.call("GET", "/health")
        assertEquals(Status.OK, response.status)
        assertEquals("""{"status":"ok"}""", response.body)
        assertTrue(api.logs.isEmpty())
    }

    @Test
    fun aFamilyJoinsAClubAndTwoChildrenPlayAGame() {
        val api = TestApi()
        val club = api.club()
        val (alba, albaToken) = api.child(club, "Alba")
        val (carla, carlaToken) = api.child(club, "Carla")

        assertEquals(
            MeResponse(alba, "Alba", "knight-red", Role.CHILD),
            api.call("GET", "/v1/me", token = albaToken).decode(),
        )
        assertEquals(
            listOf(club),
            api.call("GET", "/v1/clubs", token = albaToken).decode<List<ClubSummary>>().map {
                it.id
            },
        )
        val members = api.call("GET", "/v1/clubs/$club/members", token = albaToken).decode<List<ProfileCard>>()
        assertTrue(carla in members.map { it.profileId })

        val challenge = api.send(
            "POST",
            "/v1/challenges",
            ChallengeRequest(carla, GameMode.TURN, ColorChoice.WHITE),
            albaToken,
        )
        assertEquals(Status.CREATED, challenge.status, challenge.body)
        val id = challenge.decode<ChallengeView>().id
        assertTrue(api.events.any { it.first == carla && it.second is ServerEvent.ChallengeReceived })

        val game = api.call("POST", "/v1/challenges/$id/accept", token = carlaToken).decode<GameView>()
        assertEquals(PlayerColor.BLACK, game.yourColor)

        val illegal = api.send("POST", "/v1/games/${game.id}/moves", MoveRequest(0, "e2e5"), albaToken)
        assertEquals(Status.UNPROCESSABLE, illegal.status)
        assertEquals(ApiError(ErrorCodes.ILLEGAL_MOVE), illegal.decode())

        val moved = api.send("POST", "/v1/games/${game.id}/moves", MoveRequest(0, "e2e4"), albaToken)
        assertEquals(Status.OK, moved.status, moved.body)
        assertEquals("e4", moved.decode<GameView>().moves.single().san)
        assertTrue(api.events.any { it.first == carla && it.second is ServerEvent.MovePlayed })
    }

    @Test
    fun withoutATokenOrWithABadOneTheApiSays401() {
        val api = TestApi()
        assertEquals(Status.UNAUTHORIZED, api.call("GET", "/v1/me").status)
        val bad = api.call("GET", "/v1/me", token = "not-a-token")
        assertEquals(Status.UNAUTHORIZED, bad.status)
        assertEquals(ApiError(ErrorCodes.UNAUTHORIZED), bad.decode())
    }

    @Test
    fun aBadTokenOnRedeemIsRefusedNotTreatedAsANewFamily() {
        val api = TestApi()
        val code = api.invite(api.club())
        val redeem = RedeemInviteRequest(Terms.CURRENT_VERSION, true, "web", listOf(NewChild("Alba", "knight-red")))
        assertEquals(Status.UNAUTHORIZED, api.send("POST", "/v1/invites/$code/redeem", redeem, "forged").status)
    }

    @Test
    fun rolesAndClubsAreChecked() {
        val api = TestApi()
        val club = api.club()
        val other = api.club("5ºA")
        val (_, token) = api.child(club, "Alba")
        // A child is not an adult: 403. A club they are not in does not exist: 404.
        assertEquals(Status.FORBIDDEN, api.call("GET", "/v1/devices", token = token).status)
        assertEquals(Status.NOT_FOUND, api.call("GET", "/v1/clubs/$other/members", token = token).status)
        // In the club, but not its admin: 403.
        assertEquals(Status.FORBIDDEN, api.call("GET", "/v1/clubs/$club/invites", token = token).status)
    }

    @Test
    fun unknownRoutesAndMalformedBodiesAreTyped() {
        val api = TestApi()
        assertEquals(ApiError(ErrorCodes.NOT_FOUND), api.call("GET", "/v1/nothing").decode())
        val (_, token) = api.child(api.club(), "Alba")
        val malformed = api.call("POST", "/v1/challenges", "{not json", token)
        assertEquals(Status.BAD_REQUEST, malformed.status)
        assertEquals(Status.BAD_REQUEST, api.call("GET", "/v1/games?status=whatever", token = token).status)
    }

    @Test
    fun errorsNeverShowInternals() {
        val failing = object : TicketBox {
            override fun issue(principal: DevicePrincipal) = error("database password is hunter2")

            override fun redeem(ticket: String): DevicePrincipal? = null
        }
        val api = TestApi(tickets = failing)
        val (_, token) = api.child(api.club(), "Alba")
        val response = api.call("POST", "/v1/events/ticket", token = token)
        assertEquals(Status.INTERNAL, response.status)
        assertEquals(ApiError(ErrorCodes.INTERNAL), response.decode())
        assertFalse(api.logs.any { "hunter2" in it })
    }

    @Test
    fun ticketsAreIssuedToSignedInDevices() {
        val api = TestApi()
        val (alba, token) = api.child(api.club(), "Alba")
        val ticket = api.call("POST", "/v1/events/ticket", token = token)
        assertEquals(Status.CREATED, ticket.status)
        val tickets = SingleThreadTickets(api.clock)
        val issued = tickets.issue(DevicePrincipal("s", alba, "a", Role.CHILD))
        assertEquals(alba, tickets.redeem(issued.ticket)?.profileId)
        assertNull(tickets.redeem(issued.ticket), "a ticket works once")
        assertTrue(ticket.decode<EventTicket>().ticket.length >= 32)
    }

    @Test
    fun everyAddressHasItsLimitAndCodesAStricterOne() {
        val api = TestApi(ApiConfig(limits = RateLimits(perMinute = 3, codesPerMinute = 1)))
        repeat(3) { assertEquals(Status.OK, api.call("GET", "/health").status) }
        assertEquals(Status.TOO_MANY_REQUESTS, api.call("GET", "/health").status)
        assertEquals(Status.OK, api.call("GET", "/health", address = "198.51.100.7").status, "another address")
        api.clock.instant += 1.minutes
        assertEquals(Status.OK, api.call("GET", "/health").status, "a new minute")

        val redeem = """{"termsVersion":1,"parentalConsent":true,"platform":"web"}"""
        val first = api.call("POST", "/v1/invites/TORRE-AAAAA/redeem", redeem, address = "x")
        assertEquals(Status.UNPROCESSABLE, first.status, "refused for what it says, not for the limit")
        val second = api.call("POST", "/v1/invites/TORRE-BBBBB/redeem", redeem, address = "x")
        assertEquals(Status.TOO_MANY_REQUESTS, second.status)
        assertEquals(ApiError(ErrorCodes.TOO_MANY_REQUESTS), second.decode())
        assertEquals(Status.OK, api.call("GET", "/health", address = "x").status, "the rest of the API still answers")
    }

    @Test
    fun onlyTheWebAppsOriginMayCallFromABrowser() {
        val api = TestApi(ApiConfig(allowedOrigins = AllowedOrigin.parseList("https://ajedrez.example/")))
        val preflight = api.call(
            "OPTIONS",
            "/v1/me",
            headers = mapOf(
                "Origin" to "https://ajedrez.example",
                "Access-Control-Request-Method" to "GET",
                "Access-Control-Request-Headers" to "Authorization",
            ),
        )
        assertEquals(Status.OK, preflight.status)
        assertEquals("https://ajedrez.example", preflight.headers["Access-Control-Allow-Origin"])
        val simple = api.call("GET", "/health", headers = mapOf("Origin" to "https://ajedrez.example"))
        assertEquals("https://ajedrez.example", simple.headers["Access-Control-Allow-Origin"])
        val evil = api.call("GET", "/health", headers = mapOf("Origin" to "https://evil.example"))
        assertEquals(Status.FORBIDDEN, evil.status)
        assertNull(evil.headers["Access-Control-Allow-Origin"])
    }

    @Test
    fun theAdminRouteNeedsItsLongToken() {
        assertEquals(Status.NOT_FOUND, TestApi(ApiConfig()).call("POST", "/v1/admin/command", "{}").status)
        val short = TestApi(ApiConfig(adminToken = "short"))
        assertEquals(
            Status.NOT_FOUND,
            short.send("POST", "/v1/admin/command", AdminCommand(listOf("club", "list")), "short").status,
        )
        val api = TestApi()
        assertEquals(
            Status.UNAUTHORIZED,
            api.send("POST", "/v1/admin/command", AdminCommand(listOf("club", "list"))).status,
        )
        val wrong = api.send(
            "POST",
            "/v1/admin/command",
            AdminCommand(listOf("club", "list")),
            TestApi.ADMIN_TOKEN + "x",
        )
        assertEquals(Status.UNAUTHORIZED, wrong.status)
        assertTrue(api.admin("club", "list").isEmpty())
    }

    @Test
    fun typedCodesNeverReachTheLog() {
        val api = TestApi()
        api.call("POST", "/v1/invites/TORRE-7KQ2X/redeem", "{}")
        assertEquals(listOf("400 POST /v1/invites/***/redeem"), api.logs.map { it.substringBeforeLast(' ') })
    }

    @Test
    fun pathSegmentsArePercentDecoded() {
        assertEquals("PEÓN-7KQ2X", percentDecode("PE%C3%93N-7KQ2X"))
        assertEquals("a b", percentDecode("a%20b"))
        assertEquals("♞\uD83D\uDE00 b", percentDecode("♞\uD83D\uDE00%20b"), "a surrogate pair stays whole")
        listOf("%-1", "%+A", "%G0", "%2").forEach { malformed ->
            assertFailsWith<ApiProblem>(malformed) { percentDecode(malformed) }
        }
    }

    @Test
    fun emptySegmentsMatchNoRouteAndTheirCodesStayOutOfTheLog() {
        val api = TestApi()
        val redeem = """{"termsVersion":1,"parentalConsent":true,"platform":"web"}"""
        assertEquals(Status.NOT_FOUND, api.call("POST", "/v1/invites//TORRE-7KQ2X/redeem", redeem).status)
        assertEquals(Status.NOT_FOUND, api.call("GET", "/health/").status, "a trailing slash, as Ktor")
        assertEquals(Status.NOT_FOUND, api.call("POST", "/v1/invites//redeem", redeem).status, "an empty code")
        assertTrue(api.logs.none { "TORRE" in it }, api.logs.toString())
        assertEquals("/v1/link-codes/***", redactPath("/v1/link-codes//123456"))
    }

    @Test
    fun pathsThatMatchNothingCountTowardsTheLimit() {
        val api = TestApi(ApiConfig(limits = RateLimits(perMinute = 2, codesPerMinute = 1)))
        repeat(2) { assertEquals(Status.NOT_FOUND, api.call("GET", "/v1/nothing-here").status) }
        assertEquals(Status.TOO_MANY_REQUESTS, api.call("GET", "/health").status)
    }

    @Test
    fun theLimiterForgetsRatherThanGrowsWithoutBound() {
        val limiter = RateLimiter(RateLimits(perMinute = 1, codesPerMinute = 1)) { 0L }
        repeat(10_000) { assertTrue(limiter.allow("all", "198.51.100.$it", 1)) }
        assertFalse(limiter.allow("all", "198.51.100.0", 1), "still counted while the map is within bounds")
        assertTrue(limiter.allow("all", "203.0.113.1", 1))
        assertTrue(limiter.allow("all", "198.51.100.0", 1), "over the bound, every window was forgotten")
    }
}
