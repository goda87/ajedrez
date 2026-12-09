package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.BoardUiState
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.orientation

/** The play screen always has a game (a fresh one at worst), so there is no loading or error state. */
internal data class PlayUiState(
    val board: BoardUiState,
    /** Move list already numbered: `1. e4 e5 2. Nf3`. */
    val moves: List<MoveUi>,
    val status: GameStatusUi,
    val canUndo: Boolean,
    val rotateBoard: Boolean,
)

internal data class MoveUi(val number: String?, val san: String, val isLast: Boolean)

internal sealed interface GameStatusUi {
    data class Turn(val side: Side, val inCheck: Boolean) : GameStatusUi

    data class Finished(val result: GameResult) : GameStatusUi
}

internal fun LocalGame.toUiState(): PlayUiState {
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
    return PlayUiState(
        board = BoardUiState(
            position = position,
            orientation = orientation,
            movableSides = if (game.isOver) emptySet() else Side.entries.toSet(),
            lastMove = game.lastMove,
        ),
        moves = moves,
        status = game.result?.let(GameStatusUi::Finished) ?: GameStatusUi.Turn(position.sideToMove, position.isCheck),
        canUndo = game.moves.isNotEmpty() || game.isOver,
        rotateBoard = rotateBoard,
    )
}
