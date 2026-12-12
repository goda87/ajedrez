package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.BlockRequest
import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ChallengeView
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.Role
import io.ktor.client.call.body
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days

class ChallengesTest {
    /** Alba and Carla share a class; Bruno is Alba's brother in another; Dani is a stranger. */
    private class World {
        val server = TestServer()
        val owner = server.profile(Role.OWNER)
        val classA = server.club(owner)
        val alba = server.profile(nickname = "Alba")
        val bruno = server.profile(nickname = "Bruno", familyOf = alba)
        val carla = server.profile(nickname = "Carla")
        val dani = server.profile(nickname = "Dani")
        val tokens = mutableMapOf<String, String>()

        init {
            server.join(classA, alba)
            server.join(classA, carla)
        }

        fun token(profile: String) = tokens.getOrPut(profile) { server.token(profile) }
    }

    @Test
    fun clubmatesAndSiblingsChallengeEachOtherAndAcceptingStartsTheGame() {
        val w = World()
        w.server.run { client ->
            val sent = client.postAs(
                "/v1/challenges",
                ChallengeRequest(w.carla, color = ColorChoice.BLACK),
                w.token(w.alba),
            )
            assertEquals(HttpStatusCode.Created, sent.status)
            val challenge = sent.body<ChallengeView>()
            assertEquals("Carla", challenge.to.nickname)
            assertEquals(
                listOf(challenge.id),
                client.getAs("/v1/challenges", w.token(w.carla)).body<List<ChallengeView>>().map {
                    it.id
                },
            )

            val accepted = client.postAs("/v1/challenges/${challenge.id}/accept", Unit, w.token(w.carla))
            assertEquals(HttpStatusCode.Created, accepted.status)
            val game = accepted.body<GameView>()
            assertEquals(w.carla to w.alba, game.white.profileId to game.black.profileId, "Alba asked for black")
            assertEquals(true, game.yourTurn)
            assertEquals(emptyList(), client.getAs("/v1/challenges", w.token(w.alba)).body<List<ChallengeView>>())

            val siblings = client.postAs("/v1/challenges", ChallengeRequest(w.bruno), w.token(w.alba))
            assertEquals(HttpStatusCode.Created, siblings.status, "siblings in different classes")
        }
    }

    @Test
    fun strangersAndBlockedChildrenCannotBeChallenged() {
        val w = World()
        w.server.run { client ->
            val stranger = client.postAs("/v1/challenges", ChallengeRequest(w.dani), w.token(w.alba))
            assertEquals(HttpStatusCode.NotFound, stranger.status)
            val nobody = client.postAs("/v1/challenges", ChallengeRequest("no-such-profile"), w.token(w.alba))
            assertEquals(stranger.body<ApiError>(), nobody.body<ApiError>(), "a stranger looks like nobody")

            assertEquals(
                HttpStatusCode.NoContent,
                client.postAs("/v1/blocks", BlockRequest(w.alba), w.token(w.carla)).status,
            )
            val blocked = client.postAs("/v1/challenges", ChallengeRequest(w.carla), w.token(w.alba))
            assertEquals(HttpStatusCode.NotFound, blocked.status, "blocked: as if Carla did not exist")
            val blocker = client.postAs("/v1/challenges", ChallengeRequest(w.alba), w.token(w.carla))
            assertEquals(HttpStatusCode.NotFound, blocker.status, "nor the other way")

            assertEquals(
                HttpStatusCode.NotFound,
                client.postAs("/v1/blocks", BlockRequest(w.dani), w.token(w.alba)).status,
            )
            assertEquals(
                listOf("Alba"),
                client.getAs("/v1/blocks", w.token(w.carla)).body<List<ProfileCard>>().map {
                    it.nickname
                },
            )
            assertEquals(HttpStatusCode.NoContent, client.deleteAs("/v1/blocks/${w.alba}", w.token(w.carla)).status)
            assertEquals(
                HttpStatusCode.Created,
                client.postAs("/v1/challenges", ChallengeRequest(w.carla), w.token(w.alba)).status,
            )
        }
    }

    @Test
    fun blockingEndsPendingChallengesAndAcceptingAfterABlockFails() {
        val w = World()
        w.server.run { client ->
            val challenge = client.postAs(
                "/v1/challenges",
                ChallengeRequest(w.carla),
                w.token(w.alba),
            ).body<ChallengeView>()
            client.postAs("/v1/blocks", BlockRequest(w.carla), w.token(w.alba))
            assertEquals(emptyList(), client.getAs("/v1/challenges", w.token(w.carla)).body<List<ChallengeView>>())
            assertEquals(
                HttpStatusCode.NotFound,
                client.postAs("/v1/challenges/${challenge.id}/accept", Unit, w.token(w.carla)).status,
            )
        }
    }

