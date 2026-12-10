package com.goda87.ajedrez.review.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Position

/** A named opening: ECO code and English name, as in the Lichess `chess-openings` data set (CC0). */
public data class Opening(val eco: String, val name: String)

/**
 * Opening names by position, so transpositions find their name too. Built once from the data set's TSV
 * (`eco`, `name`, `pgn` columns); positions compare by placement, side to move and castling rights, as en passant
 * squares are written differently by different tools.
 */
public class OpeningBook private constructor(private val byPosition: Map<String, Opening>) {
    public val size: Int get() = byPosition.size

    /** The deepest named position the game went through ("play moves backwards until a named position is found"). */
    public fun openingOf(game: Game): Opening? =
        game.positions.asReversed().firstNotNullOfOrNull { byPosition[it.bookKey] }

    public companion object {
        public val EMPTY: OpeningBook = OpeningBook(emptyMap())

        /** Lines that do not parse or hold an illegal move are skipped: one bad row must not lose the rest. */
        public fun parse(tsv: String): OpeningBook {
            // Lines share their first moves: remember every position reached by a prefix of moves.
            val reached = HashMap<String, Position>()
            val book = HashMap<String, Opening>()
            tsv.lineSequence().forEach { line ->
                val columns = line.split('\t')
                if (columns.size < COLUMNS || columns[0] == "eco") return@forEach
                val position = positionAfter(columns[2], reached) ?: return@forEach
                book.getOrPut(position.bookKey) { Opening(columns[0], columns[1]) }
            }
            return OpeningBook(book)
        }

        private fun positionAfter(pgn: String, reached: MutableMap<String, Position>): Position? {
            val sans = pgn.split(' ').filter { it.isNotBlank() && !it.first().isDigit() }
            var position = Position.START
            var prefix = ""
            for (san in sans) {
                prefix = "$prefix $san"
                position = reached[prefix] ?: runCatching { position.play(position.parseSan(san)) }
                    .getOrNull()
                    ?.also { reached[prefix] = it }
                    ?: return null
            }
            return position
        }

        private const val COLUMNS = 3
    }
}

/** Placement, side to move and castling rights: the first three FEN fields. */
private val Position.bookKey: String get() = fen.split(' ').take(BookKey.FIELDS).joinToString(" ")

private object BookKey {
    const val FIELDS = 3
}
