package com.goda87.ajedrez.online.data

import app.cash.turbine.test
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.PlayerColor
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.apiclient.AccountApi
import com.goda87.ajedrez.apiclient.ApiClient
import com.goda87.ajedrez.apiclient.ChallengesApi
import com.goda87.ajedrez.apiclient.GamesApi
import com.goda87.ajedrez.apiclient.OnlineEvents
import com.goda87.ajedrez.apiclient.OnlineSessions
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.network.NetworkConfig
import com.goda87.ajedrez.network.createHttpClient
import com.goda87.ajedrez.online.domain.OnlineColor
import com.goda87.ajedrez.online.domain.OnlineException
import com.goda87.ajedrez.online.domain.OnlineIdentity
import com.goda87.ajedrez.online.domain.OnlineProblem
import com.goda87.ajedrez.online.domain.OnlineUpdate
import com.goda87.ajedrez.parental.OnlineAccess
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import com.goda87.ajedrez.storage.InMemorySecureStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class ServerOnlinePlayTest {
    private val routes = mutableMapOf<String, Pair<HttpStatusCode, String>>()
    private val engine = MockEngine { request ->
        val key = "${request.method.value} ${request.url.encodedPath}"
        val (status, body) = routes[key] ?: (HttpStatusCode.InternalServerError to """{"error":"internal"}""")
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
    }
    private val alba =
        PlayerProfile(ProfileId("local-a"), "Alba", ProfileAvatar.KNIGHT, ProfileColor.RED, ProfileKind.CHILD)
    private val profiles = FakeProfileRepository(alba)

    private suspend fun TestScope.play(linked: Boolean = true): Pair<ServerOnlinePlay, OnlineSessions> {
        val online = OnlineAccess(InMemoryKeyValueStore()).apply { setOpen(true) }
        val config = NetworkConfig("https://api.test/")
        val client = ApiClient(createHttpClient(engine, config, NoOpLogger), online)
        val sessions = OnlineSessions(InMemorySecureStore(), StandardTestDispatcher(testScheduler))
        if (linked) {
            sessions.add(listOf(SessionGrant("a", "Alba", "knight-red", Role.CHILD, "t-a")))
            sessions.link("local-a", "a")
        }
        val games = GamesApi(client)
        val play = ServerOnlinePlay(
            AccountApi(client),
            ChallengesApi(client),
            games,
            sessions,
            OnlineEvents(games, client, config, NoOpLogger),
            profiles,
            NoOpLogger,
        )
        return play to sessions
    }

    private fun card(id: String, nickname: String) =
        """{"profileId":"$id","nickname":"$nickname","avatarId":"pawn-blue"}"""

    @Test
    fun aPlayerWithoutALinkedSessionIsNotOnline() = runTest {
        val (play, _) = play(linked = false)
        play.identity.test { assertEquals(null, awaitItem()) }
        assertEquals(OnlineProblem.NOT_ONLINE, assertFailsWith<OnlineException> { play.mates() }.problem)
        assertEquals(0, engine.requestHistory.size)
    }

    @Test
    fun matesAreSiblingsAndClubmatesButNotMeNorWhoIBlocked() = runTest {
        val alba = """{"profileId":"a","nickname":"Alba","avatarId":"x","role":"CHILD"}"""
        val bruno = """{"profileId":"b","nickname":"bruno","avatarId":"x","role":"CHILD"}"""
        routes["GET /v1/family"] = HttpStatusCode.OK to "[$alba,$bruno]"
        routes["GET /v1/clubs"] = HttpStatusCode.OK to """[{"id":"c","name":"4ºB","profileIds":["a"]}]"""
        routes["GET /v1/clubs/c/members"] =
            HttpStatusCode.OK to "[${card("a", "Alba")},${card("c1", "Carla")},${card("z", "Zoe")}]"
        routes["GET /v1/blocks"] = HttpStatusCode.OK to "[${card("z", "Zoe")}]"
        val (play, _) = play()
        val mates = play.mates()
        assertEquals(listOf("bruno" to true, "Carla" to false), mates.map { it.nickname to it.sibling })
        play.identity.test { assertEquals(OnlineIdentity("a", "Alba", "knight-red"), awaitItem()) }
    }

    @Test
    fun aGameIsSeenFromTheActivePlayersSide() = runTest {
        routes["GET /v1/games/g1"] = HttpStatusCode.OK to
            """
            {"id":"g1","white":${card("c1", "Carla")},"black":${card("a", "Alba")},"mode":"LIVE","daysPerMove":null,
             "status":"ACTIVE","result":null,"reason":null,"fen":"f","turn":"BLACK","yourColor":"BLACK",
             "drawOfferedBy":"WHITE","moveDeadline":null,"whiteClockMs":500000,"blackClockMs":600000,
             "clockStartedAt":10,"serverNow":20,"updatedAt":10,"yourTurn":true,
             "moves":[{"ply":0,"uci":"e2e4","san":"e4"}]}
            """.trimIndent()
        val (play, _) = play()
        val game = play.game("g1")
        assertEquals(OnlineColor.BLACK to "Carla", game.myColor to game.opponent.nickname)
        assertEquals(true to false, game.drawOfferedByOpponent to game.drawOfferedByMe)
        assertEquals(500_000L to 600_000L, game.clock?.let { it.whiteMs to it.blackMs })
        assertEquals(listOf("e4"), game.moves.map { it.san })
    }

    @Test
    fun aRevokedSessionTakesThePlayerOffline() = runTest {
        routes["GET /v1/challenges"] = HttpStatusCode.Unauthorized to """{"error":"unauthorized"}"""
        val (play, sessions) = play()
        assertEquals(OnlineProblem.SESSION_ENDED, assertFailsWith<OnlineException> { play.challenges() }.problem)
        assertEquals(null, sessions.current().forLocalProfile("local-a"))
    }

    @Test
    fun serverEventsBecomeWhatTheScreensReload() {
        assertEquals(OnlineUpdate.Reload, ServerEvent.Ready.toUpdate())
        assertEquals(OnlineUpdate.Reload, ServerEvent.ChallengeDeclined("x").toUpdate())
        assertEquals(OnlineUpdate.GameChanged("g"), ServerEvent.DrawOffered("g", PlayerColor.WHITE).toUpdate())
        assertEquals(OnlineUpdate.GameChanged("g"), ServerEvent.GameModeChanged("g", GameMode.TURN).toUpdate())
        assertEquals(OnlineUpdate.Reaction("g", "wow"), ServerEvent.Reaction("g", PlayerColor.BLACK, "wow").toUpdate())
    }
}
