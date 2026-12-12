package com.goda87.ajedrez.server

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Challenges, games, blocks, reactions and events (plan 5.3). They move to libs/api-contract with the client
// (plan 5.4).

/** Turn-based by default: children play a move now and then. Live: both are watching (no clock yet). */
enum class GameMode { TURN, LIVE }

enum class PlayerColor { WHITE, BLACK }

enum class ColorChoice { WHITE, BLACK, RANDOM }

enum class GameStatus { ACTIVE, FINISHED }

@Serializable
data class ChallengeRequest(
    val toProfileId: String,
    val mode: GameMode = GameMode.TURN,
    val color: ColorChoice = ColorChoice.RANDOM,
    /** Turn-based only: days each side has per move (1–7); none means no limit. */
    val daysPerMove: Int? = null,
)

@Serializable
data class ChallengeView(
    val id: String,
    val from: ProfileCard,
    val to: ProfileCard,
    val mode: GameMode,
    val color: ColorChoice,
    val daysPerMove: Int?,
    val createdAt: Long,
    val expiresAt: Long,
)

@Serializable
data class PlayedMove(val ply: Int, val uci: String, val san: String)

@Serializable
data class GameView(
    val id: String,
    val white: ProfileCard,
    val black: ProfileCard,
    val mode: GameMode,
    val daysPerMove: Int?,
    val status: GameStatus,
    /** PGN token (`1-0`, `0-1`, `1/2-1/2`) once finished, and why ([GameReasons]). */
    val result: String?,
    val reason: String?,
    val fen: String,
    val turn: PlayerColor,
    val yourColor: PlayerColor,
    val drawOfferedBy: PlayerColor?,
    /** When the side to move loses on time, in turn-based games with a limit. */
    val moveDeadline: Long?,
    /**
     * Live games: each side's time left when the current turn started at [clockStartedAt]. The side to move's clock
     * runs from then; [serverNow] lets the app correct its own clock's drift.
     */
    val whiteClockMs: Long? = null,
    val blackClockMs: Long? = null,
    val clockStartedAt: Long? = null,
    val serverNow: Long? = null,
    val updatedAt: Long,
    /** "Te toca": active and the caller's move. */
    val yourTurn: Boolean,
    /** Empty in lists; the whole game in `GET /v1/games/{id}` and after an action. */
    val moves: List<PlayedMove> = emptyList(),
)

@Serializable
data class MoveRequest(val ply: Int, val uci: String)

@Serializable
data class ReactionRequest(val reactionId: String)

@Serializable
data class BlockRequest(val profileId: String)

@Serializable
data class EventTicket(val ticket: String, val expiresAt: Long)

/** What the event stream sends (`WS /v1/events`), as JSON with a `type`. */
@Serializable
sealed interface ServerEvent {
    /** Subscribed: anything that happened before this is in the REST state, so the app reloads it now. */
    @Serializable
    @SerialName("ready")
    data object Ready : ServerEvent

    @Serializable
    @SerialName("challenge_received")
    data class ChallengeReceived(val challenge: ChallengeView) : ServerEvent

    @Serializable
    @SerialName("challenge_accepted")
    data class ChallengeAccepted(val challengeId: String, val gameId: String) : ServerEvent

    @Serializable
    @SerialName("challenge_declined")
    data class ChallengeDeclined(val challengeId: String) : ServerEvent

    @Serializable
    @SerialName("challenge_cancelled")
    data class ChallengeCancelled(val challengeId: String) : ServerEvent

    @Serializable
    @SerialName("move_played")
    data class MovePlayed(
        val gameId: String,
        val move: PlayedMove,
        val fen: String,
        /** Live games: both clocks once the move's increment is added; the opponent's runs from now on. */
        val whiteClockMs: Long? = null,
        val blackClockMs: Long? = null,
    ) : ServerEvent

    @Serializable
    @SerialName("draw_offered")
    data class DrawOffered(val gameId: String, val by: PlayerColor) : ServerEvent

    @Serializable
    @SerialName("draw_declined")
    data class DrawDeclined(val gameId: String) : ServerEvent

    @Serializable
    @SerialName("game_finished")
    data class GameFinished(val gameId: String, val result: String, val reason: String) : ServerEvent

    /** A live game went on turn-based because a player was away too long. */
    @Serializable
    @SerialName("game_mode_changed")
    data class GameModeChanged(val gameId: String, val mode: GameMode) : ServerEvent

    @Serializable
    @SerialName("reaction")
    data class Reaction(val gameId: String, val from: PlayerColor, val reactionId: String) : ServerEvent
}
