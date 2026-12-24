package com.goda87.ajedrez.server.workers

import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ChallengeView
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.EventTicket
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.LinkCodeRequest
import com.goda87.ajedrez.api.LinkCodeResponse
import com.goda87.ajedrez.api.LinkDeviceRequest
import com.goda87.ajedrez.api.NewChild
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.RedeemInviteResponse
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.api.Terms
import com.goda87.ajedrez.server.AdminCommand
import com.goda87.ajedrez.server.AdminResult
import com.goda87.ajedrez.server.ApiJson
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.serialization.serializer

private class MutableClock(var instant: Instant = Instant.fromEpochSeconds(1_800_000_000)) : Clock {
    override fun now(): Instant = instant
}

/**
 * What only the Durable Object host does, on a fake `ctx` over Node's SQLite: the WebSocket presence behind the
 * live games' fallback, the alarm (flags, revoked sessions, the daily backup), restoring a backup, and events that
 * wait for their transaction. The API itself is :server:core's, tested there and through the Ktor suite.
 */
class WorkerServerTest {
    private val clock = MutableClock()
    private lateinit var durableObject: FakeDurableObject
    private lateinit var server: WorkerServer

    @BeforeTest
    fun start() {
        durableObject = FakeDurableObject()
        server = newServer(durableObject)
    }

    private fun newServer(durable: FakeDurableObject): WorkerServer {
        val env: dynamic = js("({})")
        env.ADMIN_TOKEN = ADMIN_TOKEN
        return WorkerServer(durable.ctx, env).also {
            it.clock = clock
            it.start()
        }
    }

    private class Answer(val status: Int, val body: String?)

    private fun call(method: String, path: String, body: String? = null, token: String? = null): Answer {
        val headers: dynamic = js("({})")
        if (token != null) headers["authorization"] = "Bearer $token"
        val query: dynamic = js("({})")
        val request: dynamic = js("({})")
        request.method = method
        request.path = path
        request.query = query
        request.headers = headers
        request.body = body
        request.clientAddress = "203.0.113.9"
        val answer = server.handle(request)
        return Answer(answer.status.unsafeCast<Int>(), answer.body.unsafeCast<String?>())
    }

    private inline fun <reified T> Answer.decode(): T = ApiJson.decodeFromString(serializer<T>(), body.orEmpty())

    private inline fun <reified T> send(method: String, path: String, value: T, token: String? = null): Answer =
        call(method, path, ApiJson.encodeToString(serializer<T>(), value), token)

    private fun admin(vararg args: String): List<String> =
        send("POST", "/v1/admin/command", AdminCommand(args.toList()), ADMIN_TOKEN).decode<AdminResult>().output

    /** Two children of one club, each with a session: (profileId, token). */
    private fun twoChildren(): List<Pair<String, String>> {
        val club = admin("club", "create", "4ºB").single().substringAfterLast(": ")
        return listOf("Alba", "Carla").map { nickname ->
            val code = admin("invite", "create", club).first().substringAfterLast(": ")
            val redeem =
                RedeemInviteRequest(Terms.CURRENT_VERSION, true, "web", listOf(NewChild(nickname, "rook-blue")))
            val session = send("POST", "/v1/invites/$code/redeem", redeem).decode<RedeemInviteResponse>()
                .sessions.single { it.role == Role.CHILD }
            session.profileId to session.token
        }
    }

    private class Family(val child: String, val token: String)

    /** A family with one child: the child's profile id and the adult's token. */
    private fun family(nickname: String): Family {
        val club = admin("club", "create", "4ºA").single().substringAfterLast(": ")
        val code = admin("invite", "create", club).first().substringAfterLast(": ")
        val redeem = RedeemInviteRequest(Terms.CURRENT_VERSION, true, "web", listOf(NewChild(nickname, "rook-blue")))
        val sessions = send("POST", "/v1/invites/$code/redeem", redeem).decode<RedeemInviteResponse>().sessions
        return Family(
            sessions.single {
                it.role == Role.CHILD
            }.profileId,
            sessions.single { it.role != Role.CHILD }.token,
        )
    }

