package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ClubRef
import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.CreatedInvite
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.InviteDefaults
import com.goda87.ajedrez.api.InviteSummary
import com.goda87.ajedrez.api.NewChild
import com.goda87.ajedrez.api.RedeemInviteRequest
import com.goda87.ajedrez.api.RedeemInviteResponse
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.api.Terms
import com.goda87.ajedrez.server.db.ServerDatabase
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

/**
 * Club invitations (docs/SAFETY_PRIVACY.md, "Vías de entrada"): a code like `TORRE-7KQ2X`, handed out by the club's
 * admin, that expires, has a number of uses and can be revoked. An adult redeems it, accepting the terms, and
 * chooses which of their children join the club.
 */
public class Invites(
    private val database: ServerDatabase,
    private val clock: Clock,
    private val tokens: DeviceTokens,
) {
    public fun create(clubId: String, createdBy: String?, maxUses: Int, validForDays: Int): CreatedInvite {
        ensure(maxUses in 1..MAX_USES && validForDays in 1..MAX_DAYS) { ApiProblem.badRequest() }
        val now = clock.now()
        val expiresAt = (now + validForDays.days).toEpochMilliseconds()
        val id = Uuid.random().toString()
        val code = InviteCodes.generate(SecureRandom)
        database.inviteQueries.insertInvite(
            id,
            InviteCodes.hash(code),
            clubId,
            createdBy,
            now.toEpochMilliseconds(),
            expiresAt,
            maxUses.toLong(),
        )
        return CreatedInvite(id, code, expiresAt, maxUses)
    }

    public fun list(clubId: String): List<InviteSummary> = database.inviteQueries.invitesOfClub(
        clubId,
    ).executeAsList().map {
        InviteSummary(it.id, it.created_at, it.expires_at, it.max_uses.toInt(), it.uses.toInt(), it.revoked_at != null)
    }

    public fun clubOf(inviteId: String): String? = database.inviteQueries.clubOfInvite(inviteId).executeAsOneOrNull()

    public fun revoke(inviteId: String) {
        database.inviteQueries.revokeInvite(now = clock.now().toEpochMilliseconds(), id = inviteId)
    }

    /**
     * A new family when [caller] is `null`: an account, its adult and the new children, with a session for each
     * on this device. When [caller] is the family's adult, its children join too and only the new ones get a
     * session. All or nothing.
     */
    public fun redeem(code: String, request: RedeemInviteRequest, caller: DevicePrincipal?): RedeemInviteResponse {
        val newChildren = validate(request, caller)
        val existing = request.existingChildIds.distinct()
        return database.writeTransaction {
            val now = clock.now().toEpochMilliseconds()
            val invite = database.inviteQueries.usableInvite(InviteCodes.hash(code), now).executeAsOneOrNull()
            ensure(invite != null) { ApiProblem.notFound(ErrorCodes.INVITE_INVALID) }
            val accountId = caller?.accountId ?: Uuid.random().toString()
            checkFamily(caller, accountId, existing, newChildren)
            // The last check: two families racing for the last use cannot both pass it.
            ensure(database.inviteQueries.useInvite(invite.id, now).value == 1L) {
                ApiProblem.notFound(ErrorCodes.INVITE_INVALID)
            }

            fun newProfile(nickname: String, avatarId: String, role: Role): SessionGrant {
                val id = Uuid.random().toString()
                database.profileQueries.insertProfile(id, accountId, nickname, avatarId, role.name, now)
                return SessionGrant(id, nickname, avatarId, role, tokens.issue(id, request.platform))
            }

            val sessions = mutableListOf<SessionGrant>()
            if (caller == null) {
                database.profileQueries.insertAccount(accountId, null, now)
                // The adult's profile holds the session that manages the family; nobody else ever sees it.
                sessions += newProfile(nickname = "", avatarId = "", Role.PARENT)
            }
            database.inviteQueries.insertConsent(accountId, Terms.CURRENT_VERSION.toLong(), invite.id, now)
            val created = newChildren.map { newProfile(it.nickname, it.avatarId, Role.CHILD) }
            sessions += created
            (existing + created.map { it.profileId }).forEach {
                database.clubQueries.insertMemberIfAbsent(invite.club_id, it, ClubRole.MEMBER.name, now)
                // A new invitation from the club lets back in a child its admin had taken out.
                database.clubQueries.forgetRemoval(invite.club_id, it)
            }
            RedeemInviteResponse(ClubRef(invite.club_id, invite.club_name), sessions)
        }
    }

    /** What can be refused before touching the database. Returns the new children with normalized nicknames. */
    private fun validate(request: RedeemInviteRequest, caller: DevicePrincipal?): List<NewChild> {
        ensure(request.parentalConsent && request.termsVersion == Terms.CURRENT_VERSION) {
            ApiProblem.invalid(ErrorCodes.TERMS_NOT_ACCEPTED)
        }
        ensure(request.platform in Platforms.ALL) { ApiProblem.badRequest() }
        ensure(caller?.role != Role.CHILD) { ApiProblem.forbidden() }
        ensure(caller != null || request.existingChildIds.isEmpty()) {
            ApiProblem.invalid(ErrorCodes.UNKNOWN_PROFILE)
        }
        val newChildren = request.newChildren.map { it.copy(nickname = Nicknames.normalize(it.nickname)) }
        newChildren.forEach { child ->
            val problem = Nicknames.problem(child.nickname)
            ensure(problem == null) { ApiProblem.invalid(problem.orEmpty()) }
            ensure(Avatars.isValid(child.avatarId)) { ApiProblem.invalid(ErrorCodes.AVATAR_INVALID) }
        }
        ensure(newChildren.isNotEmpty() || request.existingChildIds.isNotEmpty()) {
            ApiProblem.invalid(ErrorCodes.NO_CHILDREN)
        }
        return newChildren
    }

    private fun checkFamily(
        caller: DevicePrincipal?,
        accountId: String,
        existing: List<String>,
        newChildren: List<NewChild>,
    ) {
        existing.forEach {
            val child = database.profileQueries.childOfAccount(it, accountId).executeAsOneOrNull()
            ensure(child != null) { ApiProblem.invalid(ErrorCodes.UNKNOWN_PROFILE) }
        }
        val children = if (caller == null) 0 else database.profileQueries.countChildren(accountId).executeAsOne()
        ensure(children + newChildren.size <= MAX_CHILDREN) { ApiProblem.invalid(ErrorCodes.TOO_MANY_CHILDREN) }
        // Siblings tell each other apart by nickname, as on the device ("¿Quién juega?").
        val taken = if (caller == null) {
            emptyList()
        } else {
            database.profileQueries.childrenOfAccount(accountId).executeAsList().map { it.nickname.lowercase() }
        }
        val names = taken + newChildren.map { it.nickname.lowercase() }
        ensure(names.size == names.toSet().size) { ApiProblem.invalid(ErrorCodes.NICKNAME_TAKEN) }
    }

    public companion object {
        public const val DEFAULT_USES: Int = InviteDefaults.USES
        public const val DEFAULT_DAYS: Int = InviteDefaults.DAYS
        public const val MAX_USES: Int = 200
        public const val MAX_DAYS: Int = 30

        /** Plenty for siblings in different classes; a cap on what one redeem can create. */
        public const val MAX_CHILDREN: Int = 8
    }
}

/** `TORRE-7KQ2X`: a chess word to read it out loud, then 5 characters that cannot be confused (no 0/O, 1/I). */
public object InviteCodes {
    private val WORDS = listOf("TORRE", "ALFIL", "REINA", "PEON", "JAQUE", "TABLAS", "ENROQUE", "CASILLA")
    private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val RANDOM_PART = 5

    public fun generate(random: Random): String {
        val tail = (1..RANDOM_PART).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")
        return "${WORDS[random.nextInt(WORDS.size)]}-$tail"
    }

    /**
     * As typed: any case, with or without the hyphen or spaces, and with the accents a Spanish keyboard adds
     * (`peón-7kq2x`).
     */
    public fun normalize(code: String): String = withoutAccents(code)
        .uppercase()
        .filter { it in 'A'..'Z' || it in '0'..'9' }

    public fun hash(code: String): String = DeviceTokens.hash(normalize(code))
}
