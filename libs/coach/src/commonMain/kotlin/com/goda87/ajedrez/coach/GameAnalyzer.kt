package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.engine.ChessEngine
import com.goda87.ajedrez.engine.SearchLimits
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How deep and wide the coach looks. A fixed depth, so a verdict does not depend on the device's speed. */
public data class AnalysisSettings(
    val depth: Int = 12,
    /** Lines per position: the best one decides the verdict, the others feed hints and explanations. */
    val lines: Int = 3,
    val thresholds: CoachThresholds = CoachThresholds(),
)

/** Every move of a game with its verdict. [initialSide] made the first move. */
public data class GameAnalysis(val initialSide: Side, val verdicts: List<MoveVerdict>) {
    public fun moverOf(index: Int): Side = if (index % 2 == 0) initialSide else initialSide.opposite

    public fun verdictsOf(side: Side): List<MoveVerdict> = verdicts.filterIndexed { i, _ -> moverOf(i) == side }

    /** Mean of the side's per-move accuracies; `null` if it made no move. */
    public fun accuracyOf(
        side: Side,
    ): Double? = verdictsOf(side).map { it.accuracy }.takeIf { it.isNotEmpty() }?.average()
}

/**
 * The engine's view of positions, remembered by FEN: a game review and the in-game coach ask about the same
 * positions again and again. One per app, like the engine itself.
 */
@Inject
@SingleIn(AppScope::class)
public class PositionEvaluator(private val engine: ChessEngine) {
    private val mutex = Mutex()
    private val cache = LinkedHashMap<String, PositionEval>()

    public suspend fun evaluate(position: Position, settings: AnalysisSettings = AnalysisSettings()): PositionEval {
        val key = "${settings.depth}/${settings.lines}/${position.fen}"
        mutex.withLock { cache[key] }?.let { return it }
        val lines = if (position.legalMoves.isEmpty()) {
            emptyList()
        } else {
            engine.analyse(position, SearchLimits(depth = settings.depth), settings.lines)
        }
        val eval = PositionEval(position, lines)
        // No line for a position with moves means the engine had nothing to say this time (stopped, restarted):
        // remembering that would keep the coach quiet about this position for the rest of the session.
        if (lines.isEmpty() && position.legalMoves.isNotEmpty()) return eval
        mutex.withLock {
            cache[key] = eval
            // Insertion order: drop the oldest entries.
            while (cache.size > MAX_CACHED) cache.remove(cache.keys.first())
        }
        return eval
    }

    private companion object {
        const val MAX_CACHED = 512
    }
}

/** Classifies moves with the engine: one at a time during a game, or a whole game for the review. */
@Inject
public class GameAnalyzer(private val evaluator: PositionEvaluator) {
    public suspend fun classify(
        position: Position,
        move: Move,
        settings: AnalysisSettings = AnalysisSettings(),
    ): MoveVerdict {
        val before = evaluator.evaluate(position, settings)
        val after = evaluator.evaluate(position.play(move), settings)
        return MoveClassifier.classify(before, move, after, settings.thresholds)
    }

    /**
     * Every move of [game]. Each position is evaluated once (the position after a move is the one before the next),
     * so a game of N moves costs N + 1 searches. [onProgress] receives the positions done and the total.
     */
    public suspend fun analyse(
        game: Game,
        settings: AnalysisSettings = AnalysisSettings(),
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): GameAnalysis {
        val total = game.positions.size
        val evals = game.positions.mapIndexed { i, position ->
            evaluator.evaluate(position, settings).also { onProgress(i + 1, total) }
        }
        val verdicts = game.moves.mapIndexed { i, move ->
            MoveClassifier.classify(evals[i], move, evals[i + 1], settings.thresholds)
        }
        return GameAnalysis(game.initialPosition.sideToMove, verdicts)
    }
}
