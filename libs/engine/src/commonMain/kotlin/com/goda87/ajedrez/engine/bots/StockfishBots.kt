package com.goda87.ajedrez.engine.bots

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.engine.ChessEngine
import com.goda87.ajedrez.engine.EngineScore
import com.goda87.ajedrez.engine.SearchLimits
import kotlin.math.exp
import kotlin.random.Random

internal class StockfishEloBot(
    private val engine: ChessEngine,
    private val strategy: BotStrategy.StockfishElo,
) : ChessBot {
    override suspend fun chooseMove(game: Game): Move =
        engine.bestMove(game, SearchLimits(moveTimeMillis = strategy.moveTimeMillis), strategy.elo)
}

internal class SampledStockfishBot(
    private val engine: ChessEngine,
    private val strategy: BotStrategy.SampledStockfish,
    private val random: Random,
) : ChessBot {
    override suspend fun chooseMove(game: Game): Move {
        val position = game.position
        // No random slips in the opening: a club player does not open with a4 or Nh3, they blunder later.
        val canBlunder = game.moves.size >= OPENING_PLIES
        if (canBlunder && random.nextDouble() < strategy.blunderChance) return position.legalMoves.random(random)
        val lines = engine.analyse(position, SearchLimits(depth = strategy.depth), strategy.lines)
        if (lines.isEmpty()) return position.legalMoves.random(random)
        val scored = lines.map { it.firstMove to it.score.toCentipawns() }
        return Softmax.pick(scored, strategy.temperatureCentipawns, random)
    }

    private companion object {
        const val OPENING_PLIES = 10
    }
}

internal object Softmax {
    /** Where mate scores sit on the centipawn scale, above any real evaluation. */
    const val MATE_CENTIPAWNS: Int = 10_000

    /** Picks a move with probability ∝ exp((score − best) / temperature). */
    fun <T> pick(scored: List<Pair<T, Int>>, temperature: Double, random: Random): T {
        val best = scored.maxOf { it.second }
        val weights = scored.map { (_, score) -> exp((score - best) / temperature) }
        var ticket = random.nextDouble() * weights.sum()
        for ((index, weight) in weights.withIndex()) {
            ticket -= weight
            if (ticket < 0) return scored[index].first
        }
        return scored.last().first
    }
}

internal fun EngineScore.toCentipawns(): Int = when (this) {
    is EngineScore.Centipawns -> value

    // A shorter mate is better; being mated later is better than sooner.
    is EngineScore.Mate -> if (moves > 0) Softmax.MATE_CENTIPAWNS - moves else -Softmax.MATE_CENTIPAWNS - moves
}
