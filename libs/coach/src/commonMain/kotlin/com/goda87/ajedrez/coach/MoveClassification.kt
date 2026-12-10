package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Move
import kotlin.math.exp

/** How good a move was, from the mover's point of view (plan 3.1). Ordered from best to worst. */
public enum class MoveClass {
    /** The best move, and a sacrifice the engine approves of, that does not leave the mover worse. */
    BRILLIANT,

    /** The engine's first choice. */
    BEST,
    EXCELLENT,
    GOOD,
    INACCURACY,
    MISTAKE,
    BLUNDER,

    /**
     * There was a decisive win (a mate, or [CoachThresholds.decisiveCentipawns]) and the move let it go, at the cost of
     * at least a mistake, while still not worse. Letting it go into a lost position is graded by the loss instead.
     */
    MISSED_WIN,
}

/**
 * Where each class starts, as a drop in winning chances in percentage points (0–100). One place to tune them with
 * the children's real games.
 */
public data class CoachThresholds(
    val excellent: Double = 2.0,
    val good: Double = 5.0,
    val inaccuracy: Double = 10.0,
    val mistake: Double = 20.0,
    /** A win is "decisive" from this many centipawns up (or any mate). */
    val decisiveCentipawns: Int = 300,
    /** A sacrifice gives up at least this much material, in pawns, after the opponent's best reply. */
    val sacrificePawns: Int = 2,
    /** Above these winning chances nothing is brilliant any more: everything wins. */
    val brilliantMaxWinBefore: Double = 90.0,
)

/** The coach's verdict on one move. Winning chances are the mover's, 0–100. */
public data class MoveVerdict(
    val move: Move,
    val classification: MoveClass,
    /** The engine's preferred move in the position before; `null` if it was not analysed. */
    val bestMove: Move?,
    val winBefore: Double,
    val winAfter: Double,
) {
    /** Drop in winning chances: what the move cost. Never negative. */
    val loss: Double get() = (winBefore - winAfter).coerceAtLeast(0.0)

    /** Per-move accuracy, 0–100, with the formula Lichess uses for its accuracy figure. */
    val accuracy: Double get() = Accuracy.of(loss)
}

/** Lichess's `AccuracyPercent`: maps a drop in winning chances to an accuracy. */
public object Accuracy {
    private const val SCALE = 103.1668
    private const val DECAY = -0.04354
    private const val OFFSET = 3.1669
    private const val MAX = 100.0

    public fun of(loss: Double): Double = (SCALE * exp(DECAY * loss) - OFFSET).coerceIn(0.0, MAX)
}
