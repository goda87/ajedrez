package com.goda87.ajedrez.online.data

import com.goda87.ajedrez.api.ChallengeRequest
import com.goda87.ajedrez.api.ChallengeView
import com.goda87.ajedrez.api.ColorChoice
import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.PlayerColor
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.apiclient.AccountApi
import com.goda87.ajedrez.apiclient.ApiException
import com.goda87.ajedrez.apiclient.ChallengesApi
import com.goda87.ajedrez.apiclient.GamesApi
import com.goda87.ajedrez.apiclient.OnlineDisabledException
import com.goda87.ajedrez.apiclient.OnlineEvents
import com.goda87.ajedrez.apiclient.OnlineSessions
import com.goda87.ajedrez.apiclient.OnlineSignal
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.online.domain.LiveClock
import com.goda87.ajedrez.online.domain.OnlineChallenge
import com.goda87.ajedrez.online.domain.OnlineCircleRepository
import com.goda87.ajedrez.online.domain.OnlineColor
import com.goda87.ajedrez.online.domain.OnlineException
import com.goda87.ajedrez.online.domain.OnlineGame
import com.goda87.ajedrez.online.domain.OnlineGamesRepository
import com.goda87.ajedrez.online.domain.OnlineIdentity
import com.goda87.ajedrez.online.domain.OnlineMate
import com.goda87.ajedrez.online.domain.OnlineMode
import com.goda87.ajedrez.online.domain.OnlineMove
import com.goda87.ajedrez.online.domain.OnlineProblem
import com.goda87.ajedrez.online.domain.OnlineUpdate
import com.goda87.ajedrez.online.domain.ReportReason
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.transform

