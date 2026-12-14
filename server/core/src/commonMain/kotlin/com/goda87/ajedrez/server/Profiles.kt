package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.AddChildRequest
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.ProfileUpdate
import com.goda87.ajedrez.api.ReportReasons
import com.goda87.ajedrez.api.ReportRequest
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.server.db.ServerDatabase
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

/**
 * Managing the family's online profiles (plan 5.4), always by an adult: adding a child, renaming, changing an
 * avatar, putting a child in or out of the family's clubs, and erasing a child — or the whole family — with
 * everything the server holds about them (the right to erasure). Club admins may also rename a child of their club
 * and take them out of it. Anyone else gets a 404, as if the profile did not exist.
 */
public class Profiles(
    private val database: ServerDatabase,
    private val clock: Clock,
    private val tokens: DeviceTokens,
) {
    /** The new child gets a session on the adult's device straight away, so they can play there. */
    public fun addChild(caller: DevicePrincipal, child: AddChildRequest): SessionGrant {
        val nickname = validNickname(child.nickname)
        ensure(Avatars.isValid(child.avatarId)) { ApiProblem.invalid(ErrorCodes.AVATAR_INVALID) }
        ensure(child.platform in Platforms.ALL) { ApiProblem.badRequest() }
        return database.writeTransaction {
            val children = database.profileQueries.countChildren(caller.accountId).executeAsOne()
            ensure(children < Invites.MAX_CHILDREN) { ApiProblem.invalid(ErrorCodes.TOO_MANY_CHILDREN) }
            ensure(!siblingHas(caller.accountId, nickname, except = null)) {
                ApiProblem.invalid(ErrorCodes.NICKNAME_TAKEN)
            }
            val id = Uuid.random().toString()
            val now = clock.now().toEpochMilliseconds()
            database.profileQueries.insertProfile(id, caller.accountId, nickname, child.avatarId, Role.CHILD.name, now)
            SessionGrant(id, nickname, child.avatarId, Role.CHILD, tokens.issue(id, child.platform))
        }
    }

    /** The family's adult may change both; a club admin only renames (a nickname that slipped past the filter). */
    public fun update(caller: DevicePrincipal, profileId: String, update: ProfileUpdate): ProfileCard {
        val nickname = update.nickname?.let(::validNickname)
        update.avatarId?.let { ensure(Avatars.isValid(it)) { ApiProblem.invalid(ErrorCodes.AVATAR_INVALID) } }
        return database.writeTransaction {
            val target = database.profileQueries.activeProfile(profileId).executeAsOneOrNull()
                ?.takeIf { it.role == Role.CHILD.name }
            ensure(target != null) { ApiProblem.notFound() }
            val family = target.account_id == caller.accountId || caller.role == Role.OWNER
            val clubAdmin = database.profileQueries.adminOfClubWith(caller.profileId, profileId).executeAsOne() > 0
            ensure(family || (clubAdmin && update.avatarId == null)) { ApiProblem.notFound() }
            if (nickname != null) {
                ensure(!siblingHas(target.account_id, nickname, except = profileId)) {
                    ApiProblem.invalid(ErrorCodes.NICKNAME_TAKEN)
                }
                database.profileQueries.updateNickname(nickname = nickname, id = profileId)
            }
            update.avatarId?.let { database.profileQueries.updateAvatar(avatarId = it, id = profileId) }
            ProfileCard(profileId, nickname ?: target.nickname, update.avatarId ?: target.avatar_id)
        }
    }

    /** Erases one child of the caller's family, with their sessions, games, challenges and reports. */
    public fun erase(caller: DevicePrincipal, profileId: String): Unit = database.writeTransaction {
        val child = if (caller.role == Role.OWNER) {
            database.profileQueries.activeProfile(profileId).executeAsOneOrNull()?.takeIf { it.role == Role.CHILD.name }
        } else {
            database.profileQueries.childOfAccount(profileId, caller.accountId).executeAsOneOrNull()
        }
        ensure(child != null) { ApiProblem.notFound() }
        database.profileQueries.eraseProfile(profileId)
    }

    /** Erases the caller's whole family: the account, every profile and everything that hangs from them. */
    public fun eraseFamily(caller: DevicePrincipal): Unit = database.writeTransaction {
        database.profileQueries.eraseAccount(caller.accountId)
    }

    /** Puts a child of the caller's family in [clubId], where some of the family already is. */
    public fun join(caller: DevicePrincipal, clubId: String, profileId: String): Unit = database.writeTransaction {
        val child = database.profileQueries.childOfAccount(profileId, caller.accountId).executeAsOneOrNull()
        val familyInClub = database.clubQueries.accountInClub(clubId, caller.accountId).executeAsOne() > 0
        // A child the club's admin took out comes back only with a new invitation from the club.
        val removed = database.clubQueries.wasRemoved(clubId, profileId).executeAsOne() > 0
        ensure(child != null && familyInClub && !removed) { ApiProblem.notFound() }
        database.clubQueries.insertMemberIfAbsent(clubId, profileId, "MEMBER", clock.now().toEpochMilliseconds())
    }

    /**
     * Takes a child out of [clubId]: their family's adult, or the club's admin ([isClubAdmin]). Pending challenges
     * with former clubmates disappear on their own (they are listed only while the two share a club).
     */
    public fun leave(caller: DevicePrincipal, clubId: String, profileId: String, isClubAdmin: () -> Boolean): Unit =
        database.writeTransaction {
            val ownChild = database.profileQueries.childOfAccount(profileId, caller.accountId).executeAsOneOrNull()
            val member = database.clubQueries.memberRole(clubId, profileId).executeAsOneOrNull()
            // A club admin takes children out, never another adult of the club (a co-admin, a parent).
            val child = database.profileQueries.activeProfile(profileId).executeAsOneOrNull()?.role == Role.CHILD.name
            // Asked inside the transaction, so a role taken away meanwhile counts.
            val byAdmin = ownChild == null && isClubAdmin()
            ensure(member != null && child && (ownChild != null || byAdmin)) { ApiProblem.notFound() }
            database.clubQueries.removeMember(clubId = clubId, profileId = profileId)
            if (byAdmin) database.clubQueries.recordRemoval(clubId, profileId, clock.now().toEpochMilliseconds())
            // Challenges with former clubmates would only come back to life if the child rejoined.
            database.challengeQueries.cancelOrphanedOf(profileId)
        }

    /** Flags a profile the caller can see. At most [MAX_REPORTS_A_DAY] a day per profile. */
    public fun report(caller: DevicePrincipal, request: ReportRequest) {
        ensure(request.reason in ReportReasons.ALL) { ApiProblem.invalid(ErrorCodes.UNKNOWN_REASON) }
        database.writeTransaction {
            // Someone the caller has played can be reported even after either left the club: the game is still there.
            val played = database.gameQueries.haveGame(caller.profileId, request.profileId).executeAsOne() > 0
            val visible = if (played) {
                1L
            } else {
                when (caller.role) {
                    Role.CHILD -> database.profileQueries.inCircle(caller.profileId, request.profileId).executeAsOne()
                    Role.PARENT -> database.profileQueries.adultSees(request.profileId, caller.accountId).executeAsOne()
                    Role.OWNER -> database.profileQueries.activeProfile(request.profileId).executeAsList().size.toLong()
                }
            }
            ensure(visible > 0 && request.profileId != caller.profileId) { ApiProblem.notFound() }
            val now = clock.now()
            val recent = database.reportQueries
                .reportsSince(caller.profileId, (now - 1.days).toEpochMilliseconds())
                .executeAsOne()
            ensure(recent < MAX_REPORTS_A_DAY) {
                ApiProblem.tooManyRequests()
            }
            // Only a game between the two is kept; any other id is dropped rather than refused: it only gives context.
            val gameId = request.gameId?.takeIf {
                database.gameQueries.gameBetween(it, caller.profileId, request.profileId).executeAsOne() > 0
            }
            database.reportQueries.insertReport(
                Uuid.random().toString(),
                caller.profileId,
                request.profileId,
                gameId,
                request.reason,
                now.toEpochMilliseconds(),
            )
        }
    }

    private fun validNickname(raw: String): String {
        val nickname = Nicknames.normalize(raw)
        val problem = Nicknames.problem(nickname)
        ensure(problem == null) { ApiProblem.invalid(problem.orEmpty()) }
        return nickname
    }

    /** Siblings tell each other apart by nickname, as on the device ("¿Quién juega?"). */
    private fun siblingHas(accountId: String, nickname: String, except: String?): Boolean =
        database.profileQueries.childrenOfAccount(accountId).executeAsList()
            .any { it.id != except && it.nickname.lowercase() == nickname.lowercase() }

    public companion object {
        public const val MAX_REPORTS_A_DAY: Long = 10L
    }
}
