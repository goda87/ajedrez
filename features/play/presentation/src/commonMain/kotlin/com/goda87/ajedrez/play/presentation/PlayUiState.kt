package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.BoardUiState
import com.goda87.ajedrez.play.domain.BotInfo
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.contentKey
import com.goda87.ajedrez.play.domain.humanSides
import com.goda87.ajedrez.play.domain.isBotTurn
import com.goda87.ajedrez.play.domain.orientation

/** The play screen always has a game (a fresh one at worst), so there is no loading or error state. */
internal data class PlayUiState(
    val board: BoardUiState,
    /** Move list already numbered: `1. e4 e5 2. Nf3`. */
    val moves: List<MoveUi>,
    val status: GameStatusUi,
    val canUndo: Boolean,
    /** Resigning or agreeing a draw; not while the coach waits for the mover of a warned move. */
    val canEnd: Boolean = true,
    val rotateBoard: Boolean,
    /** Present when playing against a bot. */
    val bot: BotOpponentUi? = null,
    /** Present when playing against a bot with the coach on. */
    val coach: CoachUi? = null,
    /** The finished game's `contentKey`, to open its review; `null` while it is being played. */
    val reviewKey: String? = null,
) {
    val isAgainstBot: Boolean get() = bot != null
}

internal data class MoveUi(val number: String?, val san: String, val isLast: Boolean)

internal sealed interface GameStatusUi {
    /**
     * [isYourTurn]: against a bot, whether the person is to move. Always false in pass and play, where
     * [playerName] names who moves when they have a profile.
     */
    data class Turn(
        val side: Side,
        val inCheck: Boolean,
        val isYourTurn: Boolean = false,
        val playerName: String? = null,
    ) : GameStatusUi

    data class Finished(val result: GameResult) : GameStatusUi
}

internal data class BotOpponentUi(val bot: BotUi, val mood: BotMood)

/** What the bot "says" above the board. */
internal enum class BotMood {
    GREETING,
    THINKING,

    /** The person has put the bot in check; it is thinking how to get out. */
    IN_CHECK,

    /** The person's turn, and nothing special happened. */
    WAITING,

    /** The bot has just given check. */
    GAVE_CHECK,
    WON,
    LOST,
    DRAW,
}

internal fun LocalGame.toUiState(bots: List<BotInfo> = emptyList()): PlayUiState {
    val position = game.position
    val start = game.initialPosition
    val moves = game.sanMoves.mapIndexed { i, san ->
        val whiteMove = (start.sideToMove == Side.WHITE) == (i % 2 == 0)
        val moveNumber = start.fullmoveNumber + (i + if (start.sideToMove == Side.BLACK) 1 else 0) / 2
        val number = when {
            whiteMove -> "$moveNumber."
            i == 0 -> "$moveNumber..."
            else -> null
        }
        MoveUi(number = number, san = san, isLast = i == game.sanMoves.lastIndex)
    }
    val botOpponent = opponent as? Opponent.Bot
    return PlayUiState(
        board = BoardUiState(
            position = position,
            orientation = orientation,
            movableSides = humanSides,
            lastMove = game.lastMove,
        ),
        moves = moves,
        status = game.result?.let(GameStatusUi::Finished) ?: GameStatusUi.Turn(
            side = position.sideToMove,
            inCheck = position.isCheck,
            isYourTurn = botOpponent != null && position.sideToMove == botOpponent.humanSide,
            playerName = if (botOpponent == null) players.of(position.sideToMove) else null,
        ),
        canUndo = (game.moves.isNotEmpty() || game.isOver) && !isBotTurn,
        reviewKey = game.contentKey.takeIf { game.isOver && game.moves.isNotEmpty() },
        rotateBoard = rotateBoard,
        bot = botOpponent?.let { bot ->
            val elo = bots.firstOrNull { it.id == bot.botId }?.approxElo ?: 0
            BotOpponentUi(botUi(bot.botId, elo), moodOf(bot))
        },
    )
}

private fun LocalGame.moodOf(bot: Opponent.Bot): BotMood {
    val result = game.result
    return when {
        result != null -> when (result.winner) {
            bot.botSide -> BotMood.WON
            null -> BotMood.DRAW
            else -> BotMood.LOST
        }

        isBotTurn -> if (game.position.isCheck) BotMood.IN_CHECK else BotMood.THINKING

        game.position.isCheck -> BotMood.GAVE_CHECK

        game.moves.size < 2 -> BotMood.GREETING

        else -> BotMood.WAITING
    }
}