    private fun liveGame(white: Pair<String, String>, black: Pair<String, String>): String {
        val challenge = send(
            "POST",
            "/v1/challenges",
            ChallengeRequest(black.first, GameMode.LIVE, ColorChoice.WHITE),
            white.second,
        )
            .decode<ChallengeView>()
        return call("POST", "/v1/challenges/${challenge.id}/accept", token = black.second).decode<GameView>().id
    }

    private fun connect(child: Pair<String, String>): FakeSocket {
        val ticket = call("POST", "/v1/events/ticket", token = child.second).decode<EventTicket>()
        return durableObject.accept(assertNotNull(server.acceptSocket(ticket.ticket)))
    }

    private fun disconnect(socket: FakeSocket) {
        socket.readyState = FakeSocket.CLOSED
        server.socketClosed(socket.deserializeAttachment())
    }

    private fun FakeSocket.events(): List<ServerEvent> = sent.map {
        ApiJson.decodeFromString(ServerEvent.serializer(), it)
    }

    private fun advance(by: Duration) {
        clock.instant += by
    }

    @Test
    fun eventsReachOnlyTheSocketsOfTheirProfile() {
        val (alba, carla) = twoChildren()
        val albaSocket = connect(alba)
        val carlaSocket = connect(carla)
        assertEquals(ServerEvent.Ready, albaSocket.events().single(), "a stream starts with Ready")
        send("POST", "/v1/challenges", ChallengeRequest(carla.first, GameMode.TURN, ColorChoice.WHITE), alba.second)
        assertIs<ServerEvent.ChallengeReceived>(carlaSocket.events().last())
        assertEquals(1, albaSocket.sent.size, "the challenger hears nothing about their own challenge")
    }

    @Test
    fun aBadOrUsedTicketOpensNothing() {
        val (alba, _) = twoChildren()
        assertNull(server.acceptSocket("made-up"))
        val ticket = call("POST", "/v1/events/ticket", token = alba.second).decode<EventTicket>()
        assertNotNull(server.acceptSocket(ticket.ticket))
        assertNull(server.acceptSocket(ticket.ticket), "a ticket works once")
    }

    @Test
    fun aLiveGameWhosePlayerLeftGoesTurnBasedWhenTheAlarmRings() {
        val (alba, carla) = twoChildren()
        val albaSocket = connect(alba)
        val carlaSocket = connect(carla)
        val game = liveGame(alba, carla)
        val flag = assertNotNull(server.nextAlarm())
        assertEquals(
            clock.now().toEpochMilliseconds() + 1.minutes.inWholeMilliseconds,
            flag.toLong(),
            "both here: the session check comes first",
        )

        disconnect(albaSocket)
        val fallback = clock.now().toEpochMilliseconds() + 2.minutes.inWholeMilliseconds
        advance(1.minutes)
        server.alarm()
        assertEquals(GameMode.LIVE, call("GET", "/v1/games/$game", token = carla.second).decode<GameView>().mode)
        assertTrue(
            assertNotNull(server.nextAlarm()).toLong() <= fallback + 50,
            "the alarm rings by the end of the grace",
        )

        advance(1.minutes + 1.seconds)
        server.alarm()
        assertEquals(GameMode.TURN, call("GET", "/v1/games/$game", token = carla.second).decode<GameView>().mode)
        assertEquals(ServerEvent.GameModeChanged(game, GameMode.TURN), carlaSocket.events().last())
    }

    @Test
    fun aPlayerWhoCameBackInTimeKeepsTheGameLive() {
        val (alba, carla) = twoChildren()
        val albaSocket = connect(alba)
        connect(carla)
        val game = liveGame(alba, carla)
        disconnect(albaSocket)
        advance(1.minutes)
        connect(alba)
        advance(2.minutes)
        server.alarm()
        assertEquals(GameMode.LIVE, call("GET", "/v1/games/$game", token = carla.second).decode<GameView>().mode)
    }

