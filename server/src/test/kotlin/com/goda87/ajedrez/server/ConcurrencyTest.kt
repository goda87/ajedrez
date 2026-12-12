package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.LinkDeviceRequest
import com.goda87.ajedrez.api.NewChild
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.Terms
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock

/**
 * Racing writers on a real file database (the in-memory one has a single connection and never races). A refusal
 * must be the clean one, never `SQLITE_BUSY` surfacing as a 500.
 */
class ConcurrencyTest {
    private val racers = 8

    private fun fileServer(): ServerDependencies {
        val path = Files.createTempDirectory("ajedrez-race").resolve("ajedrez.db").toString()
        return ServerDependencies(Databases.file(path).first, Clock.System, ServerConfig())
    }

    /** Runs [block] on [racers] threads released at once; returns each outcome (a result or the problem's code). */
    private fun race(block: (Int) -> Unit): List<String> {
        val pool = Executors.newFixedThreadPool(racers)
        val start = CountDownLatch(1)
        val outcomes = (0 until racers).map { i ->
            pool.submit<String> {
                start.await()
                try {
                    block(i)
                    "ok"
                } catch (problem: ApiProblem) {
                    problem.code
                } catch (other: Exception) {
                    "${other.javaClass.simpleName}: ${other.message}"
                }
            }
        }
        start.countDown()
        return outcomes.map { it.get(30, TimeUnit.SECONDS) }.also { pool.shutdown() }
    }

    @Test
    fun familiesRacingForTheLastUseGetOneYesAndCleanNos() {
        val dependencies = fileServer()
        val clubId = "club"
        dependencies.database.clubQueries.insertClub(clubId, "4ºB", null, 0)
        val code = dependencies.invites.create(clubId, null, maxUses = 1, validForDays = 1).code
        val outcomes = race { i ->
            val child = NewChild("Peón $i", "pawn-red")
            dependencies.invites.redeem(
                code,
                RedeemInviteRequest(Terms.CURRENT_VERSION, true, "web", listOf(child)),
                null,
            )
        }
        assertEquals(1, outcomes.count { it == "ok" }, outcomes.toString())
        assertEquals(racers - 1, outcomes.count { it == ErrorCodes.INVITE_INVALID }, outcomes.toString())
    }

    @Test
    fun devicesRacingForOneLinkCodeGetOneYesAndCleanNos() {
        val dependencies = fileServer()
        val db = dependencies.database
        db.profileQueries.insertAccount("family", null, 0)
        db.profileQueries.insertProfile("adult", "family", "", "", Role.PARENT.name, 0)
        db.profileQueries.insertProfile("alba", "family", "Alba", "queen-red", Role.CHILD.name, 0)
        val adult = DevicePrincipal("s", "adult", "family", Role.PARENT)
        val code = dependencies.deviceLinks.createCode(adult, listOf("alba")).code
        val outcomes = race { dependencies.deviceLinks.link(LinkDeviceRequest(code, "web")) }
        assertEquals(1, outcomes.count { it == "ok" }, outcomes.toString())
        assertEquals(racers - 1, outcomes.count { it == ErrorCodes.LINK_CODE_INVALID }, outcomes.toString())
    }

    @Test
    fun aMoveSentFromManyThreadsIsPlayedOnceAndADifferentOneConflicts() {
        val dependencies = fileServer()
        val db = dependencies.database
        db.profileQueries.insertAccount("family", null, 0)
        db.profileQueries.insertProfile("alba", "family", "Alba", "queen-red", Role.CHILD.name, 0)
        db.profileQueries.insertProfile("bruno", "family", "Bruno", "rook-red", Role.CHILD.name, 0)
        val challenge = dependencies.challenges.create("alba", ChallengeRequest("bruno", color = ColorChoice.WHITE))
        val gameId = dependencies.challenges.accept(challenge.id, "bruno")

        val retries = race { dependencies.games.move(gameId, "alba", 0, "e2e4") }
        assertEquals(List(racers) { "ok" }, retries, "the same move again is a retry")
        assertEquals(1, dependencies.games.get(gameId, "alba").moves.size)

        val rivals = race { i -> dependencies.games.move(gameId, "bruno", 1, if (i == 0) "e7e5" else "d7d5") }
        // Whichever came first was played; the same move again is a retry ("ok"), the other one a conflict.
        val played = dependencies.games.get(gameId, "alba").moves
        assertEquals(2, played.size, "one of them, once")
        val expectedOk = if (played[1].uci == "e7e5") 1 else racers - 1
        assertEquals(expectedOk, rivals.count { it == "ok" }, rivals.toString())
        assertEquals(racers - expectedOk, rivals.count { it == ErrorCodes.PLY_CONFLICT }, rivals.toString())
    }
}
