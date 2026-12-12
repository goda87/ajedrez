package com.goda87.ajedrez.online.domain

import kotlinx.coroutines.flow.Flow

/** The active player's online self: who plays online on this device right now, if anyone. */
public data class OnlineIdentity(val profileId: String, val nickname: String, val avatarId: String)

/** Someone the active player may play: a sibling or a clubmate. Nickname and picture, nothing else. */
public data class OnlineMate(val id: String, val nickname: String, val avatarId: String, val sibling: Boolean)

public enum class OnlineMode { TURN, LIVE }

public enum class OnlineColor { WHITE, BLACK }

public data class OnlineChallenge(
    val id: String,
    /** The other child: who sent it ([incoming]) or who it was sent to. */
    val mate: OnlineMate,
    val incoming: Boolean,
    val mode: OnlineMode,
    val daysPerMove: Int?,
    val expiresAt: Long,
)

/** A played move: its number from 0, and its notation for the move list. */
public data class OnlineMove(val ply: Int, val uci: String, val san: String)

/** An online game from the active player's side. */
public data class OnlineGame(
    val id: String,
    val opponent: OnlineMate,
    val myColor: OnlineColor,
    val mode: OnlineMode,
    val daysPerMove: Int?,
    val finished: Boolean,
    /** PGN token (`1-0`, `0-1`, `1/2-1/2`) and why, once finished. */
    val result: String?,
    val reason: String?,
    val fen: String,
    val yourTurn: Boolean,
    val drawOfferedByOpponent: Boolean,
    val drawOfferedByMe: Boolean,
    /** Turn-based with a limit: when the side to move loses on time. */
    val moveDeadline: Long?,
    val clock: LiveClock?,
    val updatedAt: Long,
    /** Empty in lists. */
    val moves: List<OnlineMove> = emptyList(),
)

/** A live game's clocks as the server sent them: [startedAt] is when the side to move's clock started running. */
public data class LiveClock(val whiteMs: Long, val blackMs: Long, val startedAt: Long?, val serverNow: Long)

/** Something happened that the screens should show. */
public sealed interface OnlineUpdate {
    /** (Re)connected, or a challenge changed: reload what is shown. */
    public data object Reload : OnlineUpdate

    /** A game moved on, ended, or a draw was offered or declined: reload that game. */
    public data class GameChanged(val gameId: String) : OnlineUpdate

    /** The opponent sent a predefined reaction (`Reactions`). */
    public data class Reaction(val gameId: String, val reactionId: String) : OnlineUpdate

    /** The player's session is gone: they are no longer online on this device. */
    public data object SessionEnded : OnlineUpdate
}

/** Why an online action failed, for the screen to say it in its own words. */
public enum class OnlineProblem {
    /** The active player has no online session on this device. */
    NOT_ONLINE,
    OFFLINE,
    SESSION_ENDED,
    CHALLENGE_EXISTS,
    TOO_MANY_CHALLENGES,
    ILLEGAL_MOVE,
    NOT_YOUR_TURN,
    GAME_OVER,
    TOO_MANY_REQUESTS,

    /** Not there any more (expired, cancelled, out of the club) — or never was. */
    GONE,
    UNAVAILABLE,
}

public class OnlineException(public val problem: OnlineProblem, cause: Throwable? = null) : Exception(
    problem.name,
    cause,
)

/** The closed list of reactions (docs/SAFETY_PRIVACY.md: no free text), as the server knows them. */
public object Reactions {
    public val ALL: List<String> = listOf("hello", "good_move", "wow", "oops", "thinking", "good_game")
}

/** The closed list of report reasons, as the server knows them. */
public enum class ReportReason(public val id: String) {
    NICKNAME("nickname"),
    BEHAVIOUR("behaviour"),
    CHEATING("cheating"),
    OTHER("other"),
}

/** The active player's circle: who they can play, and challenges. Fails with [OnlineException]. */
public interface OnlineCircleRepository {
    /** `null` while the active player is not online on this device. */
    public val identity: Flow<OnlineIdentity?>

    public suspend fun mates(): List<OnlineMate>

    public suspend fun challenges(): List<OnlineChallenge>

    public suspend fun challenge(mateId: String, mode: OnlineMode, daysPerMove: Int?)

    /** Starts the game; returns its id. */
    public suspend fun accept(challengeId: String): String

    public suspend fun decline(challengeId: String)

    public suspend fun cancel(challengeId: String)

    /** Silent: the other child is not told. */
    public suspend fun block(mateId: String)

    public suspend fun report(mateId: String, reason: ReportReason, gameId: String?)
}

/** The active player's online games. Fails with [OnlineException]. */
public interface OnlineGamesRepository {
    public suspend fun games(finished: Boolean = false): List<OnlineGame>

    public suspend fun game(gameId: String): OnlineGame

    /** Idempotent per [ply]: a retry after a lost answer is safe. */
    public suspend fun move(gameId: String, ply: Int, uci: String): OnlineGame

    public suspend fun resign(gameId: String): OnlineGame

    /** Offers a draw, or accepts the opponent's offer. */
    public suspend fun offerDraw(gameId: String): OnlineGame

    public suspend fun declineDraw(gameId: String): OnlineGame

    public suspend fun react(gameId: String, reactionId: String)

    /** The active player's live updates, reconnecting by itself; ends when they stop being online. */
    public fun updates(): Flow<OnlineUpdate>
}
