package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.AddChildRequest
import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.BlockRequest
import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ClubMemberRequest
import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.CreateInviteRequest
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.EventTicket
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.api.LinkCodeRequest
import com.goda87.ajedrez.api.LinkDeviceRequest
import com.goda87.ajedrez.api.MoveRequest
import com.goda87.ajedrez.api.ProfileUpdate
import com.goda87.ajedrez.api.ReactionRequest
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.ReportRequest
import com.goda87.ajedrez.api.Role
import kotlin.time.TimeSource
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/** The JSON both hosts speak: what the app's client expects (libs/network's `AppJson` reads it). */
public val ApiJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/** An HTTP request as the host received it. Header names are matched case-insensitively. */
public class ApiRequest(
    public val method: String,
    /** Without the query string. */
    public val path: String,
    public val query: Map<String, String> = emptyMap(),
    headers: Map<String, String> = emptyMap(),
    public val body: String? = null,
    /** The client's address as the host trusts it (Cloudflare's `CF-Connecting-IP`): the rate limits key on it. */
    public val clientAddress: String = "",
) {
    private val headers = headers.mapKeys { it.key.lowercase() }

    public fun header(name: String): String? = headers[name.lowercase()]
}

public class ApiResponse(
    public val status: Int,
    public val body: String? = null,
    public val headers: Map<String, String> = emptyMap(),
) {
    internal fun withHeaders(extra: Map<String, String>): ApiResponse =
        if (extra.isEmpty()) this else ApiResponse(status, body, headers + extra)
}

/**
 * `POST /v1/events/ticket` issues one; the host's WebSocket redeems it. Browsers cannot send `Authorization` when
 * opening a WebSocket, so the app trades its token for a ticket that lasts seconds and works once.
 */
public interface TicketBox {
    public fun issue(principal: DevicePrincipal): EventTicket

    public fun redeem(ticket: String): DevicePrincipal?
}

/** What the router needs besides the services. */
public class ApiConfig(
    public val allowedOrigins: List<AllowedOrigin> = emptyList(),
    public val limits: RateLimits = RateLimits(),
    /**
     * Enables `POST /v1/admin/command` (the [AdminCli] over HTTP, for a host with no shell). `null` or shorter than
     * [MIN_ADMIN_TOKEN] characters: the route does not exist.
     */
    public val adminToken: String? = null,
) {
    /**
     * Whether an `Authorization` header carries the admin token. Always false when none is configured; the
     * comparison takes the same time whatever the guess.
     */
    public fun isAdmin(authorization: String?): Boolean {
        val expected = adminToken?.takeIf { it.length >= MIN_ADMIN_TOKEN } ?: return false
        val given = bearerToken(authorization) ?: return false
        return constantTimeEquals(sha256Hex(given), sha256Hex(expected))
    }

    public companion object {
        public const val MIN_ADMIN_TOKEN: Int = 32
    }
}

/** The token of an `Authorization: Bearer …` header, scheme matched case-insensitively. */
internal fun bearerToken(authorization: String?): String? = authorization
    ?.takeIf { it.length > BEARER.length && it.substring(0, BEARER.length).equals(BEARER, ignoreCase = true) }
    ?.substring(BEARER.length)
    ?.trim()

private const val BEARER = "Bearer "

@Serializable
public data class AdminCommand(val args: List<String>)

@Serializable
public data class AdminResult(val exitCode: Int, val output: List<String>)

/**
 * The whole REST API of plans 5.2–5.4 over [ServerServices], host-independent: the Cloudflare Durable Object
 * answers every request with it. It mirrors the Ktor routes of `:server` (`Routes.kt`, `AccountRoutes.kt`,
 * `ProfileRoutes.kt`, `GameRoutes.kt`) status for status, and the Ktor test suite runs against it too
 * (`./gradlew :server:routerTest`). The WebSocket itself is the host's: it redeems the tickets issued here.
 *
 * Synchronous on purpose: a Durable Object runs one request at a time, and nothing here awaits.
 */
