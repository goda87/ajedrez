package com.goda87.ajedrez.puzzles.domain

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * The child's puzzle rating, Glicko-2 without the volatility update (plan 4): a rating and how sure we are of it.
 * Starts low and unsure, so the first puzzles find the child's level quickly.
 */
public data class PuzzleRating(val rating: Double = START, val deviation: Double = START_DEVIATION) {
    /** After a puzzle of [puzzleRating]: up if [solved], down if not, by less as the deviation shrinks. */
    public fun after(puzzleRating: Int, solved: Boolean): PuzzleRating {
        val mu = (rating - CENTRE) / SCALE
        val phi = deviation / SCALE
        val muPuzzle = (puzzleRating - CENTRE) / SCALE
        val phiPuzzle = PUZZLE_DEVIATION / SCALE
        val g = 1 / sqrt(1 + THREE * phiPuzzle * phiPuzzle / (PI * PI))
        val expected = 1 / (1 + exp(-g * (mu - muPuzzle)))
        val variance = 1 / (g * g * expected * (1 - expected))
        val phiStar = sqrt(phi * phi + VOLATILITY * VOLATILITY)
        val newPhi = 1 / sqrt(1 / (phiStar * phiStar) + 1 / variance)
        val newMu = mu + newPhi * newPhi * g * ((if (solved) 1.0 else 0.0) - expected)
        return PuzzleRating(
            rating = (newMu * SCALE + CENTRE).coerceIn(MIN_RATING, MAX_RATING),
            deviation = (newPhi * SCALE).coerceIn(MIN_DEVIATION, START_DEVIATION),
        )
    }

    public companion object {
        /** Children start well below Lichess's 1500: the pack goes from 400 to 1600. */
        public const val START: Double = 600.0
        public const val START_DEVIATION: Double = 350.0

        /** Never fully sure: a child improves fast. */
        public const val MIN_DEVIATION: Double = 60.0
        private const val PUZZLE_DEVIATION = 75.0
        private const val VOLATILITY = 0.06

        /** Glicko's g(φ) = 1 / √(1 + 3φ² / π²). */
        private const val THREE = 3.0
        private const val CENTRE = 1500.0
        private const val SCALE = 173.7178
        private const val MIN_RATING = 100.0
        private const val MAX_RATING = 3000.0
    }
}
