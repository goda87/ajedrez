package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ChallengeView
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.server.db.ServerDatabase
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

/**
 * Challenges between children (docs/SAFETY_PRIVACY.md): only to someone they may play — a sibling or a clubmate
 * who has not blocked them, nor been blocked (`mayPlay`). To anyone else the challenge cannot be sent, and the
 * answer is the same as for a profile that does not exist.
 */
public class Challenges(
    private val database: ServerDatabase,
    private val clock: Clock,
    private val games: Games,
    private val hub: EventSink,
) {
    public fun create(from: String, request: ChallengeRequest): ChallengeView {
        val days = request.daysPerMove
        ensure(days == null || (request.mode == GameMode.TURN && days in 1..Games.MAX_DAYS_PER_MOVE)) {
            ApiProblem.badRequest()
        }
        val to = request.toProfileId
        val (view, events) = database.writeTransaction {
            val now = clock.now()
            ensure(mayPlay(from, to)) { ApiProblem.notFound() }
            val nowMillis = now.toEpochMilliseconds()
            ensure(database.challengeQueries.pendingBetween(nowMillis, from, to).executeAsList().isEmpty()) {
                ApiProblem.conflict(ErrorCodes.CHALLENGE_EXISTS)
            }
            ensure(database.challengeQueries.countPendingFrom(from, nowMillis).executeAsOne() < MAX_PENDING) {
                ApiProblem.invalid(ErrorCodes.TOO_MANY_CHALLENGES)
            }
            val id = Uuid.random().toString()
            database.challengeQueries.insertChallenge(
                id,
                from,
                to,
                request.mode.name,
                request.color.name,
                days?.toLong(),
                nowMillis,
                (now + LIFETIME).toEpochMilliseconds(),
            )
            val view = pending(from).first { it.id == id }
            view to listOf(to to ServerEvent.ChallengeReceived(view))
        }
        hub.publish(events)
        return view
    }

    /** Pending challenges the profile sent or received, newest first. */
    public fun pending(profileId: String): List<ChallengeView> =
        database.challengeQueries.pendingOf(profileId, clock.now().toEpochMilliseconds()).executeAsList().map {
            ChallengeView(
                id = it.id,
                from = ProfileCard(it.from_profile_id, it.from_nickname, it.from_avatar),
                to = ProfileCard(it.to_profile_id, it.to_nickname, it.to_avatar),
                mode = GameMode.valueOf(it.mode),
                color = ColorChoice.valueOf(it.color),
                daysPerMove = it.days_per_move?.toInt(),
                createdAt = it.created_at,
                expiresAt = it.expires_at,
            )
        }

    /** The challenged child accepts: the game starts. Returns its id. */
    public fun accept(challengeId: String, profileId: String): String {
        val (gameId, events) = database.writeTransaction {
            val challenge = pendingFor(challengeId) { it.to_profile_id == profileId }
            // Still allowed: a block, or leaving the club, since the challenge was sent ends it.
            ensure(mayPlay(challenge.from_profile_id, challenge.to_profile_id)) { ApiProblem.notFound() }
            val challengerWhite = when (ColorChoice.valueOf(challenge.color)) {
                ColorChoice.WHITE -> true
                ColorChoice.BLACK -> false
                ColorChoice.RANDOM -> SecureRandom.nextBoolean()
            }
            val (white, black) = if (challengerWhite) {
                challenge.from_profile_id to challenge.to_profile_id
            } else {
                challenge.to_profile_id to challenge.from_profile_id
            }
            val now = clock.now().toEpochMilliseconds()
            val mode = GameMode.valueOf(challenge.mode)
            val gameId = games.create(white, black, mode, challenge.days_per_move?.toInt(), now)
            settle(challengeId, "ACCEPTED", gameId)
            gameId to listOf(challenge.from_profile_id to ServerEvent.ChallengeAccepted(challengeId, gameId))
        }
        hub.publish(events)
        return gameId
    }

    public fun decline(challengeId: String, profileId: String) {
        val events = database.writeTransaction {
            val challenge = pendingFor(challengeId) { it.to_profile_id == profileId }
            settle(challengeId, "DECLINED", null)
            listOf(challenge.from_profile_id to ServerEvent.ChallengeDeclined(challengeId))
        }
        hub.publish(events)
    }

    public fun cancel(challengeId: String, profileId: String) {
        val events = database.writeTransaction {
            val challenge = pendingFor(challengeId) { it.from_profile_id == profileId }
            settle(challengeId, "CANCELLED", null)
            listOf(challenge.to_profile_id to ServerEvent.ChallengeCancelled(challengeId))
        }
        hub.publish(events)
    }

    /** A pending, unexpired challenge that [mine] says the caller may act on; anything else is 404. */
    private fun pendingFor(challengeId: String, mine: (migrations.Challenge) -> Boolean): migrations.Challenge {
        val challenge = database.challengeQueries.challenge(challengeId).executeAsOneOrNull()
        val usable = challenge != null && mine(challenge) && challenge.status == "PENDING" &&
            challenge.expires_at > clock.now().toEpochMilliseconds()
        ensure(usable && challenge != null) { ApiProblem.notFound() }
        return challenge
    }

    private fun settle(challengeId: String, status: String, gameId: String?) {
        val changed = database.challengeQueries
            .settle(status = status, gameId = gameId, id = challengeId, now = clock.now().toEpochMilliseconds())
            .value
        ensure(changed == 1L) { ApiProblem.notFound() }
    }

    private fun mayPlay(from: String, to: String) =
        database.profileQueries.mayPlay(from = from, to = to).executeAsOne() > 0

    public companion object {
        public val LIFETIME: Duration = 7.days

        /** Enough for a class; a cap on what one child can send at once. */
        public const val MAX_PENDING: Long = 10L
    }
}

/**
 * Blocking (docs/SAFETY_PRIVACY.md, "Moderación"): immediate, unilateral and silent. Pending challenges between
 * the two end; no new ones or reactions either way (`mayPlay`). The blocked child is not told.
 */
public class Blocks(private val database: ServerDatabase, private val clock: Clock) {
    public fun block(blocker: String, blocked: String) {
        database.writeTransaction {
            // Only someone they can see; anyone else does not exist for them.
            ensure(database.profileQueries.inCircle(viewer = blocker, other = blocked).executeAsOne() > 0) {
                ApiProblem.notFound()
            }
            database.blockQueries.insertBlock(blocker, blocked, clock.now().toEpochMilliseconds())
            database.challengeQueries.cancelBetween(blocker, blocked)
        }
    }

    public fun unblock(blocker: String, blocked: String) {
        database.blockQueries.deleteBlock(blocker = blocker, blocked = blocked)
    }

    public fun list(blocker: String): List<ProfileCard> = database.blockQueries.blockedBy(blocker).executeAsList()
        .map { ProfileCard(it.id, it.nickname, it.avatar_id) }
}
