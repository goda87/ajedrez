package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.InvalidFenException
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Piece
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import dev.zacsweers.metro.Inject

/** The coach's opinion on a move: how good it was and why. [motifs] come first-to-explain first. */
public data class CoachReview(val verdict: MoveVerdict, val motifs: List<Motif>)

/** One of [side]'s pieces the opponent could win if it were their move: [attacker] takes the [piece] on [square]. */
public data class Threat(val attacker: Square, val square: Square, val piece: Piece)

/** What the in-game coach needs, in one place: review a move, suggest one, point at threats. */
@Inject
public class Coach(
    private val analyzer: GameAnalyzer,
    private val evaluator: PositionEvaluator,
) {
    public suspend fun review(
        before: Position,
        move: Move,
        previousOwnMove: Move? = null,
        settings: AnalysisSettings = AnalysisSettings(),
    ): CoachReview {
        val verdict = analyzer.classify(before, move, settings)
        val motifs = Motifs.detect(MoveContext(before, move, previousOwnMove, verdict.bestMove))
        return CoachReview(verdict, motifs)
    }

    /** The engine's move for the side to move, or `null` when the game is over. */
    public suspend fun bestMove(position: Position, settings: AnalysisSettings = AnalysisSettings()): Move? =
        evaluator.evaluate(position, settings).lines.firstOrNull()?.firstMove

    public fun threatsAgainst(position: Position, side: Side): List<Threat> = Threats.against(position, side)
}

/** Engine-free: what the opponent of [side] could win "if it were their move" (a null move). */
public object Threats {
    private const val FEN_FIELDS = 6
    private const val SIDE_FIELD = 1
    private const val EN_PASSANT_FIELD = 3

    public fun against(position: Position, side: Side): List<Threat> {
        val opponentToMove = if (position.sideToMove == side) passTurn(position) else position
        opponentToMove ?: return emptyList()
        return opponentToMove.pieces
            .filter { (_, piece) -> piece.side == side }
            .mapNotNull { (square, piece) ->
                opponentToMove.capturableForProfit(square)?.let { capture -> Threat(capture.from, square, piece) }
            }
    }

    /** The same position with the other side to move; `null` if impossible (the side to move is in check). */
    private fun passTurn(position: Position): Position? {
        if (position.isCheck) return null
        val fields = position.fen.split(' ').toMutableList()
        if (fields.size != FEN_FIELDS) return null
        fields[SIDE_FIELD] = if (position.sideToMove == Side.WHITE) "b" else "w"
        fields[EN_PASSANT_FIELD] = "-"
        return try {
            Position.fromFen(fields.joinToString(" "))
        } catch (_: InvalidFenException) {
            null
        }
    }
}
