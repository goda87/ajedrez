package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.BlockRequest
import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.api.MoveRequest
import com.goda87.ajedrez.api.ReactionRequest
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.ServerEvent
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Challenges, games, blocks and the event stream (plan 5.3). Children play; adults have their own screens (5.4).

internal fun Route.challengeRoutes(dependencies: ServerDependencies) {
    val challenges = dependencies.challenges
    signedIn {
        withRole(Role.CHILD) {
            route("/v1/challenges") {
                post {
                    val request = call.receive<ChallengeRequest>()
                    val me = call.devicePrincipal().profileId
                    call.respond(HttpStatusCode.Created, io { challenges.create(me, request) })
                }
                get { call.respond(io { challenges.pending(call.devicePrincipal().profileId) }) }
                post("/{id}/accept") {
                    val me = call.devicePrincipal().profileId
                    val gameId = io { challenges.accept(call.id(), me) }
                    call.respond(HttpStatusCode.Created, io { dependencies.games.get(gameId, me) })
                }
                post("/{id}/decline") {
                    io { challenges.decline(call.id(), call.devicePrincipal().profileId) }
                    call.respond(HttpStatusCode.NoContent)
                }
                delete("/{id}") {
                    io { challenges.cancel(call.id(), call.devicePrincipal().profileId) }
                    call.respond(HttpStatusCode.NoContent)
                }
            }
            route("/v1/blocks") {
                post {
                    val request = call.receive<BlockRequest>()
                    io { dependencies.blocks.block(call.devicePrincipal().profileId, request.profileId) }
                    call.respond(HttpStatusCode.NoContent)
                }
                get { call.respond(io { dependencies.blocks.list(call.devicePrincipal().profileId) }) }
                delete("/{id}") {
                    io { dependencies.blocks.unblock(call.devicePrincipal().profileId, call.id()) }
                    call.respond(HttpStatusCode.NoContent)
                }
            }
        }
    }
}

internal fun Route.gameRoutes(dependencies: ServerDependencies) {
    val games = dependencies.games
    signedIn {
        withRole(Role.CHILD) {
            route("/v1/games") {
                get {
                    val status = when (call.request.queryParameters["status"]) {
                        null, "active" -> GameStatus.ACTIVE
                        "finished" -> GameStatus.FINISHED
                        else -> throw ApiProblem.badRequest()
                    }
                    call.respond(io { games.list(call.devicePrincipal().profileId, status) })
                }
                get("/{id}") { call.respond(io { games.get(call.id(), call.devicePrincipal().profileId) }) }
                post("/{id}/moves") {
                    val request = call.receive<MoveRequest>()
                    val me = call.devicePrincipal().profileId
                    call.respond(io { games.move(call.id(), me, request.ply, request.uci) })
                }
                post("/{id}/resign") {
                    call.respond(io { games.resign(call.id(), call.devicePrincipal().profileId) })
                }
                post("/{id}/draw-offer") {
                    call.respond(io { games.offerDraw(call.id(), call.devicePrincipal().profileId) })
                }
                post("/{id}/draw-decline") {
                    call.respond(io { games.declineDraw(call.id(), call.devicePrincipal().profileId) })
                }
                post("/{id}/reactions") {
                    val request = call.receive<ReactionRequest>()
                    io { games.react(call.id(), call.devicePrincipal().profileId, request.reactionId) }
                    call.respond(HttpStatusCode.NoContent)
                }
            }
        }
    }
}

/**
 * `WS /v1/events?ticket=…`: the profile's live events as JSON ([ServerEvent]). The ticket comes from
 * `POST /v1/events/ticket`. The stream starts with [ServerEvent.Ready] and closes when the session is revoked
 * (checked every `ServerConfig.sessionCheck`). Nothing is replayed: on (re)connecting the app reloads the REST
 * state.
 */
internal fun Route.eventRoutes(dependencies: ServerDependencies) {
    signedIn {
        post("/v1/events/ticket") {
            call.respond(HttpStatusCode.Created, dependencies.tickets.issue(call.devicePrincipal()))
        }
    }
    eventSocket(dependencies)
}

/** The WebSocket half of [eventRoutes]; the tests also mount it in front of :server:core's `ApiRouter`. */
internal fun Route.eventSocket(dependencies: ServerDependencies) {
    webSocket("/v1/events") {
        val principal = call.request.queryParameters["ticket"]?.let(dependencies.tickets::redeem)
        // The ticket holds the session as it was when issued: a device revoked since then gets nothing.
        if (principal == null || !io { dependencies.tokens.isActive(principal.sessionId) }) {
            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, ErrorCodes.UNAUTHORIZED))
            return@webSocket
        }
        dependencies.presence.connected(principal.profileId)
        var forward: Job? = null
        var watch: Job? = null
        try {
            forward = launch {
                dependencies.hub.events(principal.profileId)
                    .onSubscription { emit(ServerEvent.Ready) }
                    .collect { send(Frame.Text(ApiJson.encodeToString(ServerEvent.serializer(), it))) }
            }
            watch = launch {
                while (true) {
                    delay(dependencies.config.sessionCheck)
                    if (!withContext(Dispatchers.IO) { dependencies.tokens.isActive(principal.sessionId) }) {
                        close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, ErrorCodes.UNAUTHORIZED))
                        break
                    }
                }
            }
            // The app sends nothing that matters; reading keeps the connection's pings and closing going.
            incoming.consumeEach { }
        } finally {
            // Whatever happens, the player stops counting as connected (the disconnect fallback relies on it).
            dependencies.presence.disconnected(principal.profileId)
            forward?.cancel()
            watch?.cancel()
        }
    }
}

private fun RoutingCall.id(): String = parameters["id"].orEmpty()
