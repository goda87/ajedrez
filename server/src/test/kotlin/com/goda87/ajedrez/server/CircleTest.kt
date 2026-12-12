package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.ClubSummary
import com.goda87.ajedrez.api.FamilyMember
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.Role
import io.ktor.client.call.body
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals

/** Nobody sees anyone they share no club with, siblings aside (docs/SAFETY_PRIVACY.md). */
class CircleTest {
    private class World {
        val server = TestServer()
        val owner = server.profile(Role.OWNER)
        val classA = server.club(owner)
        val classB = server.club(owner)
        val alba = server.profile(nickname = "Alba")
        val bruno = server.profile(nickname = "Bruno", familyOf = alba)
        val adult = server.profile(Role.PARENT, nickname = "", familyOf = alba)
        val carla = server.profile(nickname = "Carla")
        val dani = server.profile(nickname = "Dani")

        val teacher = server.profile(Role.PARENT, nickname = "")

        init {
            server.join(classA, teacher, ClubRole.CLUB_ADMIN)
            server.join(classA, alba)
            server.join(classA, carla)
            server.join(classB, bruno)
        }
    }

    @Test
    fun membersAreListedOnlyToTheClubAndItsChildrensAdults() {
        val w = World()
        w.server.run { client ->
            val asMember = client.getAs("/v1/clubs/${w.classA}/members", w.server.token(w.carla))
            assertEquals(
                listOf("Alba", "Carla"),
                asMember.body<List<ProfileCard>>().map {
                    it.nickname
                },
                "children only",
            )
            val asTeacher = client.getAs("/v1/clubs/${w.classA}/members", w.server.token(w.teacher))
            assertEquals(HttpStatusCode.OK, asTeacher.status, "the adult who runs the club")
            val asAdult = client.getAs("/v1/clubs/${w.classA}/members", w.server.token(w.adult))
            assertEquals(HttpStatusCode.OK, asAdult.status, "an adult reaches their children's clubs")

            val asStranger = client.getAs("/v1/clubs/${w.classA}/members", w.server.token(w.dani))
            assertEquals(HttpStatusCode.NotFound, asStranger.status)
            val asSibling = client.getAs("/v1/clubs/${w.classA}/members", w.server.token(w.bruno))
            assertEquals(HttpStatusCode.NotFound, asSibling.status, "a sibling's club is not theirs")

            w.server.delete(w.carla)
            val afterErasure = client.getAs("/v1/clubs/${w.classA}/members", w.server.token(w.alba))
            assertEquals(listOf("Alba"), afterErasure.body<List<ProfileCard>>().map { it.nickname })
        }
    }

    @Test
    fun theMembersQueryItselfRefusesOutsiders() {
        val w = World()
        val queries = w.server.dependencies.database.clubQueries
        val dani = w.server.dependencies.database.profileQueries.activeProfile(w.dani).executeAsOne()
        val bruno = w.server.dependencies.database.profileQueries.activeProfile(w.bruno).executeAsOne()
        assertEquals(emptyList(), queries.membersVisibleTo(w.classA, false, dani.account_id, w.dani).executeAsList())
        assertEquals(emptyList(), queries.membersVisibleTo(w.classA, false, bruno.account_id, w.bruno).executeAsList())
        assertEquals(2, queries.membersVisibleTo(w.classA, false, bruno.account_id, null).executeAsList().size)
    }

    @Test
    fun eachSeesTheirOwnClubsAndTheAdultSeesTheFamilys() {
        val w = World()
        w.server.run { client ->
            val albas = client.getAs("/v1/clubs", w.server.token(w.alba)).body<List<ClubSummary>>()
            assertEquals(listOf(ClubSummary(w.classA, "4ºB", listOf(w.alba))), albas)
            val adults = client.getAs("/v1/clubs", w.server.token(w.adult)).body<List<ClubSummary>>()
            assertEquals(
                setOf(w.classA to listOf(w.alba), w.classB to listOf(w.bruno)),
                adults.map {
                    it.id to
                        it.profileIds
                }.toSet(),
            )
            assertEquals(emptyList(), client.getAs("/v1/clubs", w.server.token(w.dani)).body<List<ClubSummary>>())
            val owners = client.getAs("/v1/clubs", w.server.token(w.owner)).body<List<ClubSummary>>()
            assertEquals(setOf(w.classA, w.classB), owners.map { it.id }.toSet())
        }
    }

    @Test
    fun childrenSeeTheirSiblingsButNotTheAdult() {
        val w = World()
        w.server.run { client ->
            val asChild = client.getAs("/v1/family", w.server.token(w.alba)).body<List<FamilyMember>>()
            assertEquals(listOf("Alba", "Bruno"), asChild.map { it.nickname })
            val asAdult = client.getAs("/v1/family", w.server.token(w.adult)).body<List<FamilyMember>>()
            assertEquals(listOf(Role.PARENT, Role.CHILD, Role.CHILD), asAdult.map { it.role })
        }
    }

    @Test
    fun siblingsAndClubmatesMayPlayStrangersMayNot() {
        val w = World()
        val queries = w.server.dependencies.database.profileQueries

        fun mayPlay(from: String, to: String) = queries.mayPlay(from = from, to = to).executeAsOne() > 0
        assertEquals(true, mayPlay(w.alba, w.bruno), "siblings in different classes")
        assertEquals(true, mayPlay(w.bruno, w.alba))
        assertEquals(true, mayPlay(w.alba, w.carla), "clubmates")
        assertEquals(false, mayPlay(w.bruno, w.carla), "a sibling's clubmate")
        assertEquals(false, mayPlay(w.alba, w.dani), "strangers")
        assertEquals(false, mayPlay(w.alba, w.alba))
        assertEquals(false, mayPlay(w.alba, w.adult), "children play children")
        w.server.delete(w.carla)
        assertEquals(false, mayPlay(w.alba, w.carla), "erased")
    }
}
