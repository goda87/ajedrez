package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.NewChild
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.Terms
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AdminCliTest {
    private val server = TestServer()
    private val output = mutableListOf<String>()
    private val cli = AdminCli(server.dependencies.database, server.clock) { output += it }

    private fun run(vararg args: String): Int = cli.run(args.toList())

    @Test
    fun createsAClubAndAnInvitationAFamilyCanRedeem() {
        assertEquals(0, run("club", "create", "4º", "B"))
        val clubId = output.single().substringAfter(": ")
        assertTrue(output.single().startsWith("Club \"4º B\""))

        output.clear()
        assertEquals(0, run("invite", "create", clubId, "--uses", "2", "--days", "3"))
        val code = Regex("[A-Z]+-[2-9A-Z]{5}").find(output.first())?.value.orEmpty()
        val redeemed = server.dependencies.invites.redeem(
            code,
            RedeemInviteRequest(Terms.CURRENT_VERSION, true, "web", listOf(NewChild("Alba", "king-blue"))),
            caller = null,
        )
        assertEquals(clubId, redeemed.club.id)

        output.clear()
        assertEquals(0, run("invite", "list", clubId))
        assertTrue(output.single().contains("1/2 uses") && output.single().endsWith("active"), output.single())
        val inviteId = output.single().substringBefore(" ")
        assertEquals(0, run("invite", "revoke", inviteId))
        output.clear()
        run("invite", "list", clubId)
        assertTrue(output.single().endsWith("revoked"))

        output.clear()
        assertEquals(0, run("club", "list"))
        assertTrue(output.single().contains("(1 members)"))

        // Only live children count: not an adult who runs the club, nor an erased child.
        val teacher = server.profile(Role.PARENT)
        server.join(clubId, teacher, ClubRole.CLUB_ADMIN)
        server.delete(redeemed.sessions.last().profileId)
        output.clear()
        run("club", "list")
        assertTrue(output.single().contains("(0 members)"), output.single())
    }

    @Test
    fun refusesWhatItCannotDo() {
        assertEquals(1, run("invite", "create", "no-such-club"))
        assertEquals(2, run("invite", "create"))
        assertEquals(2, run("invite", "create", "x", "--forever"))
        val club = server.club(server.profile(Role.OWNER))
        listOf(listOf("--uses", "1l"), listOf("--uses"), listOf("--days", "1d"), listOf("--uses", "2", "--uses", "3"))
            .forEach { assertEquals(2, run("invite", "create", club, *it.toTypedArray()), "a typo mints nothing: $it") }
        assertEquals(emptyList(), server.dependencies.invites.list(club))
        assertEquals(2, run("club", "create"))
        assertEquals(2, run("bananas"))
        assertEquals(1, run("invite", "create", club, "--days", "400"), "past the limits")
    }

    @Test
    fun anErasureRequestByEmailIsFoundAndCarriedOut() {
        val server = TestServer()
        val adult = server.profile(Role.PARENT, nickname = "")
        val alvaro = server.profile(nickname = "Álvaro", familyOf = adult)
        val other = server.profile(nickname = "Alvarito_9")
        val club = server.club(adult)
        server.join(club, alvaro)
        val out = mutableListOf<String>()
        val cli = AdminCli(server.dependencies.database, server.clock, out::add)

        assertEquals(0, cli.run(listOf("profile", "find", "ALVAR")))
        assertEquals(setOf("Alvarito_9", "Álvaro"), out.map { it.split("  ")[1] }.toSet(), "accents and case ignored")
        assertTrue(out.any { it.contains("clubs: 4ºB") }, out.toString())

        out.clear()
        cli.run(listOf("profile", "find", "_"))
        assertEquals(1, out.size, "an underscore is a character, not a wildcard")

        out.clear()
        assertEquals(0, cli.run(listOf("family", "erase", alvaro)))
        assertTrue(out.single().contains("Álvaro"), out.single())
        out.clear()
        cli.run(listOf("profile", "find", "alvar"))
        assertEquals(listOf(other), out.map { it.substringBefore(' ') }, "Álvaro's family is gone, Alvarito stays")
        assertEquals(1, cli.run(listOf("family", "erase", alvaro)))
    }

    @Test
    fun aFamilyWithoutChildrenCanStillBeFoundAndErased() {
        val server = TestServer()
        val adult = server.profile(Role.PARENT, nickname = "")
        val account = server.dependencies.database.profileQueries.activeProfile(adult).executeAsOne().account_id
        server.profile(nickname = "Carla")
        val out = mutableListOf<String>()
        val cli = AdminCli(server.dependencies.database, server.clock, out::add)
        cli.run(listOf("family", "list-childless"))
        assertEquals(listOf(account), out.map { it.substringBefore(' ') }.filter { it == account })
        out.clear()
        assertEquals(0, cli.run(listOf("family", "erase", account)))
        assertEquals(0L, server.dependencies.database.profileQueries.accountExists(account).executeAsOne())
    }
}
