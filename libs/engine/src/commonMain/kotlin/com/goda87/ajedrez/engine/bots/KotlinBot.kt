package com.goda87.ajedrez.engine.bots

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import kotlin.random.Random

internal class KotlinBot(
    private val strategy: BotStrategy.Kotlin,
    private val random: Random,
) : ChessBot {
    override suspend fun chooseMove(game: Game): Move {
        val position = game.position
        val moves = position.legalMoves
        require(moves.isNotEmpty()) { "No legal move in ${position.fen}" }
        if (strategy.depth == 0 || random.nextDouble() < strategy.blunderChance) return naive(position)
        val scores = Search(strategy.depth, strategy.quiescence).scoreMoves(position)
        val noise = strategy.noiseCentipawns
        return scores.maxBy { (_, score) -> score + if (noise > 0) random.nextInt(-noise, noise + 1) else 0 }.key
    }

    /** What someone who just learned the moves does: anything, with a soft spot for captures and checks. */
    private fun naive(position: Position): Move {
        val weighted = position.legalMoves.map { move ->
            var weight = 1
            if (position.isCapture(move)) weight += CAPTURE_WEIGHT
            if (position.play(move).isCheck) weight += CHECK_WEIGHT
            move to weight
        }
        var ticket = random.nextInt(weighted.sumOf { it.second })
        for ((move, weight) in weighted) {
            ticket -= weight
            if (ticket < 0) return move
        }
        return weighted.last().first
    }

    private companion object {
        const val CAPTURE_WEIGHT = 2
        const val CHECK_WEIGHT = 1
    }
}
