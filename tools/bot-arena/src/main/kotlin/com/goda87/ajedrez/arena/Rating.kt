package com.goda87.ajedrez.arena

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * A simplified BayesElo: the Bradley–Terry model fitted by maximum likelihood with Hunter's MM iterations, draws
 * counted as half a win for each side, and [priorDraws] virtual draws against every opponent so a 100 % score
 * stays finite. Colour is ignored: the bots are far too weak for White's edge to matter next to the gaps we
 * measure. Ratings are shifted so [anchor] is [anchorElo].
 */
internal fun fitElo(
    games: List<GameRecord>,
    anchor: String,
    anchorElo: Double,
    priorDraws: Double = 1.0,
): Map<String, Double> {
    val players = games.flatMap { listOf(it.white, it.black) }.distinct()
    if (players.isEmpty()) return emptyMap()
    // Points scored and games played, per ordered pair.
    val points = mutableMapOf<Pair<String, String>, Double>()
    val played = mutableMapOf<Pair<String, String>, Double>()
    for (game in games) {
        points.merge(game.white to game.black, game.whiteScore, Double::plus)
        points.merge(game.black to game.white, 1 - game.whiteScore, Double::plus)
        played.merge(game.white to game.black, 1.0, Double::plus)
        played.merge(game.black to game.white, 1.0, Double::plus)
    }
    for (pair in played.keys.toList()) {
        points.merge(pair, priorDraws / 2, Double::plus)
        played.merge(pair, priorDraws, Double::plus)
    }
    val wins = players.associateWith { p -> points.filterKeys { it.first == p }.values.sum() }
    var strength = players.associateWith { 1.0 }
    repeat(EloMath.ITERATIONS) {
        val next = players.associateWith { p ->
            val denominator = played.filterKeys { it.first == p }
                .entries.sumOf { (pair, n) -> n / (strength.getValue(p) + strength.getValue(pair.second)) }
            wins.getValue(p) / denominator
        }
        // Keep the scale bounded; only ratios matter.
        val mean = next.values.sum() / next.size
        strength = next.mapValues { it.value / mean }
    }
    val anchorStrength = strength[anchor] ?: strength.values.first()
    val offset = if (anchor in strength) anchorElo else 0.0
    return strength.mapValues { EloMath.ELO_SCALE * log10(it.value / anchorStrength) + offset }
}

/** [first]'s results against [second], from [first]'s side. */
internal data class HeadToHead(val first: String, val second: String, val points: Double, val games: Int) {
    val score: Double get() = if (games == 0) 0.0 else points / games

    /** One standard error of [score], so a reader can tell 66 % of 10 games from 66 % of 200. */
    val standardError: Double get() = if (games == 0) 0.0 else sqrt(score * (1 - score) / games)

    /** The Elo difference this score implies; clamped, since 100 % implies infinity. */
    val eloDifference: Double
        get() {
            val s = score.coerceIn(EloMath.MIN_SCORE, 1 - EloMath.MIN_SCORE)
            return -EloMath.ELO_SCALE * log10(1 / s - 1)
        }
}

internal fun headToHead(games: List<GameRecord>, first: String, second: String): HeadToHead {
    var points = 0.0
    var count = 0
    for (game in games) {
        when {
            game.white == first && game.black == second -> points += game.whiteScore
            game.white == second && game.black == first -> points += 1 - game.whiteScore
            else -> continue
        }
        count++
    }
    return HeadToHead(first, second, points, count)
}

private object EloMath {
    const val ITERATIONS = 2_000
    const val ELO_SCALE = 400.0
    const val MIN_SCORE = 0.01
}