/**
 * Online play on the backend, as the active player ("¿Quién juega?"): their linked session in [OnlineSessions]
 * is the token every call uses. A player without one is simply not online on this device.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<OnlineCircleRepository>())
@ContributesBinding(AppScope::class, binding = binding<OnlineGamesRepository>())
public class ServerOnlinePlay(
    private val accounts: AccountApi,
    private val challengesApi: ChallengesApi,
    private val gamesApi: GamesApi,
    private val sessions: OnlineSessions,
    private val events: OnlineEvents,
    private val profiles: ProfileRepository,
    private val logger: Logger,
) : OnlineCircleRepository, OnlineGamesRepository {
    private val session: Flow<SessionGrant?> = combine(profiles.activeProfileId, sessions.state) { active, state ->
        active?.let { state.forLocalProfile(it.value) }
    }.distinctUntilChanged()

    override val identity: Flow<OnlineIdentity?> = combine(profiles.activeProfileId, sessions.state) { active, state ->
        active?.let { state.forLocalProfile(it.value) }?.let { OnlineIdentity(it.profileId, it.nickname, it.avatarId) }
    }.distinctUntilChanged()

    override suspend fun mates(): List<OnlineMate> = asMe { me ->
        val siblings = accounts.family(me.token).filter { it.role == Role.CHILD && it.profileId != me.profileId }
            .map { OnlineMate(it.profileId, it.nickname, it.avatarId, sibling = true) }
        val clubmates = accounts.clubs(me.token).flatMap { accounts.members(me.token, it.id) }
            .filter { it.profileId != me.profileId }
            .map { it.mate(sibling = false) }
        val blocked = challengesApi.blocks(me.token).map { it.profileId }.toSet()
        (siblings + clubmates).distinctBy { it.id }.filter { it.id !in blocked }.sortedBy { it.nickname.lowercase() }
    }

    override suspend fun challenges(): List<OnlineChallenge> = asMe { me ->
        challengesApi.challenges(me.token).map { it.toDomain(me.profileId) }
    }

    override suspend fun challenge(mateId: String, mode: OnlineMode, daysPerMove: Int?): Unit = asMe { me ->
        val request = ChallengeRequest(mateId, GameMode.valueOf(mode.name), ColorChoice.RANDOM, daysPerMove)
        challengesApi.challenge(me.token, request)
        Unit
    }

    override suspend fun accept(challengeId: String): String = asMe { me ->
        challengesApi.acceptChallenge(me.token, challengeId).id
    }

    override suspend fun decline(challengeId: String): Unit = asMe { me ->
        challengesApi.declineChallenge(me.token, challengeId)
    }

    override suspend fun cancel(challengeId: String): Unit = asMe { me ->
        challengesApi.cancelChallenge(me.token, challengeId)
    }

    override suspend fun block(mateId: String): Unit = asMe { me -> challengesApi.block(me.token, mateId) }

    override suspend fun report(mateId: String, reason: ReportReason, gameId: String?): Unit = asMe { me ->
        challengesApi.report(me.token, mateId, reason.id, gameId)
    }

    override suspend fun games(finished: Boolean): List<OnlineGame> = asMe { me ->
        gamesApi.games(me.token, if (finished) GameStatus.FINISHED else GameStatus.ACTIVE).map {
            it.toDomain(me.profileId)
        }
    }

    override suspend fun game(gameId: String): OnlineGame = asMe { me ->
        gamesApi.game(me.token, gameId).toDomain(me.profileId)
    }

    override suspend fun move(gameId: String, ply: Int, uci: String): OnlineGame = asMe { me ->
        gamesApi.move(me.token, gameId, ply, uci).toDomain(me.profileId)
    }

    override suspend fun resign(gameId: String): OnlineGame = asMe { me ->
        gamesApi.resign(me.token, gameId).toDomain(me.profileId)
    }

    override suspend fun offerDraw(gameId: String): OnlineGame = asMe { me ->
        gamesApi.offerDraw(me.token, gameId).toDomain(me.profileId)
    }

    override suspend fun declineDraw(gameId: String): OnlineGame = asMe { me ->
        gamesApi.declineDraw(me.token, gameId).toDomain(me.profileId)
    }

    override suspend fun react(gameId: String, reactionId: String): Unit = asMe { me ->
        gamesApi.react(me.token, gameId, reactionId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun updates(): Flow<OnlineUpdate> = session.flatMapLatest { me ->
        if (me == null) {
            emptyFlow()
        } else {
            // SessionEnded reaches the screens first; forgetting the session ends this very stream.
            events.events(me.token).transform { signal ->
                signal.toUpdate()?.let { emit(it) }
                if (signal == OnlineSignal.SessionEnded) sessions.forget(me.profileId)
            }
        }
    }

    /** Runs [block] as the active player; every failure becomes an [OnlineException]. */
    private suspend fun <T> asMe(block: suspend (SessionGrant) -> T): T {
        val me = activeSession()
        return try {
            block(me)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (
            @Suppress("TooGenericExceptionCaught") failure: Exception,
        ) {
            throw problemFor(failure, me)
        }
    }

    private suspend fun activeSession(): SessionGrant {
        val active = profiles.activeProfileId.value?.value
        return active?.let { sessions.current().forLocalProfile(it) }
            ?: throw OnlineException(OnlineProblem.NOT_ONLINE)
    }

    /** The [OnlineException] for a failed call; a 401 also forgets the player's session on this device. */
    private suspend fun problemFor(failure: Exception, me: SessionGrant): OnlineException = when {
        failure is OnlineDisabledException -> {
            OnlineException(OnlineProblem.OFFLINE, failure)
        }

        failure is ApiException && failure.isUnauthorized -> {
            sessions.forget(me.profileId)
            OnlineException(OnlineProblem.SESSION_ENDED, failure)
        }

        failure is ApiException -> {
            OnlineException(problemOf(failure), failure)
        }

        else -> {
            // No connection or the server is down: engines throw different types for it.
            logger.warn(TAG, "Online call failed", failure)
            OnlineException(OnlineProblem.UNAVAILABLE, failure)
        }
    }

    private companion object {
        const val TAG = "OnlinePlay"
    }
}

