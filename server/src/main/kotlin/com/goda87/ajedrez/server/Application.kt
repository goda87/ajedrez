package com.goda87.ajedrez.server

import com.goda87.ajedrez.server.db.ServerDatabase
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.forwardedheaders.XForwardedHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.routing.Route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.Json

/** What the routes need, built once in `main` and by each test. */
class ServerDependencies(val database: ServerDatabase, val clock: Clock, val config: ServerConfig) {
    val tokens = DeviceTokens(database, clock)
    val invites = Invites(database, clock, tokens)
    val deviceLinks = DeviceLinks(database, clock, tokens)
    val hub = EventHub()
    val tickets = EventTickets(clock)
    val games = Games(database, clock, hub)
    val challenges = Challenges(database, clock, games, hub)
    val blocks = Blocks(database, clock)

    /**
     * The profile's role in [clubId], or `null` when they are not in it (or it does not exist). An adult who runs
     * the club is in it themselves, usually as its admin; any other adult reaches their children's clubs as a
     * member.
     */
    fun clubRoleOf(principal: DevicePrincipal, clubId: String): ClubRole? {
        if (principal.role == Role.OWNER) {
            return database.clubQueries.clubExists(clubId).executeAsOneOrNull()?.let { ClubRole.CLUB_ADMIN }
        }
        val stored = database.clubQueries.memberRole(clubId, principal.profileId).executeAsOneOrNull()
        val own = ClubRole.entries.firstOrNull { it.name == stored }
        return own ?: ClubRole.MEMBER.takeIf {
            principal.role == Role.PARENT &&
                database.clubQueries.accountInClub(clubId, principal.accountId).executeAsOne() > 0
        }
    }
}

/** Limits for codes typed by people (`rateLimit(CODES) { … }`), stricter than the global one. */
internal val CODES = RateLimitName("codes")

internal val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

fun Application.module(dependencies: ServerDependencies) {
    val config = dependencies.config
    // Before anything reads the client's address: the rate limits key on it. The last entry is the one our own
    // proxy appended; anything before it is whatever the client chose to send.
    if (config.behindProxy) install(XForwardedHeaders) { useLastProxy() }
    installCallLogging()
    installErrors()
    install(ContentNegotiation) { json(ApiJson) }
    install(CORS) {
        config.allowedOrigins.forEach { origin -> allowHost(origin.host, schemes = listOf(origin.scheme)) }
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowMethod(HttpMethod.Delete)
    }
    install(RateLimit) {
        global {
            rateLimiter(limit = config.limits.perMinute, refillPeriod = 1.minutes)
            requestKey { call -> call.request.origin.remoteHost }
        }
        register(CODES) {
            rateLimiter(limit = config.limits.codesPerMinute, refillPeriod = 1.minutes)
            requestKey { call -> call.request.origin.remoteHost }
        }
    }
    install(WebSockets) {
        pingPeriod = WebSocketLimits.PING_PERIOD
        timeout = WebSocketLimits.PING_PERIOD * 2
        maxFrameSize = WebSocketLimits.MAX_FRAME_BYTES
    }
    installAuthentication(dependencies)
    routing {
        healthRoutes(dependencies)
        meRoutes(dependencies)
        inviteRoutes(dependencies)
        clubRoutes(dependencies)
        deviceRoutes(dependencies)
        challengeRoutes(dependencies)
        gameRoutes(dependencies)
        eventRoutes(dependencies)
    }
}

/** Codes typed by people: `rateLimit(CODES)` around a route. */
internal fun Route.codeEntry(build: Route.() -> Unit): Route = rateLimit(CODES, build)

private object WebSocketLimits {
    val PING_PERIOD = 30.seconds

    /** Moves and events are tiny; nothing legitimate comes close. */
    const val MAX_FRAME_BYTES = 64L * 1024
}