    @Test
    fun leavingTheClubTakesPendingChallengesAlong() {
        val w = World()
        w.server.run { client ->
            client.postAs("/v1/challenges", ChallengeRequest(w.carla), w.token(w.alba))
            w.server.dependencies.database.clubQueries.removeMember(w.classA, w.carla)
            assertEquals(emptyList(), client.getAs("/v1/challenges", w.token(w.alba)).body<List<ChallengeView>>())
            assertEquals(emptyList(), client.getAs("/v1/challenges", w.token(w.carla)).body<List<ChallengeView>>())
            assertEquals(0, w.server.dependencies.database.challengeQueries.countPendingFrom(w.alba, 0).executeAsOne())
        }
    }

    @Test
    fun oneChallengeAtATimeBetweenTwoAndTenPendingAtMost() {
        val w = World()
        w.server.run { client ->
            client.postAs("/v1/challenges", ChallengeRequest(w.carla), w.token(w.alba))
            val again = client.postAs("/v1/challenges", ChallengeRequest(w.carla), w.token(w.alba))
            assertEquals(ApiError(ErrorCodes.CHALLENGE_EXISTS), again.body())
            val back = client.postAs("/v1/challenges", ChallengeRequest(w.alba), w.token(w.carla))
            assertEquals(ApiError(ErrorCodes.CHALLENGE_EXISTS), back.body(), "accept the one you got instead")

            val classmates = (1..Challenges.MAX_PENDING).map { i ->
                w.server.profile(nickname = "Peón $i").also { w.server.join(w.classA, it) }
            }
            classmates.dropLast(1).forEach { client.postAs("/v1/challenges", ChallengeRequest(it), w.token(w.alba)) }
            val tooMany = client.postAs("/v1/challenges", ChallengeRequest(classmates.last()), w.token(w.alba))
            assertEquals(ApiError(ErrorCodes.TOO_MANY_CHALLENGES), tooMany.body())
        }
    }

    @Test
    fun onlyTheChallengedAcceptsOrDeclinesAndOnlyTheChallengerCancels() {
        val w = World()
        w.server.run { client ->
            val first = client.postAs(
                "/v1/challenges",
                ChallengeRequest(w.carla),
                w.token(w.alba),
            ).body<ChallengeView>()
            assertEquals(
                HttpStatusCode.NotFound,
                client.postAs("/v1/challenges/${first.id}/accept", Unit, w.token(w.alba)).status,
            )
            assertEquals(
                HttpStatusCode.NotFound,
                client.postAs("/v1/challenges/${first.id}/accept", Unit, w.token(w.bruno)).status,
            )
            assertEquals(
                HttpStatusCode.NotFound,
                client.deleteAs("/v1/challenges/${first.id}", w.token(w.carla)).status,
            )
            assertEquals(
                HttpStatusCode.NoContent,
                client.postAs("/v1/challenges/${first.id}/decline", Unit, w.token(w.carla)).status,
            )
            assertEquals(
                HttpStatusCode.NotFound,
                client.postAs("/v1/challenges/${first.id}/accept", Unit, w.token(w.carla)).status,
            )

            val second = client.postAs(
                "/v1/challenges",
                ChallengeRequest(w.carla),
                w.token(w.alba),
            ).body<ChallengeView>()
            assertEquals(
                HttpStatusCode.NoContent,
                client.deleteAs("/v1/challenges/${second.id}", w.token(w.alba)).status,
            )
            assertEquals(
                HttpStatusCode.NotFound,
                client.postAs("/v1/challenges/${second.id}/accept", Unit, w.token(w.carla)).status,
            )
        }
    }

    @Test
    fun aChallengeExpiresAfterAWeek() {
        val w = World()
        w.server.run { client ->
            val challenge = client.postAs(
                "/v1/challenges",
                ChallengeRequest(w.carla),
                w.token(w.alba),
            ).body<ChallengeView>()
            w.server.clock.instant += 7.days
            assertEquals(emptyList(), client.getAs("/v1/challenges", w.token(w.carla)).body<List<ChallengeView>>())
            assertEquals(
                HttpStatusCode.NotFound,
                client.postAs("/v1/challenges/${challenge.id}/accept", Unit, w.token(w.carla)).status,
            )
            assertEquals(
                HttpStatusCode.Created,
                client.postAs("/v1/challenges", ChallengeRequest(w.carla), w.token(w.alba)).status,
            )
        }
    }

    @Test
    fun onlyChildrenPlayAndLiveGamesHaveNoDaysPerMove() {
        val w = World()
        val adult = w.server.profile(Role.PARENT, familyOf = w.alba)
        w.server.run { client ->
            assertEquals(
                HttpStatusCode.Forbidden,
                client.postAs("/v1/challenges", ChallengeRequest(w.alba), w.server.token(adult)).status,
            )
            val live = ChallengeRequest(w.carla, mode = GameMode.LIVE, daysPerMove = 1)
            assertEquals(HttpStatusCode.BadRequest, client.postAs("/v1/challenges", live, w.token(w.alba)).status)
            val tooSlow = ChallengeRequest(w.carla, daysPerMove = 30)
            assertEquals(HttpStatusCode.BadRequest, client.postAs("/v1/challenges", tooSlow, w.token(w.alba)).status)
        }
    }
}