internal fun problemOf(refused: ApiException): OnlineProblem = when (refused.code) {
    ErrorCodes.CHALLENGE_EXISTS -> OnlineProblem.CHALLENGE_EXISTS
    ErrorCodes.TOO_MANY_CHALLENGES -> OnlineProblem.TOO_MANY_CHALLENGES
    ErrorCodes.ILLEGAL_MOVE -> OnlineProblem.ILLEGAL_MOVE
    ErrorCodes.NOT_YOUR_TURN, ErrorCodes.PLY_CONFLICT -> OnlineProblem.NOT_YOUR_TURN
    ErrorCodes.GAME_OVER -> OnlineProblem.GAME_OVER
    ErrorCodes.TOO_MANY_REQUESTS -> OnlineProblem.TOO_MANY_REQUESTS
    ErrorCodes.NOT_FOUND -> OnlineProblem.GONE
    else -> OnlineProblem.UNAVAILABLE
}

internal fun ServerEvent.toUpdate(): OnlineUpdate? = when (this) {
    ServerEvent.Ready,
    is ServerEvent.ChallengeReceived,
    is ServerEvent.ChallengeAccepted,
    is ServerEvent.ChallengeDeclined,
    is ServerEvent.ChallengeCancelled,
    -> OnlineUpdate.Reload

    is ServerEvent.MovePlayed -> OnlineUpdate.GameChanged(gameId)

    is ServerEvent.DrawOffered -> OnlineUpdate.GameChanged(gameId)

    is ServerEvent.DrawDeclined -> OnlineUpdate.GameChanged(gameId)

    is ServerEvent.GameFinished -> OnlineUpdate.GameChanged(gameId)

    is ServerEvent.GameModeChanged -> OnlineUpdate.GameChanged(gameId)

    is ServerEvent.Reaction -> OnlineUpdate.Reaction(gameId, reactionId)
}

private fun OnlineSignal.toUpdate(): OnlineUpdate? = when (this) {
    is OnlineSignal.Event -> event.toUpdate()
    OnlineSignal.SessionEnded -> OnlineUpdate.SessionEnded
}

private fun ProfileCard.mate(sibling: Boolean) = OnlineMate(profileId, nickname, avatarId, sibling)

internal fun ChallengeView.toDomain(me: String): OnlineChallenge {
    val incoming = to.profileId == me
    return OnlineChallenge(
        id = id,
        mate = (if (incoming) from else to).mate(sibling = false),
        incoming = incoming,
        mode = OnlineMode.valueOf(mode.name),
        daysPerMove = daysPerMove,
        expiresAt = expiresAt,
    )
}

internal fun GameView.toDomain(me: String): OnlineGame {
    val mine = if (white.profileId == me) PlayerColor.WHITE else PlayerColor.BLACK
    val opponent = if (mine == PlayerColor.WHITE) black else white
    val clock = if (whiteClockMs != null && blackClockMs != null) {
        LiveClock(whiteClockMs ?: 0, blackClockMs ?: 0, clockStartedAt, serverNow ?: updatedAt)
    } else {
        null
    }
    return OnlineGame(
        id = id,
        opponent = opponent.mate(sibling = false),
        myColor = OnlineColor.valueOf(mine.name),
        mode = OnlineMode.valueOf(mode.name),
        daysPerMove = daysPerMove,
        finished = status == GameStatus.FINISHED,
        result = result,
        reason = reason,
        fen = fen,
        yourTurn = yourTurn,
        drawOfferedByOpponent = drawOfferedBy != null && drawOfferedBy != mine,
        drawOfferedByMe = drawOfferedBy == mine,
        moveDeadline = moveDeadline,
        clock = clock,
        updatedAt = updatedAt,
        moves = moves.map { OnlineMove(it.ply, it.uci, it.san) },
    )
}
