package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.network.NetworkConfig
import com.goda87.ajedrez.network.createHttpClient
import com.goda87.ajedrez.parental.OnlineAccess
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class BackendApisTest {
    private var reply: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { respond("{}") }
    private val engine = MockEngine { reply(it) }
    private val online = OnlineAccess(InMemoryKeyValueStore()).apply { setOpen(true) }
    private val client = ApiClient(createHttpClient(engine, NetworkConfig("https://api.test/"), NoOpLogger), online)
    private val games = GamesApi(client)
    private val accounts = AccountApi(client)
    private val challenges = ChallengesApi(client)

    private fun json(body: String, status: HttpStatusCode = HttpStatusCode.OK) {
        reply = { respond(body, status, headersOf(HttpHeaders.ContentType, "application/json")) }
    }

    @Test
    fun aMoveIsSentAsTheProfileWithItsPly() = runTest {
        json(GAME)
        val game = games.move("tok-1", "g/1", ply = 4, uci = "e2e4")
        assertEquals("g1", game.id)
        val request = engine.requestHistory.single()
        assertEquals("https://api.test/v1/games/g%2F1/moves", request.url.toString())
        assertEquals("Bearer tok-1", request.headers[HttpHeaders.Authorization])
        assertEquals("""{"ply":4,"uci":"e2e4"}""", (request.body as TextContent).text)
    }

    @Test
    fun listsAskForTheStatusInLowerCase() = runTest {
        json("[]")
        games.games("tok", GameStatus.FINISHED)
        assertEquals("finished", engine.requestHistory.single().url.parameters["status"])
    }

    @Test
    fun aRefusalCarriesTheServersCode() = runTest {
        json("""{"error":"game_over"}""", HttpStatusCode.Conflict)
        val refused = assertFailsWith<ApiException> { games.resign("tok", "g1") }
        assertEquals(409 to ErrorCodes.GAME_OVER, refused.status to refused.code)
    }

    @Test
    fun aRefusalWithoutOurBodyStillHasACode() = runTest {
        reply = { respond("<html>Bad gateway</html>", HttpStatusCode.BadGateway) }
        assertEquals("http_502", assertFailsWith<ApiException> { accounts.me("tok") }.code)
    }

    @Test
    fun aRevokedSessionIsRecognisable() = runTest {
        json("""{"error":"unauthorized"}""", HttpStatusCode.Unauthorized)
        assertTrue(assertFailsWith<ApiException> { accounts.me("tok") }.isUnauthorized)
    }

    @Test
    fun nothingLeavesWhileTheDeviceIsOfflineOnly() = runTest {
        online.setOpen(false)
        assertFailsWith<OnlineDisabledException> { challenges.challenges("tok") }
        assertEquals(0, engine.requestHistory.size)
    }

    @Test
    fun aNewFamilyRedeemsWithoutAToken() = runTest {
        json("""{"club":{"id":"c","name":"4ºB"},"sessions":[]}""", HttpStatusCode.Created)
        accounts.redeemInvite(
            "PEON-1234",
            com.goda87.ajedrez.api.RedeemInviteRequest(termsVersion = 1, parentalConsent = true, platform = "web"),
        )
        assertEquals(null, engine.requestHistory.single().headers[HttpHeaders.Authorization])
    }

    private companion object {
        val GAME =
            """
            {"id":"g1","white":{"profileId":"a","nickname":"Alba","avatarId":"x"},
             "black":{"profileId":"b","nickname":"Carla","avatarId":"y"},"mode":"TURN","daysPerMove":null,
             "status":"ACTIVE","result":null,"reason":null,"fen":"f","turn":"BLACK","yourColor":"WHITE",
             "drawOfferedBy":null,"moveDeadline":null,"updatedAt":1,"yourTurn":false}
            """.trimIndent()
    }
}
