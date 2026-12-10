package com.goda87.ajedrez.puzzlepack

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position

/** One row of the Lichess puzzle CSV, with the columns the pack uses. */
data class LichessPuzzle(
    val id: String,
    val fen: String,
    /** UCI; the first is the opponent's move that sets up the puzzle. */
    val moves: List<String>,
    val rating: Int,
    val ratingDeviation: Int,
    val popularity: Int,
    val plays: Int,
    val themes: Set<String>,
) {
    companion object {
        /** `PuzzleId,FEN,Moves,Rating,RatingDeviation,Popularity,NbPlays,Themes,…`; `null` for the header or junk. */
        fun parse(line: String): LichessPuzzle? {
            val columns = line.split(',')
            if (columns.size < COLUMNS) return null
            // Rating, deviation, popularity and plays, all numbers; the header has words there.
            val numbers = (RATING..PLAYS).map { columns[it].toIntOrNull() ?: return null }
            return LichessPuzzle(
                id = columns[0],
                fen = columns[1],
                moves = columns[2].split(' ').filter { it.isNotBlank() },
                rating = numbers[0],
                ratingDeviation = numbers[1],
                popularity = numbers[2],
                plays = numbers[PLAYS - RATING],
                themes = columns[THEMES].split(' ').filter { it.isNotBlank() }.toSet(),
            )
        }

        private const val COLUMNS = 8
        private const val RATING = 3
        private const val PLAYS = 6
        private const val THEMES = 7
    }
}

/** Which puzzles suit the children, and how many of each rating band. */
data class PackRules(
    val minRating: Int = 400,
    val maxRating: Int = 1600,
    val maxDeviation: Int = 90,
    val minPopularity: Int = 85,
    val minPlays: Int = 300,
    /** The opponent's move plus at most three of the child's. */
    val maxPlies: Int = 6,
    val bandWidth: Int = 100,
    val perBand: Int = 2500,
) {
    fun accepts(puzzle: LichessPuzzle): Boolean =
        puzzle.rating in minRating..maxRating &&
            puzzle.ratingDeviation <= maxDeviation &&
            puzzle.popularity >= minPopularity &&
            puzzle.plays >= minPlays &&
            puzzle.moves.size in 2..maxPlies &&
            puzzle.themes.any { it in Themes.KIDS }

    fun band(puzzle: LichessPuzzle): Int = (puzzle.rating - minRating) / bandWidth
}

/** The themes worth practising at this age; the pack keeps only these. */
object Themes {
    val KIDS: List<String> = listOf(
        "mateIn1",
        "mateIn2",
        "hangingPiece",
        "fork",
        "pin",
        "skewer",
        "discoveredAttack",
        "backRankMate",
        "promotion",
        "trappedPiece",
        "capturingDefender",
        "doubleCheck",
        "smotheredMate",
    )
}

/** Whether every move of [puzzle] is legal from its FEN, according to libs/chess. */
fun isPlayable(puzzle: LichessPuzzle): Boolean = runCatching {
    var position = Position.fromFen(puzzle.fen)
    puzzle.moves.all { uci ->
        val move = Move.parseUci(uci)?.takeIf(position::isLegal) ?: return@all false
        position = position.play(move)
        true
    }
}.getOrDefault(false)

/**
 * Picks the pack: the accepted, playable puzzles, the most popular (then most played) [PackRules.perBand] of each
 * rating band, sorted by rating then id so the output is stable.
 */
fun select(puzzles: Sequence<LichessPuzzle>, rules: PackRules = PackRules()): List<LichessPuzzle> {
    val bands = HashMap<Int, MutableList<LichessPuzzle>>()
    puzzles.filter(rules::accepts).forEach { bands.getOrPut(rules.band(it)) { mutableListOf() } += it }
    return bands.values
        .flatMap { band ->
            band.sortedWith(compareByDescending<LichessPuzzle> { it.popularity }.thenByDescending { it.plays })
                .asSequence()
                .filter(::isPlayable)
                .take(rules.perBand)
                .toList()
        }
        .sortedWith(compareBy<LichessPuzzle> { it.rating }.thenBy { it.id })
}

/** One line of the pack: `id`, `fen`, `moves`, `rating`, `themes` (kid themes only), tab-separated. */
fun packLine(puzzle: LichessPuzzle): String = listOf(
    puzzle.id,
    puzzle.fen,
    puzzle.moves.joinToString(" "),
    puzzle.rating.toString(),
    Themes.KIDS.filter { it in puzzle.themes }.joinToString(" "),
).joinToString("\t")
