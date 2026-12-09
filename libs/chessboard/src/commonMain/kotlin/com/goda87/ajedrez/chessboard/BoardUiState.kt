package com.goda87.ajedrez.chessboard

import androidx.compose.runtime.Immutable
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square

/**
 * Everything [ChessBoard] draws. The board owns no game state: it reports moves through `onMove` and the caller
 * decides what the next state is. Only ephemeral UI (selection, drag, promotion picker) lives inside the board.
 */
@Immutable
public data class BoardUiState(
    val position: Position,
    /** Side shown at the bottom. */
    val orientation: Side = Side.WHITE,
    /**
     * Sides the user may move, each only on its turn: both for pass-and-play, the human's side against a bot,
     * empty for a read-only board.
     */
    val movableSides: Set<Side> = Side.entries.toSet(),
    val lastMove: Move? = null,
    val arrows: List<BoardArrow> = emptyList(),
    val highlights: Map<Square, SquareHighlight> = emptyMap(),
    /** Show dots on the destinations of the selected piece. */
    val showLegalMoves: Boolean = true,
)

/** An arrow drawn from the centre of [from] to the centre of [to] (hints, threats, best moves). */
@Immutable
public data class BoardArrow(val from: Square, val to: Square, val kind: ArrowKind = ArrowKind.HINT)

public enum class ArrowKind { HINT, THREAT, BEST }

/** Extra square tints used by the coach and puzzles. */
public enum class SquareHighlight { HINT, GOOD, MISTAKE }
