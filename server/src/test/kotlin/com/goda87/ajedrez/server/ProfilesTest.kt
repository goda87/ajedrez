package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.AddChildRequest
import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ClubMemberRequest
import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.ProfileUpdate
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.ReportReasons
import com.goda87.ajedrez.api.ReportRequest
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.api.Terms
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProfilesTest {
    /**
     * Two families in one club: Marta (adult) with Alba and Bruno; Pedro (adult) with Carla, who is the club's
     * admin's child — Pedro runs the club.
     */
    private class World {
        val server = TestServer()
        val marta = server.profile(Role.PARENT, nickname = "")
        val alba = server.profile(nickname = "Alba", familyOf = marta)
        val bruno = server.profile(nickname = "Bruno", familyOf = marta)
        val pedro = server.profile(Role.PARENT, nickname = "")
        val carla = server.profile(nickname = "Carla", familyOf = pedro)
        val club = server.club(pedro)

        init {
            server.join(club, pedro, ClubRole.CLUB_ADMIN)
            server.join(club, alba)
            server.join(club, carla)
        }

        fun token(profile: String) = server.token(profile)
    }

    private suspend fun io.ktor.client.HttpClient.patchAs(path: String, body: ProfileUpdate, token: String) =
        patch(path) {
            bearerAuth(token)
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private fun child(nickname: String) = AddChildRequest(nickname, "pawn-blue", "web")

    @Test
    fun anAdultAddsAChildWithAFreshNickname() {
        val w = World()
        w.server.run { client ->
            val marta = w.token(w.marta)
            val added = client.postAs("/v1/family/children", child("Dani"), marta)
            assertEquals(HttpStatusCode.Created, added.status)
            val dani = added.body<SessionGrant>()
            assertEquals("Dani" to Role.CHILD, dani.nickname to dani.role)
            val me = client.getAs("/v1/me", dani.token)
            assertEquals(HttpStatusCode.OK, me.status, "a session for this device")
            val again = client.postAs("/v1/family/children", child("alba"), marta)
            assertEquals(ApiError(ErrorCodes.NICKNAME_TAKEN), again.body(), "a sibling has it")
            val phone = client.postAs("/v1/family/children", child("600 123 456"), marta)
            assertEquals(ApiError(ErrorCodes.NICKNAME_DIGITS), phone.body())
            val byChild = client.postAs("/v1/family/children", child("Eva"), w.token(w.alba))
            assertEquals(HttpStatusCode.Forbidden, byChild.status, "children do not add children")
        }
    }

    @Test
    fun theFamilyRenamesAndTheClubAdminOnlyRenames() {
        val w = World()
        w.server.run { client ->
            val renamed = client.patchAs(
                "/v1/profiles/${w.alba}",
                ProfileUpdate("Albita", "rook-green"),
                w.token(w.marta),
            )
            assertEquals(ProfileCard(w.alba, "Albita", "rook-green"), renamed.body())
            assertEquals(
                ApiError(ErrorCodes.NICKNAME_TAKEN),
                client.patchAs("/v1/profiles/${w.alba}", ProfileUpdate("Bruno"), w.token(w.marta)).body(),
            )

            val byAdmin = client.patchAs("/v1/profiles/${w.alba}", ProfileUpdate("Alba M."), w.token(w.pedro))
            assertEquals(HttpStatusCode.OK, byAdmin.status, "the club's admin fixes a nickname")
            val avatarByAdmin = client.patchAs(
                "/v1/profiles/${w.alba}",
                ProfileUpdate(avatarId = "pawn-blue"),
                w.token(w.pedro),
            )
            assertEquals(HttpStatusCode.NotFound, avatarByAdmin.status)
            val notInClub = client.patchAs("/v1/profiles/${w.bruno}", ProfileUpdate("X"), w.token(w.pedro))
            assertEquals(HttpStatusCode.NotFound, notInClub.status, "Bruno is not in Pedro's club")
        }
    }

    @Test
    fun erasingAChildTakesTheirSessionsAndGamesAlong() {
        val w = World()
        val challenges = w.server.dependencies.challenges
        val gameId = challenges.accept(challenges.create(w.alba, ChallengeRequest(w.carla)).id, w.carla)
        w.server.run { client ->
            val alba = w.token(w.alba)
            assertEquals(HttpStatusCode.NotFound, client.deleteAs("/v1/profiles/${w.alba}", w.token(w.pedro)).status)
            assertEquals(HttpStatusCode.NoContent, client.deleteAs("/v1/profiles/${w.alba}", w.token(w.marta)).status)
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/v1/me", alba).status)
            val carla = w.token(w.carla)
            assertEquals(emptyList(), client.getAs("/v1/games", carla).body<List<GameView>>())
            assertEquals(HttpStatusCode.NotFound, client.getAs("/v1/games/$gameId", carla).status)
            assertEquals(setOf(w.carla), w.server.members(w.club) - w.pedro)
        }
    }

    @Test
    fun erasingTheFamilyLeavesNothingBehind() {
        val w = World()
        w.server.run { client ->
            val marta = w.token(w.marta)
            val bruno = w.token(w.bruno)
            assertEquals(HttpStatusCode.NoContent, client.deleteAs("/v1/family", marta).status)
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/v1/me", marta).status)
            assertEquals(HttpStatusCode.Unauthorized, client.getAs("/v1/me", bruno).status)
            assertEquals(setOf(w.carla), w.server.members(w.club) - w.pedro)
        }
    }

    @Test
    fun aChildJoinsOnlyClubsTheFamilyIsIn() {
        val w = World()
        val otherClub = w.server.club(w.pedro)
        w.server.run { client ->
            val marta = w.token(w.marta)
            val joined = client.postAs("/v1/clubs/${w.club}/members", ClubMemberRequest(w.bruno), marta)
            assertEquals(HttpStatusCode.NoContent, joined.status)
            assertTrue(w.bruno in w.server.members(w.club))
            val elsewhere = client.postAs("/v1/clubs/$otherClub/members", ClubMemberRequest(w.bruno), marta)
            assertEquals(HttpStatusCode.NotFound, elsewhere.status, "nobody of the family is there")
            val notMine = client.postAs("/v1/clubs/${w.club}/members", ClubMemberRequest(w.carla), marta)
            assertEquals(HttpStatusCode.NotFound, notMine.status)
        }
    }

    @Test
    fun theFamilyOrTheClubAdminTakeAChildOutOfAClub() {
        val w = World()
        w.server.run { client ->
            val stranger = w.server.profile(Role.PARENT, nickname = "")
            val path = "/v1/clubs/${w.club}/members/${w.alba}"
            assertEquals(HttpStatusCode.NotFound, client.deleteAs(path, w.token(stranger)).status)
            assertEquals(HttpStatusCode.NoContent, client.deleteAs(path, w.token(w.pedro)).status, "the admin")
            assertTrue(w.alba !in w.server.members(w.club))
            val carla = "/v1/clubs/${w.club}/members/${w.carla}"
            assertEquals(HttpStatusCode.NoContent, client.deleteAs(carla, w.token(w.pedro)).status, "his own child")
            assertEquals(HttpStatusCode.NotFound, client.deleteAs(carla, w.token(w.pedro)).status, "already out")
            val coAdmin = w.server.profile(Role.PARENT, nickname = "")
            w.server.join(w.club, coAdmin, ClubRole.CLUB_ADMIN)
            val adult = "/v1/clubs/${w.club}/members/$coAdmin"
            assertEquals(HttpStatusCode.NotFound, client.deleteAs(adult, w.token(w.pedro)).status, "children only")
        }
    }

    @Test
    fun aReportIsAboutSomeoneOneCanSeeWithAClosedReason() {
        val w = World()
        val outsider = w.server.profile(nickname = "Zoe")
        val out = mutableListOf<String>()
        w.server.run { client ->
            val alba = w.token(w.alba)
            val report = client.postAs(
                "/v1/reports",
                ReportRequest(w.carla, ReportReasons.NICKNAME, "not-a-game"),
                alba,
            )
            assertEquals(HttpStatusCode.NoContent, report.status)
            val stranger = client.postAs("/v1/reports", ReportRequest(outsider, ReportReasons.OTHER), alba)
            assertEquals(HttpStatusCode.NotFound, stranger.status)
            val freeText = client.postAs("/v1/reports", ReportRequest(w.carla, "she is mean"), alba)
            assertEquals(ApiError(ErrorCodes.UNKNOWN_REASON), freeText.body())
            assertEquals(
                HttpStatusCode.NoContent,
                client.postAs("/v1/reports", ReportRequest(w.carla, ReportReasons.BEHAVIOUR), w.token(w.marta)).status,
                "an adult of the club",
            )
            repeat(Profiles.MAX_REPORTS_A_DAY.toInt() - 1) {
                client.postAs("/v1/reports", ReportRequest(w.carla, ReportReasons.OTHER), alba)
            }
            val tooMany = client.postAs("/v1/reports", ReportRequest(w.carla, ReportReasons.OTHER), alba)
            assertEquals(HttpStatusCode.TooManyRequests, tooMany.status)
        }
        AdminCli(w.server.dependencies.database, w.server.clock, out::add).run(listOf("report", "list"))
        assertEquals(Profiles.MAX_REPORTS_A_DAY.toInt() + 1, out.size)
        assertTrue(out.first().contains("nickname") && out.first().contains("\"Alba\" about \"Carla\""), out.first())
        assertTrue(!out.first().contains("game"), "a game the reporter does not play is dropped")
        val reportId = out.first().substringBefore(' ')
        out.clear()
        AdminCli(w.server.dependencies.database, w.server.clock, out::add).run(listOf("report", "resolve", reportId))
        assertEquals(listOf("Resolved $reportId"), out)
    }

    @Test
    fun aChildTheAdminTookOutComesBackOnlyWithANewInvitation() {
        val w = World()
        w.server.join(w.club, w.bruno)
        val challenges = w.server.dependencies.challenges
        val pending = challenges.create(w.alba, ChallengeRequest(w.carla))
        w.server.run { client ->
            val marta = w.token(w.marta)
            assertEquals(
                HttpStatusCode.NoContent,
                client.deleteAs("/v1/clubs/${w.club}/members/${w.alba}", w.token(w.pedro)).status,
            )
            val back = client.postAs("/v1/clubs/${w.club}/members", ClubMemberRequest(w.alba), marta)
            assertEquals(HttpStatusCode.NotFound, back.status, "Bruno is still there, but the admin said no")

            val invite = w.server.invite(w.club)
            val request = RedeemInviteRequest(Terms.CURRENT_VERSION, true, "web", existingChildIds = listOf(w.alba))
            assertEquals(HttpStatusCode.Created, client.postAs("/v1/invites/$invite/redeem", request, marta).status)
            assertTrue(w.alba in w.server.members(w.club))
            val again = client.postAs("/v1/challenges", ChallengeRequest(w.carla), w.token(w.alba))
            assertEquals(
                HttpStatusCode.Created,
                again.status,
                "the old challenge ${pending.id} was cancelled on leaving",
            )
        }
    }

    @Test
    fun anOpponentCanBeReportedAfterLeavingTheClubWithTheirGame() {
        val w = World()
        val challenges = w.server.dependencies.challenges
        val gameId = challenges.accept(challenges.create(w.alba, ChallengeRequest(w.carla)).id, w.carla)
        val out = mutableListOf<String>()
        w.server.run { client ->
            client.deleteAs("/v1/clubs/${w.club}/members/${w.carla}", w.token(w.pedro))
            val report = client.postAs(
                "/v1/reports",
                ReportRequest(w.carla, ReportReasons.BEHAVIOUR, gameId),
                w.token(w.alba),
            )
            assertEquals(HttpStatusCode.NoContent, report.status)
        }
        AdminCli(w.server.dependencies.database, w.server.clock, out::add).run(listOf("report", "list"))
        assertTrue(out.single().endsWith("game $gameId"), out.single())
    }
}
