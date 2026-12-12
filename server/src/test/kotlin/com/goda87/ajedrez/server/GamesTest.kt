package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.MoveRequest
import com.goda87.ajedrez.api.PlayerColor
import com.goda87.ajedrez.api.ReactionRequest
import com.goda87.ajedrez.api.Role
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

class GamesTest {
    /** Alba (white) and Carla (black), clubmates, in a game. */
    private class Table(daysPerMove: Int? = null) {
        val server = TestServer()
        val alba = server.profile(nickname = "Alba")
        val carla = server.profile(nickname = "Carla")
        val bruno = server.profile(nickname = "Bruno", familyOf = alba)
        val white = server.token(alba)
        val black = server.token(carla)
        val gameId: String

        init {
            val club = server.club(server.profile(Role.OWNER))
            server.join(club, alba)
            server.join(club, carla)
            val challenges = server.dependencies.challenges
            val challenge = challenges.create(
                alba,
                ChallengeRequest(carla, color = ColorChoice.WHITE, daysPerMove = daysPerMove),
            )
            gameId = challenges.accept(challenge.id, carla)
        }

        suspend fun HttpClient.move(token: String, ply: Int, uci: String) =
            postAs("/v1/games/$gameId/moves", MoveRequest(ply, uci), token)
    }

    @Test
    fun aGameIsPlayedToMateWithEveryMoveCheckedByTheServer() {
        val t = Table()
        t.server.run { client ->
            with(t) {
                listOf(white to "f2f3", black to "e7e5", white to "g2g4").forEachIndexed { ply, (token, uci) ->
                    assertEquals(HttpStatusCode.OK, client.move(token, ply, uci).status, uci)
                }
                val mate = client.move(black, 3, "d8h4").body<GameView>()
                assertEquals(GameStatus.FINISHED, mate.status)
                assertEquals("0-1" to "CHECKMATE", mate.result to mate.reason)
                assertEquals(listOf("f3", "e5", "g4", "Qh4#"), mate.moves.map { it.san })
                assertEquals(ApiError(ErrorCodes.GAME_OVER), client.move(white, 4, "e2e4").body())
                val finished = client.getAs("/v1/games?status=finished", white).body<List<GameView>>()
                assertEquals(listOf(t.gameId), finished.map { it.id })
                assertEquals(emptyList(), client.getAs("/v1/games", white).body<List<GameView>>())
            }
        }
    }

    @Test
    fun illegalMovesWrongTurnsAndWrongPliesAreRefused() {
        val t = Table()
        t.server.run { client ->
            with(t) {
                val illegal = client.move(white, 0, "e2e5")
                assertEquals(HttpStatusCode.UnprocessableEntity, illegal.status)
                assertEquals(ApiError(ErrorCodes.ILLEGAL_MOVE), illegal.body())
                assertEquals(ApiError(ErrorCodes.ILLEGAL_MOVE), client.move(white, 0, "zz").body())
                assertEquals(ApiError(ErrorCodes.NOT_YOUR_TURN), client.move(black, 0, "e7e5").body())
                assertEquals(ApiError(ErrorCodes.PLY_CONFLICT), client.move(white, 3, "e2e4").body())
                assertEquals(HttpStatusCode.BadRequest, client.move(white, -1, "e2e4").status, "not a 500")

                assertEquals(HttpStatusCode.OK, client.move(white, 0, "e2e4").status)
                val retry = client.move(white, 0, "e2e4")
                assertEquals(HttpStatusCode.OK, retry.status, "the same move again: a retry")
                assertEquals(1, retry.body<GameView>().moves.size, "played once")
                assertEquals(HttpStatusCode.Conflict, client.move(white, 0, "d2d4").status)
                assertEquals(HttpStatusCode.Conflict, client.move(black, 0, "e2e4").status, "not their move to retry")
            }
        }
    }

    @Test
    fun onlyThePlayersSeeTheGame() {
        val t = Table()
        t.server.run { client ->
            assertEquals(HttpStatusCode.OK, client.getAs("/v1/games/${t.gameId}", t.black).status)
            val sibling = client.getAs("/v1/games/${t.gameId}", t.server.token(t.bruno))
            assertEquals(HttpStatusCode.NotFound, sibling.status, "not even a player's brother")
            val move = client.postAs("/v1/games/${t.gameId}/moves", MoveRequest(0, "e2e4"), t.server.token(t.bruno))
            assertEquals(HttpStatusCode.NotFound, move.status)
            assertEquals(emptyList(), client.getAs("/v1/games", t.server.token(t.bruno)).body<List<GameView>>())
        }
    }

