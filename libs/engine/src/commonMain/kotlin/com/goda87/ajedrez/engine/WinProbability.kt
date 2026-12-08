package com.goda87.ajedrez.engine

import kotlin.math.exp

/**
 * Chance of winning (0–100) for the side the score belongs to, with the curve Lichess fitted on real games
 * (`lila/modules/analyse/src/main/WinPercent.scala`). The coach measures mistakes as drops in this value.
 */
public object WinProbability {
    private const val SLOPE = -0.00368208
    private const val MAX_CENTIPAWNS = 1000
    private const val HALF = 50.0
    private const val CERTAIN = 100.0

    public fun of(score: EngineScore): Double = when (score) {
        is EngineScore.Centipawns -> ofCentipawns(score.value)
        is EngineScore.Mate -> if (score.moves > 0) CERTAIN else 0.0
    }

    public fun ofCentipawns(centipawns: Int): Double {
        val cp = centipawns.coerceIn(-MAX_CENTIPAWNS, MAX_CENTIPAWNS)
        return HALF + HALF * (2 / (1 + exp(SLOPE * cp)) - 1)
    }
}
