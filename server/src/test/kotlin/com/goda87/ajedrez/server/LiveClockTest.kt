package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.MoveRequest
import com.goda87.ajedrez.api.Role
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class LiveClockTest {
    /** Alba (white) and Carla (black), clubmates, in a live game, both with the app open. */
    private class Table {
        val server = TestServer()
        val alba = server.profile(nickname = "Alba")
        val carla = server.profile(nickname = "Carla")
        val white = server.token(alba)
        val black = server.token(carla)
        val presence = server.dependencies.presence
        val gameId: String

        init {
            val club = server.club(server.profile(Role.OWNER))
            server.join(club, alba)
            server.join(club, carla)
            presence.connected(alba)
            presence.connected(carla)
            val challenges = server.dependencies.challenges
            val challenge = challenges.create(
                alba,
                ChallengeRequest(carla, mode = GameMode.LIVE, color = ColorChoice.WHITE),
            )
            gameId = challenges.accept(challenge.id, carla)
        }

        fun pass(time: Duration) {
            server.clock.instant += time
        }

        suspend fun HttpClient.move(token: String, ply: Int, uci: String) =
            postAs("/v1/games/$gameId/moves", MoveRequest(ply, uci), token)

        suspend fun HttpClient.game(token: String) = getAs("/v1/games/$gameId", token).body<GameView>()
    }

    @Test
    fun eachMoveSpendsTheMoversTimeAndAddsTheIncrement() {
        val t = Table()
        t.server.run { client ->
            with(t) {
                val start = client.game(white)
                assertEquals(10.minutes.inWholeMilliseconds to 10.minutes.inWholeMilliseconds, start.clocks())
                assertEquals(start.serverNow, start.clockStartedAt, "white's clock runs from the start")

                pass(30.seconds)
                val afterWhite = client.move(white, 0, "e2e4").body<GameView>()
                assertEquals((10.minutes - 25.seconds).inWholeMilliseconds, afterWhite.whiteClockMs, "-30 s +5 s")
                assertEquals(10.minutes.inWholeMilliseconds, afterWhite.blackClockMs)

                pass(1.minutes)
                val afterBlack = client.move(black, 1, "e7e5").body<GameView>()
                assertEquals((10.minutes - 55.seconds).inWholeMilliseconds, afterBlack.blackClockMs)
                assertEquals(afterWhite.whiteClockMs, afterBlack.whiteClockMs, "white's clock stood still")
            }
        }
    }

    @Test
    fun theSideToMoveLosesWhenTheirClockRunsOutEvenIfNobodyLooks() {
        val t = Table()
        t.server.run { client ->
            with(t) {
                client.move(white, 0, "e2e4")
                pass(10.minutes - 1.seconds)
                server.dependencies.games.sweepLive()
                assertEquals(GameStatus.ACTIVE, client.game(white).status, "black still has a second")
                pass(1.seconds)
                server.dependencies.games.sweepLive()
                val over = client.game(white)
                assertEquals(GameStatus.FINISHED to "1-0", over.status to over.result)
                assertEquals("TIMEOUT", over.reason)
                assertNull(over.clockStartedAt, "no clock runs in a finished game")
            }
        }
    }

    @Test
    fun aMoveAfterTheFlagFellLosesInsteadOfBeingPlayed() {
        val t = Table()
        t.server.run { client ->
            with(t) {
                pass(10.minutes + 1.seconds)
                val late = client.move(white, 0, "e2e4")
                assertEquals(HttpStatusCode.Conflict, late.status)
                assertEquals(ApiError(ErrorCodes.GAME_OVER), late.body())
                val over = client.game(black)
                assertEquals("0-1" to "TIMEOUT", over.result to over.reason)
                assertEquals(emptyList(), over.moves)
                assertEquals(0L to 10.minutes.inWholeMilliseconds, over.clocks(), "the loser's clock shows 0:00")
                assertEquals(over.clockStartedAt, null)
            }
        }
    }

    @Test
    fun aPlayerAwayForTwoMinutesTurnsTheGameTurnBased() {
        val t = Table()
        t.server.run { client ->
            with(t) {
                client.move(white, 0, "e2e4")
                presence.disconnected(alba)
                pass(2.minutes - 1.seconds)
                server.dependencies.games.sweepLive()
                assertEquals(GameMode.LIVE, client.game(black).mode, "a short drop changes nothing")

                pass(1.seconds)
                server.dependencies.games.sweepLive()
                val turnBased = client.game(black)
                assertEquals(GameMode.TURN to GameStatus.ACTIVE, turnBased.mode to turnBased.status)
                assertEquals(null to null, turnBased.clocks())
                assertEquals(3, turnBased.daysPerMove, "time to come back, not for ever")

                pass(2.days)
                assertEquals(HttpStatusCode.OK, client.move(black, 1, "e7e5").status, "it simply goes on")
                pass(3.days)
                val over = client.game(black)
                assertEquals("0-1" to "TIMEOUT", over.result to over.reason, "Alba left it hanging")
            }
        }
    }

    @Test
    fun aSecondDeviceStillOpenKeepsThePlayerPresent() {
        val t = Table()
        t.server.run { client ->
            with(t) {
                presence.connected(alba)
                presence.disconnected(alba)
                pass(5.minutes)
                server.dependencies.games.sweepLive()
                val game = client.game(white)
                assertEquals(GameMode.LIVE to GameStatus.ACTIVE, game.mode to game.status)
            }
        }
    }

    @Test
    fun turnBasedGamesHaveNoClock() {
        val server = TestServer()
        val alba = server.profile()
        val carla = server.profile(familyOf = alba)
        val challenges = server.dependencies.challenges
        val gameId = challenges.accept(challenges.create(alba, ChallengeRequest(carla)).id, carla)
        server.run { client ->
            val game = client.getAs("/v1/games/$gameId", server.token(alba)).body<GameView>()
            assertEquals(null to null, game.clocks())
            assertNull(game.serverNow)
        }
    }

    @Test
    fun aGameSeenLateHasFallenBackAndThenRunOutOfItsDays() {
        val t = Table()
        t.server.run { client ->
            with(t) {
                client.move(white, 0, "e2e4")
                presence.disconnected(carla)
                // Nobody looks (the sweep stalled) for 2 minutes and then 3 days more.
                pass(2.minutes + 3.days + 1.seconds)
                val over = client.game(white)
                assertEquals(GameStatus.FINISHED to "TIMEOUT", over.status to over.reason)
                assertEquals("1-0", over.result, "Carla, to move, ran out of her days per move")
            }
        }
    }

    private fun GameView.clocks() = whiteClockMs to blackClockMs
}