    @Test
    fun anOutsiderLookingAtAnOverdueGameChangesNothing() {
        val t = Table(daysPerMove = 1)
        t.server.run { client ->
            t.server.clock.instant += 2.days
            assertEquals(HttpStatusCode.NotFound, client.getAs("/v1/games/${t.gameId}", t.server.token(t.bruno)).status)
            val row = t.server.dependencies.database.gameQueries.gameById(t.gameId).executeAsOne()
            assertEquals(GameStatus.ACTIVE.name, row.status, "settled only for its players")
            val lost = client.getAs("/v1/games/${t.gameId}", t.black).body<GameView>()
            assertEquals("0-1" to "TIMEOUT", lost.result to lost.reason, "white never moved")
        }
    }

    @Test
    fun resigningEndsTheGameForTheOpponent() {
        val t = Table()
        t.server.run { client ->
            val resigned = client.postAs("/v1/games/${t.gameId}/resign", Unit, t.black).body<GameView>()
            assertEquals("1-0" to "RESIGNATION", resigned.result to resigned.reason)
            assertEquals(HttpStatusCode.Conflict, client.postAs("/v1/games/${t.gameId}/resign", Unit, t.white).status)
        }
    }

    @Test
    fun drawsAreOfferedDeclinedOrAgreed() {
        val t = Table()
        t.server.run { client ->
            with(t) {
                val path = "/v1/games/$gameId"
                assertEquals(
                    PlayerColor.WHITE,
                    client.postAs("$path/draw-offer", Unit, white).body<GameView>().drawOfferedBy,
                )
                assertEquals(
                    ApiError(ErrorCodes.NO_DRAW_OFFER),
                    client.postAs("$path/draw-decline", Unit, white).body(),
                )
                assertEquals(null, client.postAs("$path/draw-decline", Unit, black).body<GameView>().drawOfferedBy)

                client.postAs("$path/draw-offer", Unit, white)
                client.move(white, 0, "e2e4")
                assertEquals(
                    PlayerColor.WHITE,
                    client.getAs(path, black).body<GameView>().drawOfferedBy,
                    "black has not answered",
                )
                assertEquals(null, client.move(black, 1, "e7e5").body<GameView>().drawOfferedBy, "moving declines it")

                client.postAs("$path/draw-offer", Unit, black)
                val agreed = client.postAs("$path/draw-offer", Unit, white).body<GameView>()
                assertEquals("1/2-1/2" to "AGREEMENT", agreed.result to agreed.reason)
            }
        }
    }

    @Test
    fun runningOutOfDaysPerMoveLosesTheGame() {
        val t = Table(daysPerMove = 1)
        t.server.run { client ->
            with(t) {
                client.move(white, 0, "e2e4")
                val waiting = client.getAs("/v1/games", white).body<List<GameView>>().single()
                assertEquals(false, waiting.yourTurn)
                assertEquals(
                    t.server.clock.instant.toEpochMilliseconds() + 1.days.inWholeMilliseconds,
                    waiting.moveDeadline,
                )
                assertEquals(true, client.getAs("/v1/games", black).body<List<GameView>>().single().yourTurn, "te toca")

                t.server.clock.instant += 23.hours
                assertEquals(GameStatus.ACTIVE, client.getAs("/v1/games/$gameId", white).body<GameView>().status)
                t.server.clock.instant += 1.hours
                assertEquals(emptyList(), client.getAs("/v1/games", white).body<List<GameView>>())
                val lost = client.getAs("/v1/games/$gameId", black).body<GameView>()
                assertEquals("1-0" to "TIMEOUT", lost.result to lost.reason)
                assertEquals(ApiError(ErrorCodes.GAME_OVER), client.move(black, 1, "e7e5").body())
            }
        }
    }

    @Test
    fun reactionsComeFromTheListAndAreThrottled() {
        val t = Table()
        t.server.run { client ->
            val path = "/v1/games/${t.gameId}/reactions"
            assertEquals(
                ApiError(ErrorCodes.UNKNOWN_REACTION),
                client.postAs(path, ReactionRequest("you suck"), t.white).body(),
            )
            assertEquals(HttpStatusCode.NoContent, client.postAs(path, ReactionRequest("hello"), t.white).status)
            assertEquals(HttpStatusCode.TooManyRequests, client.postAs(path, ReactionRequest("wow"), t.white).status)
            t.server.clock.instant += Games.REACTION_GAP
            assertEquals(HttpStatusCode.NoContent, client.postAs(path, ReactionRequest("wow"), t.white).status)
            assertEquals(
                HttpStatusCode.NotFound,
                client.postAs(path, ReactionRequest("wow"), t.server.token(t.bruno)).status,
            )
        }
    }
}
