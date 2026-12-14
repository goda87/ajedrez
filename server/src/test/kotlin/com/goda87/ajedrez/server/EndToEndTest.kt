package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.NewChild
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.api.Terms
import com.goda87.ajedrez.apiclient.AccountApi
import com.goda87.ajedrez.apiclient.ApiClient
import com.goda87.ajedrez.apiclient.ApiException
import com.goda87.ajedrez.apiclient.ChallengesApi
import com.goda87.ajedrez.apiclient.GamesApi
import com.goda87.ajedrez.apiclient.OnlineEvents
import com.goda87.ajedrez.apiclient.OnlineSignal
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.network.NetworkConfig
import com.goda87.ajedrez.network.createHttpClient
import com.goda87.ajedrez.parental.OnlineAccess
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import io.ktor.client.engine.HttpClientEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Plan 5's acceptance, as far as a test goes: two devices — each with the app's own client (libs/api-client) and
 * its own family — join a club, challenge each other and play a live game and a turn-based game to the end, with
 * the event stream telling the other device what happened.
 */
class EndToEndTest {
    @Test
    fun twoDevicesPlayALiveAndATurnBasedGameToTheEnd() {
        val server = TestServer()
        val club = server.club(server.profile(Role.OWNER))
        val codes = listOf(server.invite(club), server.invite(club))
        server.run { client -> twoDevicesPlayToTheEnd(client.engine, "http://localhost/", codes) }
    }
}

/**
 * The scenario of [EndToEndTest], against any server: the Ktor test host there, a running Cloudflare Worker in
 * [RemoteContractTest]. [codes] are two invitations to the same club.
 */
internal suspend fun twoDevicesPlayToTheEnd(engine: HttpClientEngine, baseUrl: String, codes: List<String>) =
    Scenario(engine, baseUrl).run(codes)

private class Scenario(private val engine: HttpClientEngine, private val baseUrl: String) {
    private inner class Device {
        private val online = OnlineAccess(InMemoryKeyValueStore()).apply { setOpen(true) }
        private val config = NetworkConfig(baseUrl)
        val client = ApiClient(createHttpClient(engine, config, NoOpLogger), online)
        val accounts = AccountApi(client)
        val challenges = ChallengesApi(client)
        val games = GamesApi(client)
        val events = OnlineEvents(games, client, config, NoOpLogger)
    }

    suspend fun run(codes: List<String>) {
        run {
            val albaDevice = Device()
            val carlaDevice = Device()
            val alba = albaDevice.join(codes[0], "Alba")
            val carla = carlaDevice.join(codes[1], "Carla")

            coroutineScope {
                val carlaHears = Channel<ServerEvent>(Channel.UNLIMITED)
                val listening = launch {
                    carlaDevice.events.events(carla.token).collect {
                        (it as? OnlineSignal.Event)?.let { e ->
                            carlaHears.send(e.event)
                        }
                    }
                }
                assertEquals(ServerEvent.Ready, carlaHears.next())

                // Live: Alba (white) mates in four; Carla hears every move.
                val live = albaDevice.challenges.challenge(
                    alba.token,
                    ChallengeRequest(carla.profileId, GameMode.LIVE, ColorChoice.WHITE),
                )
                assertIs<ServerEvent.ChallengeReceived>(carlaHears.next())
                val game = carlaDevice.challenges.acceptChallenge(carla.token, live.id)
                assertEquals(GameMode.LIVE, game.mode)
                val ending = playScholarsMate(game.id, albaDevice to alba.token, carlaDevice to carla.token)
                assertEquals(GameStatus.FINISHED to "1-0", ending.status to ending.result)
                // Events arrive on their own time: listen until the end of the game.
                val heard = mutableListOf<ServerEvent>()
                while (heard.lastOrNull() !is ServerEvent.GameFinished) heard += carlaHears.next()
                assertEquals(7, heard.count { it is ServerEvent.MovePlayed }, "every move, both sides")
                assertIs<ServerEvent.GameFinished>(heard.last())
                assertFailsWith<ApiException> { albaDevice.games.move(alba.token, game.id, 7, "e1e2") }
                    .also { assertEquals(ErrorCodes.GAME_OVER, it.code) }

                // Turn-based, a day per move: Carla (white) is mated by the fool's mate.
                val turn = carlaDevice.challenges.challenge(
                    carla.token,
                    ChallengeRequest(alba.profileId, GameMode.TURN, ColorChoice.WHITE, daysPerMove = 1),
                )
                val second = albaDevice.challenges.acceptChallenge(alba.token, turn.id)
                assertFailsWith<ApiException> { carlaDevice.games.move(carla.token, second.id, 0, "e2e5") }
                    .also { assertEquals(ErrorCodes.ILLEGAL_MOVE, it.code) }
                val moves = listOf(
                    carlaDevice to "f2f3",
                    albaDevice to "e7e5",
                    carlaDevice to "g2g4",
                    albaDevice to "d8h4",
                )
                var last: GameView = second
                moves.forEachIndexed { ply, (device, uci) ->
                    val token = if (device === carlaDevice) carla.token else alba.token
                    last = device.games.move(token, second.id, ply, uci)
                }
                assertEquals("0-1" to "CHECKMATE", last.result to last.reason)
                val finished = albaDevice.games.games(alba.token, GameStatus.FINISHED)
                assertEquals(setOf(game.id, second.id), finished.map { it.id }.toSet())
                listening.cancel()
            }
        }
    }

    private suspend fun Device.join(code: String, nickname: String) = accounts.redeemInvite(
        code,
        RedeemInviteRequest(
            Terms.CURRENT_VERSION,
            parentalConsent = true,
            "web",
            listOf(NewChild(nickname, "knight-red")),
        ),
    ).sessions.single { it.role == Role.CHILD }

    private suspend fun playScholarsMate(
        gameId: String,
        white: Pair<Device, String>,
        black: Pair<Device, String>,
    ): GameView = listOf("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7")
        .mapIndexed { ply, uci ->
            val (device, token) = if (ply % 2 == 0) white else black
            device.games.move(token, gameId, ply, uci)
        }.last()

    private suspend fun Channel<ServerEvent>.next(): ServerEvent = withTimeout(5.seconds) { receive() }
}
