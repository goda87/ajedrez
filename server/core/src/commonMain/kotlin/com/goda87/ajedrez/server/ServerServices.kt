package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ClubRole
import com.goda87.ajedrez.api.ClubSummary
import com.goda87.ajedrez.api.FamilyMember
import com.goda87.ajedrez.api.LinkedDevice
import com.goda87.ajedrez.api.MeResponse
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.server.db.ServerDatabase
import kotlin.time.Clock

/**
 * Every service of the backend over one database, as both hosts build it: Ktor in `ServerDependencies`, the Durable
 * Object in `WorkerServer`. Live events go to [events]; [presence] says who has the event stream open.
 */
public class ServerServices(
    public val database: ServerDatabase,
    public val clock: Clock,
    public val events: EventSink,
    presence: Presence,
) {
    public val tokens: DeviceTokens = DeviceTokens(database, clock)
    public val invites: Invites = Invites(database, clock, tokens)
    public val deviceLinks: DeviceLinks = DeviceLinks(database, clock, tokens)
    public val games: Games = Games(database, clock, events, presence)
    public val challenges: Challenges = Challenges(database, clock, games, events)
    public val blocks: Blocks = Blocks(database, clock)
    public val profiles: Profiles = Profiles(database, clock, tokens)

    /**
     * The profile's role in [clubId], or `null` when they are not in it (or it does not exist). An adult who runs
     * the club is in it themselves, usually as its admin; any other adult reaches their children's clubs as a
     * member.
     */
    public fun clubRoleOf(principal: DevicePrincipal, clubId: String): ClubRole? {
        if (principal.role == Role.OWNER) {
            return database.clubQueries.clubExists(clubId).executeAsOneOrNull()?.let { ClubRole.CLUB_ADMIN }
        }
        val stored = database.clubQueries.memberRole(clubId, principal.profileId).executeAsOneOrNull()
        val own = ClubRole.entries.firstOrNull { it.name == stored }
        return own ?: ClubRole.MEMBER.takeIf {
            principal.role == Role.PARENT &&
                database.clubQueries.accountInClub(clubId, principal.accountId).executeAsOne() > 0
        }
    }

    /** Up only if the database answers. */
    public fun health() {
        database.clubQueries.clubExists("").executeAsOneOrNull()
    }

    /** `null` when the profile is gone: the host answers 401. */
    public fun me(principal: DevicePrincipal): MeResponse? =
        database.profileQueries.activeProfile(principal.profileId).executeAsOneOrNull()
            ?.let { MeResponse(it.id, it.nickname, it.avatar_id, principal.role) }

    /** The clubs [principal] may know about, with which of their family are in each. */
    public fun clubsOf(principal: DevicePrincipal): List<ClubSummary> {
        // A child sees their own clubs, not their siblings'.
        if (principal.role == Role.CHILD) {
            return database.clubQueries.clubsOfProfile(principal.profileId).executeAsList()
                .map { ClubSummary(it.id, it.name, listOf(principal.profileId)) }
        }
        val ofFamily = database.clubQueries.clubsOfAccount(principal.accountId).executeAsList().map {
            ClubSummary(it.id, it.name, it.profile_ids.orEmpty().split(',').filter(String::isNotEmpty))
        }
        if (principal.role != Role.OWNER) return ofFamily
        val profiles = ofFamily.associate { it.id to it.profileIds }
        return database.clubQueries.allClubs().executeAsList()
            .map { ClubSummary(it.id, it.name, profiles[it.id].orEmpty()) }
    }

    /** Siblings play each other without sharing a club: the family is an implicit club. */
    public fun family(principal: DevicePrincipal): List<FamilyMember> = if (principal.role == Role.CHILD) {
        database.profileQueries.childrenOfAccount(principal.accountId).executeAsList()
            .map { FamilyMember(it.id, it.nickname, it.avatar_id, Role.CHILD) }
    } else {
        database.profileQueries.profilesOfAccount(principal.accountId).executeAsList()
            .map { FamilyMember(it.id, it.nickname, it.avatar_id, Role.valueOf(it.role)) }
    }

    /** The members of [clubId] that [principal] may see; the host has checked they are in the club. */
    public fun members(principal: DevicePrincipal, clubId: String): List<ProfileCard> =
        database.clubQueries.membersVisibleTo(
            clubId = clubId,
            viewerIsOwner = principal.role == Role.OWNER,
            viewerAccountId = principal.accountId,
            viewerChildId = principal.profileId.takeIf { principal.role == Role.CHILD },
        ).executeAsList()
            .map { ProfileCard(it.id, it.nickname, it.avatar_id) }

    /** Deletes an invitation, for the admins of its club only; to anyone else it does not exist. */
    public fun revokeInvite(principal: DevicePrincipal, inviteId: String) {
        val club = invites.clubOf(inviteId)
        if (club == null || clubRoleOf(principal, club) != ClubRole.CLUB_ADMIN) throw ApiProblem.notFound()
        invites.revoke(inviteId)
    }

    public fun devices(principal: DevicePrincipal): List<LinkedDevice> {
        val unusedSince = (clock.now() - DeviceTokens.UNUSED_FOR).toEpochMilliseconds()
        return database.deviceSessionQueries.activeSessionsOfAccount(principal.accountId, unusedSince).executeAsList()
            .map {
                LinkedDevice(
                    id = it.id,
                    profileId = it.profile_id,
                    nickname = it.nickname,
                    platform = it.platform,
                    createdAt = it.created_at,
                    lastSeenAt = it.last_seen_at,
                    current = it.id == principal.sessionId,
                )
            }
    }

    /** Another family's session, or one already gone: nothing to see here (404). */
    public fun revokeDevice(principal: DevicePrincipal, sessionId: String) {
        val revoked = database.deviceSessionQueries.revokeSessionOfAccount(
            now = clock.now().toEpochMilliseconds(),
            id = sessionId,
            accountId = principal.accountId,
        ).value
        if (revoked != 1L) throw ApiProblem.notFound()
    }

    /** A club admin takes a child out of their club; the family's adult takes their own child out of any. */
    public fun leaveClub(principal: DevicePrincipal, clubId: String, profileId: String) {
        profiles.leave(principal, clubId, profileId) { clubRoleOf(principal, clubId) == ClubRole.CLUB_ADMIN }
    }
}
