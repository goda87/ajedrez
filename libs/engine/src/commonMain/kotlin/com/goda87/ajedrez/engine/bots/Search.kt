package com.goda87.ajedrez.engine.bots

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Tiny negamax with alpha-beta and an optional capture-only quiescence, on the immutable [Position]. Slow per node,
 * but the Kotlin bots search at most two plies plus captures, a few thousand nodes.
 */
internal class Search(private val depth: Int, private val quiescence: Boolean) {
    /** Score of every legal move, from the mover's point of view, in centipawns. */
    suspend fun scoreMoves(position: Position): Map<Move, Int> = position.legalMoves.associateWith { move ->
        currentCoroutineContext().ensureActive()
        -negamax(position.play(move), depth - 1, -INFINITY, INFINITY, ply = 1)
    }

    private fun negamax(position: Position, depth: Int, alphaIn: Int, beta: Int, ply: Int): Int {
        val terminal = terminalScore(position, ply)
        if (terminal != null || depth <= 0) return terminal ?: leaf(position, alphaIn, beta)
        var alpha = alphaIn
        for (move in ordered(position, position.legalMoves)) {
            val score = -negamax(position.play(move), depth - 1, -beta, -alpha, ply + 1)
            if (score >= beta) return score
            if (score > alpha) alpha = score
        }
        return alpha
    }

    /** Mate (sooner is better), stalemate and dead draws; `null` while the game goes on. */
    private fun terminalScore(position: Position, ply: Int): Int? = when {
        position.legalMoves.isEmpty() -> if (position.isCheck) -Evaluation.MATE + ply else 0
        position.isInsufficientMaterial || position.halfmoveClock >= FIFTY_MOVES -> 0
        else -> null
    }

    private fun leaf(position: Position, alpha: Int, beta: Int): Int =
        if (quiescence) quiesce(position, alpha, beta, QUIESCENCE_PLIES) else Evaluation.evaluate(position)

    private fun quiesce(position: Position, alphaIn: Int, beta: Int, pliesLeft: Int): Int {
        val standPat = Evaluation.evaluate(position)
        if (standPat >= beta || pliesLeft == 0) return standPat
        var alpha = maxOf(alphaIn, standPat)
        val captures = position.legalMoves.filter(position::isCapture)
        for (move in ordered(position, captures)) {
            val score = -quiesce(position.play(move), -beta, -alpha, pliesLeft - 1)
            if (score >= beta) return score
            if (score > alpha) alpha = score
        }
        return alpha
    }

    /** Most valuable victim first: cuts the tree a lot for almost no code. */
    private fun ordered(position: Position, moves: List<Move>): List<Move> = moves.sortedByDescending { move ->
        position[move.to]?.let { Evaluation.material(it.type) } ?: if (move.promotion != null) PROMOTION_BONUS else 0
    }

    private companion object {
        const val INFINITY = 1_000_000
        const val FIFTY_MOVES = 100
        const val QUIESCENCE_PLIES = 4
        const val PROMOTION_BONUS = 800
    }
}
