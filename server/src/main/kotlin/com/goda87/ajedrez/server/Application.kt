package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.Role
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
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

/** What the routes need, built once in `main` and by each test. */
class ServerDependencies(val database: ServerDatabase, val clock: Clock, val config: ServerConfig) {
    val tokens = DeviceTokens(database, clock)
    val invites = Invites(database, clock, tokens)
    val deviceLinks = DeviceLinks(database, clock, tokens)
    val hub = EventHub()
    val tickets = EventTickets(clock)
    val presence = Presence(clock)
    val games = Games(database, clock, hub, presence)
    val challenges = Challenges(database, clock, games, hub)
    val blocks = Blocks(database, clock)
    val profiles = Profiles(database, clock, tokens)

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
        allowMethod(HttpMethod.Patch)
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
        profileRoutes(dependencies)
    }
    config.liveClockTick?.let { tick -> launchLiveClock(dependencies, tick) }
}

/** Live games end on time, or go turn-based, even when nobody is looking at them. */
private fun Application.launchLiveClock(dependencies: ServerDependencies, tick: Duration) {
    val log = LoggerFactory.getLogger("com.goda87.ajedrez.server.LiveClock")
    launch(Dispatchers.IO) {
        while (isActive) {
            delay(tick)
            try {
                dependencies.games.sweepLive()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (
                @Suppress("TooGenericExceptionCaught") failure: Exception,
            ) {
                // One bad sweep must not stop the clock for every game after it.
                log.error("Live clock sweep failed", failure)
            }
        }
    }
}

/** Codes typed by people: `rateLimit(CODES)` around a route. */
internal fun Route.codeEntry(build: Route.() -> Unit): Route = rateLimit(CODES, build)

private object WebSocketLimits {
    val PING_PERIOD = 30.seconds

    /** Moves and events are tiny; nothing legitimate comes close. */
    const val MAX_FRAME_BYTES = 64L * 1024
}
