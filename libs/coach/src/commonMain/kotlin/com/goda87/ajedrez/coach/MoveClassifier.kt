package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import com.goda87.ajedrez.engine.EngineLine
import com.goda87.ajedrez.engine.EngineScore
import com.goda87.ajedrez.engine.WinProbability

/**
 * What the engine said about one position: its best lines (best first), or nothing when the game is over there.
 * Scores are from the side to move's point of view.
 */
public data class PositionEval(val position: Position, val lines: List<EngineLine>) {
    /** Winning chances (0–100) of the side to move. Mate and stalemate are scored without the engine. */
    val winForSideToMove: Double
        get() = when {
            position.isCheckmate -> 0.0
            lines.isEmpty() -> DRAW
            else -> WinProbability.of(lines.first().score)
        }

    /** Whether the side to move has a decisive advantage. */
    internal fun isDecisiveForSideToMove(thresholds: CoachThresholds): Boolean {
        val score = lines.firstOrNull()?.score ?: return false
        return when (score) {
            is EngineScore.Mate -> score.moves > 0
            is EngineScore.Centipawns -> score.value >= thresholds.decisiveCentipawns
        }
    }

    /** Whether the side to move is decisively lost (or already mated). */
    internal fun isLostForSideToMove(thresholds: CoachThresholds): Boolean {
        if (position.isCheckmate) return true
        val score = lines.firstOrNull()?.score ?: return false
        return when (score) {
            is EngineScore.Mate -> score.moves < 0
            is EngineScore.Centipawns -> score.value <= -thresholds.decisiveCentipawns
        }
    }

    private companion object {
        const val DRAW = 50.0
    }
}

/** Classifies a move from the evaluations before and after it. Pure: no engine, so it is fully testable. */
public object MoveClassifier {
    public fun classify(
        before: PositionEval,
        move: Move,
        after: PositionEval,
        thresholds: CoachThresholds = CoachThresholds(),
    ): MoveVerdict {
        val winBefore = before.winForSideToMove
        val winAfter = CERTAIN - after.winForSideToMove
        val bestMove = before.lines.firstOrNull()?.firstMove
        val verdict = MoveVerdict(move, MoveClass.BEST, bestMove, winBefore, winAfter)
        val isBest = move == bestMove
        val missedWin = !isBest &&
            before.isDecisiveForSideToMove(thresholds) &&
            !after.isLostForSideToMove(thresholds) &&
            winAfter >= HALF &&
            // Smaller drops keep a clearly better game: an inaccuracy, not a lost win.
            verdict.loss > thresholds.inaccuracy
        val classification = when {
            isBest &&
                winAfter >= HALF &&
                isSacrifice(before.position, move, after, thresholds) &&
                isWorthCelebrating(before, thresholds) -> {
                MoveClass.BRILLIANT
            }

            isBest -> {
                MoveClass.BEST
            }

            missedWin -> {
                MoveClass.MISSED_WIN
            }

            else -> {
                byLoss(verdict.loss, thresholds)
            }
        }
        return verdict.copy(classification = classification)
    }

    /**
     * A sacrifice in a lost position is desperation (excluded by the caller), and one in a position that already wins
     * anyway is no feat, unless it is the only way to mate: then it is
     * exactly what a child should be proud of.
     */
    private fun isWorthCelebrating(before: PositionEval, thresholds: CoachThresholds): Boolean {
        val onlyMate = before.lines.first().score.isMate && before.lines.getOrNull(1)?.score?.isMate != true
        return before.winForSideToMove <= thresholds.brilliantMaxWinBefore || onlyMate
    }

    private val EngineScore.isMate: Boolean get() = this is EngineScore.Mate && moves > 0

    private fun byLoss(loss: Double, thresholds: CoachThresholds): MoveClass = when {
        loss <= thresholds.excellent -> MoveClass.EXCELLENT
        loss <= thresholds.good -> MoveClass.GOOD
        loss <= thresholds.inaccuracy -> MoveClass.INACCURACY
        loss <= thresholds.mistake -> MoveClass.MISTAKE
        else -> MoveClass.BLUNDER
    }

    /**
     * The move gives up material for good: at every step of the engine's line after it (up to [LOOKAHEAD_PLIES]), the
     * mover is still [CoachThresholds.sacrificePawns] down compared with before the move. A plain exchange, or one with
     * an in-between capture, gets the material back within those plies, so it is not a sacrifice.
     */
    private fun isSacrifice(before: Position, move: Move, after: PositionEval, thresholds: CoachThresholds): Boolean {
        val mover = before.sideToMove
        val start = before.materialBalance(mover)
        val line = after.lines.firstOrNull()?.moves.orEmpty()
        var position = before.play(move)
        val balances = mutableListOf<Int>()
        for (reply in line.take(LOOKAHEAD_PLIES)) {
            if (!position.isLegal(reply)) break
            position = position.play(reply)
            balances += position.materialBalance(mover)
        }
        return balances.isNotEmpty() && balances.all { start - it >= thresholds.sacrificePawns }
    }

    private const val CERTAIN = 100.0
    private const val HALF = 50.0

    /** Two moves each: enough to see a recapture, even after an in-between move. */
    private const val LOOKAHEAD_PLIES = 4
}

/** Material of [side] minus the opponent's, in pawns. */
internal fun Position.materialBalance(side: Side): Int = Square.ALL.sumOf { square ->
    val piece = this[square] ?: return@sumOf 0
    if (piece.side == side) piece.type.value else -piece.type.value
}