public class ApiRouter(
    private val services: ServerServices,
    private val tickets: TicketBox,
    private val config: ApiConfig = ApiConfig(),
    /** One line per request and every unexpected error: never a token, a typed code or an address. */
    private val log: (String) -> Unit = {},
    /**
     * Runs each route's work. A Durable Object wraps it in `transactionSync`, since it cannot `BEGIN`: an unexpected
     * failure rolls the whole request back. A refusal ([ApiProblem]) is an answer: what a service's transaction wrote
     * before it is undone by that transaction ([writeTransaction], nested), what earlier ones committed stays, as on
     * Ktor (a flag that fell before the move came, then a 409).
     */
    private val transaction: (() -> ApiResponse) -> ApiResponse = { it() },
) {
    private val limiter = RateLimiter(config.limits) { services.clock.now().toEpochMilliseconds() }
    private val routes = buildRoutes()

    public fun handle(request: ApiRequest): ApiResponse = respond(request) { answer(request) }

    /**
     * An error the host answers itself, before the router could (a body over its limit): with the CORS headers and
     * the log line of every other answer.
     */
    public fun refuse(request: ApiRequest, status: Int, code: String): ApiResponse =
        respond(request) { error(status, code) }

    /**
     * For the host's own admin routes, which the router cannot answer because they wait on storage (R2 backups):
     * the same rate limits and token check as `POST /v1/admin/command`. `null` lets the host go ahead; otherwise the
     * refusal to send back, already logged.
     */
    public fun admitAdmin(request: ApiRequest): ApiResponse? {
        var admitted = false
        val response = respond(request) {
            try {
                limit(request, codes = true)
                checkAdmin(request)
                admitted = true
                ApiResponse(Status.OK)
            } catch (problem: ApiProblem) {
                error(problem.status, problem.code)
            }
        }
        return response.takeUnless { admitted }
    }

    private fun respond(request: ApiRequest, answer: () -> ApiResponse): ApiResponse {
        val started = TimeSource.Monotonic.markNow()
        val origin = request.header("Origin")
        val cors = cors(origin)
        val response = when {
            origin != null && cors == null -> ApiResponse(Status.FORBIDDEN)
            request.method == "OPTIONS" && origin != null -> preflight(request, cors.orEmpty())
            else -> answer().withHeaders(cors.orEmpty())
        }
        if (request.path != HEALTH) {
            val ms = started.elapsedNow().inWholeMilliseconds
            log("${response.status} ${request.method} ${redactPath(request.path)} ${ms}ms")
        }
        return response
    }

    /** Before matching: probing paths that do not exist counts too. */
    private fun limit(request: ApiRequest, codes: Boolean) {
        if (!limiter.allow("all", request.clientAddress, config.limits.perMinute)) throw ApiProblem.tooManyRequests()
        if (codes && !limiter.allow("codes", request.clientAddress, config.limits.codesPerMinute)) {
            throw ApiProblem.tooManyRequests()
        }
    }

    private fun checkAdmin(request: ApiRequest) {
        config.adminToken?.takeIf { it.length >= ApiConfig.MIN_ADMIN_TOKEN } ?: throw ApiProblem.notFound()
        if (!config.isAdmin(request.header("Authorization"))) throw ApiProblem.unauthorized()
    }

    private fun answer(request: ApiRequest): ApiResponse = try {
        limit(request, codes = false)
        val (route, params) = match(request)
        if (route.codes && !limiter.allow("codes", request.clientAddress, config.limits.codesPerMinute)) {
            throw ApiProblem.tooManyRequests()
        }
        transaction {
            try {
                route.handler(Call(request, params))
            } catch (problem: ApiProblem) {
                error(problem.status, problem.code)
            }
        }
    } catch (problem: ApiProblem) {
        error(problem.status, problem.code)
    } catch (
        // Throwable, as Ktor's handler: on Kotlin/JS a native JavaScript error (SQLite's, a TypeError) is no
        // Kotlin Exception, and would escape without the JSON answer, the CORS headers and the redacted log line.
        @Suppress("TooGenericExceptionCaught") failure: Throwable,
    ) {
        // The path only: a query string may carry a secret (a WebSocket ticket). The type, never the message.
        log("Unhandled error on ${request.method} ${redactPath(request.path)}: ${failure::class.simpleName ?: "Error"}")
        error(Status.INTERNAL, ErrorCodes.INTERNAL)
    }

    private fun match(request: ApiRequest): Pair<Route, Map<String, String>> {
        // Every segment counts, empty ones too, as in Ktor: `/v1/invites//X/redeem` and `/v1/me/` match nothing.
        val segments = request.path.removePrefix("/").split('/').map(::percentDecode)
        for (route in routes) {
            if (route.method != request.method || route.segments.size != segments.size) continue
            val params = mutableMapOf<String, String>()
            val matches = route.segments.zip(segments).all { (pattern, actual) ->
                if (pattern.startsWith("{")) {
                    if (actual.isEmpty()) return@all false
                    params[pattern.trim('{', '}')] = actual
                    true
                } else {
                    pattern == actual
                }
            }
            if (matches) return route to params
        }
        throw ApiProblem.notFound()
    }

    // ---- CORS, as Ktor's plugin does it for the web app's origins ------------------------------------------------

    /** The headers for an allowed [origin]; `null` when the browser's origin is not one of ours. */
    private fun cors(origin: String?): Map<String, String>? {
        origin ?: return emptyMap()
        if (config.allowedOrigins.none { it.origin == origin }) return null
        return mapOf("Access-Control-Allow-Origin" to origin, "Vary" to "Origin")
    }

    private fun preflight(request: ApiRequest, cors: Map<String, String>): ApiResponse {
        val method = request.header("Access-Control-Request-Method")
        val asked = request.header("Access-Control-Request-Headers").orEmpty()
            .split(',').map { it.trim().lowercase() }.filter(String::isNotEmpty)
        if (method !in CORS_METHODS || !asked.all { it in CORS_HEADERS }) return ApiResponse(Status.FORBIDDEN)
        return ApiResponse(
            Status.OK,
            headers = cors + mapOf(
                "Access-Control-Allow-Methods" to CORS_METHODS.sorted().joinToString(", "),
                "Access-Control-Allow-Headers" to "Authorization, Content-Type",
                "Access-Control-Max-Age" to "86400",
            ),
        )
    }

    // ---- The routes --------------------------------------------------------------------------------------------

    private fun buildRoutes(): List<Route> = RouteTable().apply {
        get(HEALTH) {
            services.health()
            json(Status.OK, Health("ok"))
        }
        get("/v1/me") {
            val me = services.me(signedIn()) ?: throw ApiProblem.unauthorized()
            json(Status.OK, me)
        }
        accountRoutes()
        profileRoutes()
        challengeRoutes()
        gameRoutes()
        post("/v1/events/ticket") { json(Status.CREATED, tickets.issue(signedIn())) }
        post("/v1/admin/command", codes = true) { admin() }
    }.routes

    private fun RouteTable.accountRoutes() {
        // Anonymous for a new family; signed in as the family's adult to bring more children. A token that does not
        // check out is refused rather than treated as anonymous: it would start a second family.
        post("/v1/invites/{code}/redeem", codes = true) {
            val caller = request.header("Authorization")?.let { signedIn() }
            val body = receive<RedeemInviteRequest>()
            json(Status.CREATED, services.invites.redeem(param("code"), body, caller))
        }
        delete("/v1/invites/{inviteId}") {
            services.revokeInvite(withRole(Role.OWNER, Role.PARENT), param("inviteId"))
            noContent()
        }
        get("/v1/clubs") { json(Status.OK, services.clubsOf(signedIn())) }
        get("/v1/family") { json(Status.OK, services.family(signedIn())) }
        get("/v1/clubs/{clubId}/members") {
            val principal = inClub(ClubRole.MEMBER)
            json(Status.OK, services.members(principal, param("clubId")))
        }
        post("/v1/clubs/{clubId}/invites") {
            val principal = inClub(ClubRole.CLUB_ADMIN)
            val body = receive<CreateInviteRequest>()
            json(
                Status.CREATED,
                services.invites.create(param("clubId"), principal.profileId, body.maxUses, body.validForDays),
            )
        }
        get("/v1/clubs/{clubId}/invites") {
            inClub(ClubRole.CLUB_ADMIN)
            json(Status.OK, services.invites.list(param("clubId")))
        }
        post("/v1/devices/link", codes = true) {
            json(Status.CREATED, services.deviceLinks.link(receive<LinkDeviceRequest>()))
        }
        delete("/v1/me/session") {
            services.tokens.revoke(signedIn().sessionId)
            noContent()
        }
        post("/v1/devices/link-code") {
            val principal = withRole(Role.OWNER, Role.PARENT)
            val body = receive<LinkCodeRequest>()
            json(Status.CREATED, services.deviceLinks.createCode(principal, body.profileIds))
        }
        get("/v1/devices") { json(Status.OK, services.devices(withRole(Role.OWNER, Role.PARENT))) }
        delete("/v1/devices/{sessionId}") {
            services.revokeDevice(withRole(Role.OWNER, Role.PARENT), param("sessionId"))
            noContent()
        }
    }

    private fun RouteTable.profileRoutes() {
        val profiles = services.profiles
        post("/v1/family/children") {
            val principal = withRole(Role.OWNER, Role.PARENT)
            json(Status.CREATED, profiles.addChild(principal, receive<AddChildRequest>()))
        }
        delete("/v1/family") {
            profiles.eraseFamily(withRole(Role.OWNER, Role.PARENT))
            noContent()
        }
        patch("/v1/profiles/{id}") {
            val principal = withRole(Role.OWNER, Role.PARENT)
            json(Status.OK, profiles.update(principal, param("id"), receive<ProfileUpdate>()))
        }
        delete("/v1/profiles/{id}") {
            profiles.erase(withRole(Role.OWNER, Role.PARENT), param("id"))
            noContent()
        }
        post("/v1/clubs/{clubId}/members") {
            val principal = withRole(Role.OWNER, Role.PARENT)
            profiles.join(principal, param("clubId"), receive<ClubMemberRequest>().profileId)
            noContent()
        }
        delete("/v1/clubs/{clubId}/members/{profileId}") {
            services.leaveClub(withRole(Role.OWNER, Role.PARENT), param("clubId"), param("profileId"))
            noContent()
        }
        post("/v1/reports") {
            val principal = signedIn()
            profiles.report(principal, receive<ReportRequest>())
            noContent()
        }
    }

    private fun RouteTable.challengeRoutes() {
        val challenges = services.challenges
        post("/v1/challenges") {
            val me = child()
            json(Status.CREATED, challenges.create(me, receive<ChallengeRequest>()))
        }
        get("/v1/challenges") { json(Status.OK, challenges.pending(child())) }
        post("/v1/challenges/{id}/accept") {
            val me = child()
            val gameId = challenges.accept(param("id"), me)
            json(Status.CREATED, services.games.get(gameId, me))
        }
        post("/v1/challenges/{id}/decline") {
            challenges.decline(param("id"), child())
            noContent()
        }
        delete("/v1/challenges/{id}") {
            challenges.cancel(param("id"), child())
            noContent()
        }
        post("/v1/blocks") {
            val me = child()
            services.blocks.block(me, receive<BlockRequest>().profileId)
            noContent()
        }
        get("/v1/blocks") { json(Status.OK, services.blocks.list(child())) }
        delete("/v1/blocks/{id}") {
            services.blocks.unblock(child(), param("id"))
            noContent()
        }
    }

    private fun RouteTable.gameRoutes() {
        val games = services.games
        get("/v1/games") {
            val me = child()
            val status = when (request.query["status"]) {
                null, "active" -> GameStatus.ACTIVE
                "finished" -> GameStatus.FINISHED
                else -> throw ApiProblem.badRequest()
            }
            json(Status.OK, games.list(me, status))
        }
        get("/v1/games/{id}") { json(Status.OK, games.get(param("id"), child())) }
        post("/v1/games/{id}/moves") {
            val me = child()
            val body = receive<MoveRequest>()
            json(Status.OK, games.move(param("id"), me, body.ply, body.uci))
        }
        post("/v1/games/{id}/resign") { json(Status.OK, games.resign(param("id"), child())) }
        post("/v1/games/{id}/draw-offer") { json(Status.OK, games.offerDraw(param("id"), child())) }
        post("/v1/games/{id}/draw-decline") { json(Status.OK, games.declineDraw(param("id"), child())) }
        post("/v1/games/{id}/reactions") {
            val me = child()
            games.react(param("id"), me, receive<ReactionRequest>().reactionId)
            noContent()
        }
    }

    /** The [AdminCli] for a host without a shell, behind a long secret token compared in constant time. */
    private fun Call.admin(): ApiResponse {
        checkAdmin(request)
        val command = receive<AdminCommand>()
        val output = mutableListOf<String>()
        val exitCode = AdminCli(services.database, services.clock, output::add).run(command.args)
        return json(Status.OK, AdminResult(exitCode, output))
    }

    // ---- One request -------------------------------------------------------------------------------------------

    private inner class Call(val request: ApiRequest, private val params: Map<String, String>) {
        private var principal: DevicePrincipal? = null

        fun param(name: String): String = params[name].orEmpty()

        fun bearer(): String? = bearerToken(request.header("Authorization"))

        /** Anyone without a valid device token gets 401. */
        fun signedIn(): DevicePrincipal = principal ?: (
            bearer()?.let(services.tokens::authenticate)
                ?: throw ApiProblem.unauthorized()
        ).also { principal = it }

        /** Only these server roles; anyone else gets 403. */
        fun withRole(vararg roles: Role): DevicePrincipal =
            signedIn().also { ensure(it.role in roles) { ApiProblem.forbidden() } }

        fun child(): String = withRole(Role.CHILD).profileId

        /**
         * Only the club's members, or its admins when [role] is [ClubRole.CLUB_ADMIN]. A profile outside the club
         * gets 404, not 403: whether a club exists is itself none of their business (docs/SAFETY_PRIVACY.md).
         */
        fun inClub(role: ClubRole): DevicePrincipal {
            val principal = signedIn()
            val actual = services.clubRoleOf(principal, param("clubId")) ?: throw ApiProblem.notFound()
            ensure(role != ClubRole.CLUB_ADMIN || actual == ClubRole.CLUB_ADMIN) { ApiProblem.forbidden() }
            return principal
        }

        /** The body as [T]; missing or malformed, a 400. */
        inline fun <reified T> receive(): T {
            val body = request.body?.takeIf(String::isNotBlank)
            val value = body?.let {
                try {
                    ApiJson.decodeFromString(serializer<T>(), it)
                } catch (_: SerializationException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
            return value ?: throw ApiProblem.badRequest()
        }

        inline fun <reified T> json(status: Int, value: T): ApiResponse = jsonOf(status, serializer<T>(), value)

        fun noContent(): ApiResponse = ApiResponse(Status.NO_CONTENT)
    }

    private class Route(
        val method: String,
        val segments: List<String>,
        val codes: Boolean,
        val handler: Call.() -> ApiResponse,
    )

    private inner class RouteTable {
        val routes = mutableListOf<Route>()

        fun get(path: String, codes: Boolean = false, handler: Call.() -> ApiResponse) = add(
            "GET",
            path,
            codes,
            handler,
        )

        fun post(path: String, codes: Boolean = false, handler: Call.() -> ApiResponse) =
            add("POST", path, codes, handler)

        fun patch(path: String, handler: Call.() -> ApiResponse) = add("PATCH", path, false, handler)

        fun delete(path: String, handler: Call.() -> ApiResponse) = add("DELETE", path, false, handler)

        private fun add(method: String, path: String, codes: Boolean, handler: Call.() -> ApiResponse) {
            routes += Route(method, path.trim('/').split('/'), codes, handler)
        }
    }

    @Serializable
    private data class Health(val status: String)

    private companion object {
        const val HEALTH = "/health"
        val CORS_METHODS = setOf("GET", "POST", "HEAD", "DELETE", "PATCH")

        /** Asked for in `Access-Control-Request-Headers`; the CORS-safelisted ones are always fine. */
        val CORS_HEADERS = setOf("authorization", "content-type", "accept", "accept-language", "content-language")
    }
}

private val JSON_HEADERS = mapOf("Content-Type" to "application/json; charset=UTF-8")

private fun <T> jsonOf(status: Int, serializer: KSerializer<T>, value: T): ApiResponse =
    ApiResponse(status, ApiJson.encodeToString(serializer, value), JSON_HEADERS)

private fun error(status: Int, code: String): ApiResponse = jsonOf(status, ApiError.serializer(), ApiError(code))

private fun constantTimeEquals(a: String, b: String): Boolean {
    if (a.length != b.length) return false
    var difference = 0
    for (i in a.indices) difference = difference or (a[i].code xor b[i].code)
    return difference == 0
}

/** `%C3%B3` → `ó`, as Ktor decodes path segments. A malformed escape is a bad request. */
internal fun percentDecode(segment: String): String {
    if ('%' !in segment) return segment
    val bytes = mutableListOf<Byte>()
    var i = 0
    while (i < segment.length) {
        if (segment[i] == '%') {
            ensure(i + ESCAPE <= segment.length) { ApiProblem.badRequest() }
            val hex = segment.substring(i + 1, i + ESCAPE)
            // Two hex digits exactly: toInt alone would take `%+A` or `%-1`.
            ensure(hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) { ApiProblem.badRequest() }
            bytes += hex.toInt(HEX).toByte()
            i += ESCAPE
        } else {
            // The run up to the next escape in one go, so a character outside the BMP (a surrogate pair) stays whole.
            val end = segment.indexOf('%', i).takeIf { it >= 0 } ?: segment.length
            bytes += segment.substring(i, end).encodeToByteArray().toList()
            i = end
        }
    }
    return bytes.toByteArray().decodeToString()
}

private const val HEX = 16

/** The length of an escape: `%` and two hex digits. */
private const val ESCAPE = 3

/**
 * Requests per client address in fixed windows of `limits.period`, in memory, as Ktor's rate limiter counts them.
 * Losing the counts on a restart (or when a Durable Object hibernates) only ever lets a little more through.
 */
internal class RateLimiter(private val limits: RateLimits, private val now: () -> Long) {
    private val windows = mutableMapOf<String, Window>()

    fun allow(bucket: String, address: String, limit: Int): Boolean {
        val time = now()
        val period = limits.period.inWholeMilliseconds
        if (windows.size > MAX_TRACKED) {
            windows.entries.removeAll { time - it.value.start >= period }
            // Still too many live windows (that many addresses in one period): forget them all rather than grow
            // without bound. As after a restart, it only lets a little more through.
            if (windows.size > MAX_TRACKED) windows.clear()
        }
        val key = "$bucket|$address"
        val window = windows[key]?.takeIf { time - it.start < period } ?: Window(time).also { windows[key] = it }
        if (window.used >= limit) return false
        window.used++
        return true
    }

    private class Window(val start: Long) {
        var used = 0
    }

    private companion object {
        const val MAX_TRACKED = 10_000
    }
}
