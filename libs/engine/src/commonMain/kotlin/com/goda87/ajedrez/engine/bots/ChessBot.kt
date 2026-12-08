package com.goda87.ajedrez.engine.bots

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move

/** An opponent: picks a move for the side to move. Cancelling the call abandons the search. */
public fun interface ChessBot {
    public suspend fun chooseMove(game: Game): Move
}

/** How a bot plays. The catalog ([BotCatalog]) maps each character to one of these. */
public sealed interface BotStrategy {
    /**
     * Pure Kotlin, for the lowest levels: searches [depth] plies (0 = no search, a weighted random move), adds up to
     * [noiseCentipawns] of random error to each move's score, and plays a random move with [blunderChance].
     */
    public data class Kotlin(
        val depth: Int,
        val quiescence: Boolean,
        val noiseCentipawns: Int,
        val blunderChance: Double,
    ) : BotStrategy

    /**
     * Stockfish at full strength but shallow, picking among its [lines] best moves with a softmax over the score
     * ([temperatureCentipawns]: higher = more human mistakes), plus a random move with [blunderChance] after the
     * first five moves. Covers the
     * gap below `UCI_Elo`'s minimum (1320).
     */
    public data class SampledStockfish(
        val depth: Int,
        val lines: Int,
        val temperatureCentipawns: Double,
        val blunderChance: Double,
    ) : BotStrategy

    /** Stockfish's own strength limiter. `null` [elo] = full strength. */
    public data class StockfishElo(val elo: Int?, val moveTimeMillis: Long) : BotStrategy
}
