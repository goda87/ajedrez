package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.BlockRequest
import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ChallengeView
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.EventTicket
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.MoveRequest
import com.goda87.ajedrez.api.PlayedMove
import com.goda87.ajedrez.api.PlayerColor
import com.goda87.ajedrez.api.ReactionRequest
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.ServerEvent
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeout

class EventsTest {
    private class Pair2 {
        val server = TestServer(ServerConfig(sessionCheck = 100.milliseconds))
        val alba = server.profile(nickname = "Alba")
        val carla = server.profile(nickname = "Carla")
        val albaToken = server.token(alba)
        val carlaToken = server.token(carla)

        init {
            val club = server.club(server.profile(Role.OWNER))
            server.join(club, alba)
            server.join(club, carla)
        }
    }

    private suspend fun ApplicationTestBuilder.listen(
        client: HttpClient,
        token: String,
        block: suspend DefaultClientWebSocketSession.() -> Unit,
    ) {
        val ticket = client.postAs("/v1/events/ticket", Unit, token).body<EventTicket>().ticket
        createClient { install(WebSockets) }.webSocket("/v1/events?ticket=$ticket") {
            assertEquals(ServerEvent.Ready, next())
            block()
        }
    }

    private suspend fun DefaultClientWebSocketSession.next(): ServerEvent = withTimeout(5.seconds) {
        val frame = incoming.receive()
        ApiJson.decodeFromString(ServerEvent.serializer(), (frame as Frame.Text).readText())
    }

    @Test
    fun theChallengedChildHearsOfTheChallengeAndTheChallengerOfTheAnswer() {
        val p = Pair2()
        p.server.run { client ->
            listen(client, p.carlaToken) {
                val challenge = client.postAs(
                    "/v1/challenges",
                    ChallengeRequest(p.carla),
                    p.albaToken,
                ).body<ChallengeView>()
                assertEquals(ServerEvent.ChallengeReceived(challenge), next())
            }
            val challenge = client.getAs("/v1/challenges", p.albaToken).body<List<ChallengeView>>().single()
            listen(client, p.albaToken) {
                val game = client.postAs("/v1/challenges/${challenge.id}/accept", Unit, p.carlaToken).body<GameView>()
                assertEquals(ServerEvent.ChallengeAccepted(challenge.id, game.id), next())
            }
        }
    }

    @Test
    fun eachMoveReachesTheOpponentAndTheEndReachesBoth() {
        val p = Pair2()
        val challenges = p.server.dependencies.challenges
        val gameId = challenges.accept(
            challenges.create(p.alba, ChallengeRequest(p.carla, color = ColorChoice.WHITE)).id,
            p.carla,
        )
        p.server.run { client ->
            listen(client, p.carlaToken) {
                client.postAs("/v1/games/$gameId/moves", MoveRequest(0, "e2e4"), p.albaToken)
                val move = assertIs<ServerEvent.MovePlayed>(next())
                assertEquals(PlayedMove(0, "e2e4", "e4"), move.move)
                client.postAs("/v1/games/$gameId/reactions", ReactionRequest("good_move"), p.albaToken)
                assertEquals(ServerEvent.Reaction(gameId, PlayerColor.WHITE, "good_move"), next())
                client.postAs("/v1/games/$gameId/resign", Unit, p.albaToken)
                assertEquals(ServerEvent.GameFinished(gameId, "0-1", "RESIGNATION"), next())
            }
        }
    }

    @Test
    fun aBlockSilencesReactionsWithoutTellingTheSender() {
        val p = Pair2()
        val challenges = p.server.dependencies.challenges
        val gameId = challenges.accept(challenges.create(p.alba, ChallengeRequest(p.carla)).id, p.carla)
        p.server.run { client ->
            client.postAs("/v1/blocks", BlockRequest(p.alba), p.carlaToken)
            listen(client, p.carlaToken) {
                val sent = client.postAs("/v1/games/$gameId/reactions", ReactionRequest("oops"), p.albaToken)
                assertEquals(HttpStatusCode.NoContent, sent.status, "Alba cannot tell she is blocked")
                client.postAs("/v1/games/$gameId/resign", Unit, p.carlaToken)
                assertIs<ServerEvent.GameFinished>(next(), "the reaction never arrived")
            }
        }
    }

    @Test
    fun theStreamNeedsAFreshTicketUsedOnce() {
        val p = Pair2()
        p.server.run { client ->
            val ws = createClient { install(WebSockets) }
            ws.webSocket("/v1/events") {
                assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, closeReason.await()?.code)
            }
            ws.webSocket("/v1/events?ticket=forged") {
                assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, closeReason.await()?.code)
            }

            val ticket = client.postAs("/v1/events/ticket", Unit, p.albaToken).body<EventTicket>().ticket
            ws.webSocket("/v1/events?ticket=$ticket") { assertEquals(ServerEvent.Ready, next()) }
            ws.webSocket("/v1/events?ticket=$ticket") {
                assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, closeReason.await()?.code, "used once")
            }
            val late = client.postAs("/v1/events/ticket", Unit, p.albaToken).body<EventTicket>().ticket
            p.server.clock.instant += EventTickets.LIFETIME
            ws.webSocket("/v1/events?ticket=$late") {
                assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, closeReason.await()?.code)
            }
            assertEquals(HttpStatusCode.Unauthorized, client.postAs("/v1/events/ticket", Unit).status)
        }
    }

    @Test
    fun aTicketDoesNotOutliveItsSession() {
        val p = Pair2()
        p.server.run { client ->
            val ticket = client.postAs("/v1/events/ticket", Unit, p.albaToken).body<EventTicket>().ticket
            client.deleteAs("/v1/me/session", p.albaToken)
            createClient { install(WebSockets) }.webSocket("/v1/events?ticket=$ticket") {
                assertEquals(null, incoming.receiveCatching().getOrNull(), "not even `ready`: signed out since")
                assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, closeReason.await()?.code)
            }
        }
    }

    @Test
    fun revokingTheDeviceClosesItsStream() {
        val p = Pair2()
        p.server.run { client ->
            listen(client, p.albaToken) {
                client.deleteAs("/v1/me/session", p.albaToken)
                val reason = withTimeout(5.seconds) { closeReason.await() }
                assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason?.code)
            }
        }
    }
}
