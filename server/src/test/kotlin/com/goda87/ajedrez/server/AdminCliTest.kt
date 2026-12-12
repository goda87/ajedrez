package com.goda87.ajedrez.server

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
    }

    @Test
    fun refusesWhatItCannotDo() {
        assertEquals(1, run("invite", "create", "no-such-club"))
        assertEquals(2, run("invite", "create"))
        assertEquals(2, run("invite", "create", "x", "--forever"))
        assertEquals(2, run("club", "create"))
        assertEquals(2, run("bananas"))
        val club = server.club(server.profile(Role.OWNER))
        assertEquals(1, run("invite", "create", club, "--days", "400"), "past the limits")
    }
}
