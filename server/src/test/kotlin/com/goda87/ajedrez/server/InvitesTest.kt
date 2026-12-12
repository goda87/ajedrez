package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ClubRef
import com.goda87.ajedrez.api.CreateInviteRequest
import com.goda87.ajedrez.api.CreatedInvite
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.FamilyMember
import com.goda87.ajedrez.api.InviteSummary
import com.goda87.ajedrez.api.MeResponse
import com.goda87.ajedrez.api.NewChild
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.RedeemInviteResponse
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.Terms
import io.ktor.client.call.body
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class InvitesTest {
    private fun request(
        vararg children: NewChild,
        existing: List<String> = emptyList(),
        consent: Boolean = true,
        terms: Int = Terms.CURRENT_VERSION,
    ) = RedeemInviteRequest(terms, consent, "android", children.toList(), existing)

    private val alba = NewChild("Alba", "queen-purple")
    private val bruno = NewChild("Bruno", "rook-green")

    @Test
    fun aNewFamilyRedeemsAnInvitationForTwoChildren() {
        val server = TestServer()
        val club = server.club(server.profile(Role.OWNER))
        val code = server.invite(club)
        server.run { client ->
            val response = client.postAs("/v1/invites/$code/redeem", request(alba, bruno))
            assertEquals(HttpStatusCode.Created, response.status)
            val redeemed = response.body<RedeemInviteResponse>()
            assertEquals(ClubRef(club, "4ºB"), redeemed.club)
            assertEquals(listOf(Role.PARENT, Role.CHILD, Role.CHILD), redeemed.sessions.map { it.role })
            assertEquals(listOf("", "Alba", "Bruno"), redeemed.sessions.map { it.nickname })
            redeemed.sessions.forEach {
                val me = client.getAs("/v1/me", it.token).body<MeResponse>()
                assertEquals(it.profileId, me.profileId, "every session works on this device")
            }
            val children = redeemed.sessions.filter { it.role == Role.CHILD }.map { it.profileId }.toSet()
            assertEquals(children, server.members(club), "the children join the club, the adult does not")

            val db = server.dependencies.database
            val adult = db.profileQueries.activeProfile(redeemed.sessions.first().profileId).executeAsOne()
            val consent = db.inviteQueries.consentsOfAccount(adult.account_id).executeAsOne()
            assertEquals(Terms.CURRENT_VERSION.toLong(), consent.terms_version)
            assertEquals(1, server.dependencies.invites.list(club).single().uses, "one family, one use")
        }
    }

    @Test
    fun withoutConsentToTheCurrentTermsNothingHappens() {
        val server = TestServer()
        val club = server.club(server.profile(Role.OWNER))
        val code = server.invite(club)
        server.run { client ->
            listOf(request(alba, consent = false), request(alba, terms = Terms.CURRENT_VERSION - 1)).forEach {
                val response = client.postAs("/v1/invites/$code/redeem", it)
                assertEquals(HttpStatusCode.UnprocessableEntity, response.status)
                assertEquals(ApiError(ErrorCodes.TERMS_NOT_ACCEPTED), response.body())
            }
            assertEquals(emptySet(), server.members(club))
            assertEquals(0, server.dependencies.invites.list(club).single().uses)
        }
    }

    @Test
    fun unknownExpiredRevokedAndUsedUpInvitationsLookTheSame() {
        val server = TestServer()
        val club = server.club(server.profile(Role.OWNER))
        val expired = server.invite(club, days = 1)
        val revoked = server.dependencies.invites.create(club, null, maxUses = 30, validForDays = 14)
            .also { server.dependencies.invites.revoke(it.id) }
            .code
        val usedUp = server.invite(club, uses = 1)
        server.run { client ->
            assertEquals(HttpStatusCode.Created, client.postAs("/v1/invites/$usedUp/redeem", request(alba)).status)
            server.clock.instant += 2.days
            listOf("TORRE-XXXXX", expired, revoked, usedUp).forEach {
                val response = client.postAs("/v1/invites/$it/redeem", request(bruno))
                assertEquals(HttpStatusCode.NotFound, response.status, it)
                assertEquals(ApiError(ErrorCodes.INVITE_INVALID), response.body())
            }
        }
    }

    @Test
    fun theCodeCanBeTypedInAnyCaseWithOrWithoutTheHyphen() {
        val server = TestServer()
        val club = server.club(server.profile(Role.OWNER))
        val code = server.invite(club)
        val typed = code.lowercase().replace("-", " ")
        server.run { client ->
            assertEquals(HttpStatusCode.Created, client.postAs("/v1/invites/$typed/redeem", request(alba)).status)
        }
    }

    @Test
    fun theAccentsASpanishKeyboardAddsDoNotBreakTheCode() {
        assertEquals("PEON7KQ2X", InviteCodes.normalize("peón-7kq2x"))
        assertEquals(InviteCodes.hash("PEON-7KQ2X"), InviteCodes.hash("Peón 7KQ2X"))
    }

    @Test
    fun aSecondAdultInTheFamilyDoesNotTakeTheChildrensNicknames() {
        val server = TestServer()
        val club = server.club(server.profile(Role.OWNER))
        server.run { client ->
            val adult = client.postAs("/v1/invites/${server.invite(club)}/redeem", request(alba))
                .body<RedeemInviteResponse>().sessions.first { it.role == Role.PARENT }
            server.profile(Role.PARENT, nickname = "", familyOf = adult.profileId)
            val response = client.postAs("/v1/invites/${server.invite(club)}/redeem", request(bruno), adult.token)
            assertEquals(HttpStatusCode.Created, response.status, "two adults, both without a nickname")
        }
    }

    @Test
    fun theFamilysAdultBringsAChildTheyHaveAndANewOneToASecondClub() {
        val server = TestServer()
        val owner = server.profile(Role.OWNER)
        val first = server.club(owner)
        val second = server.club(owner)
        server.run { client ->
            val family = client.postAs("/v1/invites/${server.invite(first)}/redeem", request(alba))
                .body<RedeemInviteResponse>().sessions
            val adult = family.first { it.role == Role.PARENT }
            val albaId = family.first { it.role == Role.CHILD }.profileId

            val response = client.postAs(
                "/v1/invites/${server.invite(second)}/redeem",
                request(bruno, existing = listOf(albaId)),
                adult.token,
            )
            assertEquals(HttpStatusCode.Created, response.status)
            val sessions = response.body<RedeemInviteResponse>().sessions
            assertEquals(listOf("Bruno"), sessions.map { it.nickname }, "only the new child gets a session")
            assertEquals(setOf(albaId, sessions.single().profileId), server.members(second))
            assertEquals(setOf(albaId), server.members(first))
            val siblings = client.getAs("/v1/family", adult.token).body<List<FamilyMember>>()
            assertEquals(listOf("", "Alba", "Bruno"), siblings.map { it.nickname }, "one family, not two")
        }
    }

    @Test
    fun onlyTheFamilysAdultBringsChildrenItAlreadyHas() {
        val server = TestServer()
        val owner = server.profile(Role.OWNER)
        val club = server.club(owner)
        val child = server.profile()
        val otherAdult = server.profile(Role.PARENT)
        server.run { client ->
            val code = server.invite(club)
            val asChild = client.postAs("/v1/invites/$code/redeem", request(alba), server.token(child))
            assertEquals(HttpStatusCode.Forbidden, asChild.status, "a child cannot sign anyone up")

            val anonymous = client.postAs("/v1/invites/$code/redeem", request(existing = listOf(child)))
            assertEquals(ApiError(ErrorCodes.UNKNOWN_PROFILE), anonymous.body())

            val stranger = client.postAs(
                "/v1/invites/$code/redeem",
                request(existing = listOf(child)),
                server.token(otherAdult),
            )
            assertEquals(HttpStatusCode.UnprocessableEntity, stranger.status)
            assertEquals(ApiError(ErrorCodes.UNKNOWN_PROFILE), stranger.body(), "someone else's child")

            val badToken = client.postAs("/v1/invites/$code/redeem", request(alba), "not-a-token")
            assertEquals(HttpStatusCode.Unauthorized, badToken.status, "not silently a second family")
            assertEquals(emptySet(), server.members(club))
        }
    }

    @Test
    fun nicknamesAndAvatarsAreChecked() {
        val server = TestServer()
        val club = server.club(server.profile(Role.OWNER))
        val code = server.invite(club)
        val refused = mapOf(
            NewChild("Put4", "queen-red") to ErrorCodes.NICKNAME_BLOCKED,
            NewChild("Ana2015", "queen-red") to ErrorCodes.NICKNAME_DIGITS,
            NewChild("ana@mail", "queen-red") to ErrorCodes.NICKNAME_CHARACTERS,
            NewChild("   ", "queen-red") to ErrorCodes.NICKNAME_LENGTH,
            NewChild("Supercalifragilístico", "queen-red") to ErrorCodes.NICKNAME_LENGTH,
            NewChild("Alba", "photo.jpg") to ErrorCodes.AVATAR_INVALID,
        )
        server.run { client ->
            refused.forEach { (child, problem) ->
                val response = client.postAs("/v1/invites/$code/redeem", request(child))
                assertEquals(ApiError(problem), response.body(), child.nickname)
            }
            val twins = client.postAs("/v1/invites/$code/redeem", request(alba, NewChild(" alba ", "king-blue")))
            assertEquals(ApiError(ErrorCodes.NICKNAME_TAKEN), twins.body(), "siblings need different nicknames")
            assertEquals(ApiError(ErrorCodes.NO_CHILDREN), client.postAs("/v1/invites/$code/redeem", request()).body())

            val tooMany = (1..Invites.MAX_CHILDREN + 1).map { NewChild("Peón $it", "pawn-red") }.toTypedArray()
            assertEquals(
                ApiError(ErrorCodes.TOO_MANY_CHILDREN),
                client.postAs("/v1/invites/$code/redeem", request(*tooMany)).body(),
            )
            val spaced = client.postAs("/v1/invites/$code/redeem", request(NewChild("  Peón   Veloz ", "pawn-red")))
            assertEquals("Peón Veloz", spaced.body<RedeemInviteResponse>().sessions.last().nickname)
            assertTrue(server.members(club).size == 1)
        }
    }

    @Test
    fun onlyTheClubsAdminsMakeAndRevokeItsInvitations() {
        val server = TestServer()
        val owner = server.profile(Role.OWNER)
        val club = server.club(owner)
        val member = server.profile()
        server.join(club, member)
        val parent = server.profile(Role.PARENT, familyOf = member)
        server.run { client ->
            val asMember = client.postAs("/v1/clubs/$club/invites", CreateInviteRequest(), server.token(member))
            assertEquals(HttpStatusCode.Forbidden, asMember.status)
            val asParent = client.postAs("/v1/clubs/$club/invites", CreateInviteRequest(), server.token(parent))
            assertEquals(HttpStatusCode.Forbidden, asParent.status, "a member's adult is not an admin")

            val ownerToken = server.token(owner)
            val created = client.postAs(
                "/v1/clubs/$club/invites",
                CreateInviteRequest(maxUses = 5, validForDays = 7),
                ownerToken,
            )
            assertEquals(HttpStatusCode.Created, created.status)
            val invite = created.body<CreatedInvite>()
            assertEquals(5, invite.maxUses)
            val listed = client.getAs("/v1/clubs/$club/invites", ownerToken).body<List<InviteSummary>>()
            assertEquals(listOf(invite.id), listed.map { it.id })

            assertEquals(
                HttpStatusCode.NotFound,
                client.deleteAs("/v1/invites/${invite.id}", server.token(parent)).status,
            )
            assertEquals(HttpStatusCode.NoContent, client.deleteAs("/v1/invites/${invite.id}", ownerToken).status)
            val afterRevoke = client.postAs("/v1/invites/${invite.code}/redeem", request(alba))
            assertEquals(ApiError(ErrorCodes.INVITE_INVALID), afterRevoke.body())

            val tooLong = client.postAs("/v1/clubs/$club/invites", CreateInviteRequest(validForDays = 365), ownerToken)
            assertEquals(HttpStatusCode.BadRequest, tooLong.status)
        }
    }
}