    @Test
    fun aFlagFallsOnTheAlarmEvenWithNobodyLooking() {
        val (alba, carla) = twoChildren()
        connect(alba)
        connect(carla)
        val game = liveGame(alba, carla)
        advance(10.minutes + 1.seconds)
        server.alarm()
        val view = call("GET", "/v1/games/$game", token = carla.second).decode<GameView>()
        assertEquals(GameStatus.FINISHED to "TIMEOUT", view.status to view.reason)
    }

    @Test
    fun aRevokedSessionsStreamIsClosedAtOnce() {
        val (alba, carla) = twoChildren()
        val socket = connect(alba)
        val other = connect(carla)
        call("DELETE", "/v1/me/session", token = alba.second)
        assertEquals(1008, socket.closedWith, "by the request that revoked it, not a minute later")
        assertNull(other.closedWith)
    }

    @Test
    fun theAlarmClosesWhatARequestDidNotAndOneBrokenSocketStopsNothing() {
        val (alba, carla) = twoChildren()
        val broken = connect(alba)
        broken.failOnClose = true
        val socket = connect(alba)
        val game = liveGame(alba, carla)
        // Expired by time, which no request notices: only the alarm finds it.
        durableObject.sql("UPDATE device_session SET last_seen_at = 0 WHERE profile_id = ?", alba.first)
        server.alarm()
        assertEquals(1008, socket.closedWith, "the next socket closes although the first one threw")
        assertEquals(
            GameMode.LIVE,
            call("GET", "/v1/games/$game", token = carla.second).decode<GameView>().mode,
            "closing it starts the grace, it does not end the live game at once",
        )
    }

    @Test
    fun requestsDoNotKeepPushingTheSessionCheckAway() {
        val (alba, _) = twoChildren()
        connect(alba)
        val first = assertNotNull(server.nextAlarm())
        repeat(5) {
            advance(20.seconds)
            call("GET", "/v1/me", token = alba.second)
            assertEquals(first, assertNotNull(server.nextAlarm()).coerceAtMost(first), "never later than the first")
        }
    }

    @Test
    fun aServiceRefusalUndoesWhatItsTransactionWrote() {
        val adult = family("Alba")
        val code = send("POST", "/v1/devices/link-code", LinkCodeRequest(listOf(adult.child)), adult.token)
            .decode<LinkCodeResponse>().code
        // The child's erased: the code points at nobody, and linking with it is refused after deleting it.
        assertEquals(204, call("DELETE", "/v1/profiles/${adult.child}", token = adult.token).status)
        val link = send("POST", "/v1/devices/link", LinkDeviceRequest(code, "web"))
        assertEquals(404, link.status)
        assertEquals(1, durableObject.count("link_code"), "rolled back, as Ktor's transaction does")
    }

    @Test
    fun aBackupADayRestoresIntoANewObject() {
        val (alba, _) = twoChildren()
        assertNull(server.alarm(), "the first day's backup is a day away")
        advance(1.days)
        assertNotNull(server.alarm())
        server.backupFailed()
        assertNull(server.alarm(), "R2 failed: not at once again, in a loop")
        advance(5.minutes)
        val backup = assertNotNull(server.alarm(), "a few minutes later")
        server.backupStored()
        assertNull(server.alarm(), "one a day")
        assertEquals("backups/${clock.now().toString().take(10)}.sql", server.backupKey())

        durableObject = FakeDurableObject()
        server = newServer(durableObject)
        assertNull(server.restore(backup))
        assertNotNull(server.restore(backup), "refused: there is data now")
        assertEquals(200, call("GET", "/v1/me", token = alba.second).status, "sessions came back too")
    }

    private companion object {
        const val ADMIN_TOKEN = "worker-test-admin-token-0123456789abcdef"
    }
}
