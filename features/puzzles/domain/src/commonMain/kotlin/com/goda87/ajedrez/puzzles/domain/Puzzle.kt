package com.goda87.ajedrez.puzzles.domain

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side

/** The puzzle themes of the pack (`tools/puzzle-pack`), by their Lichess names. */
public enum class PuzzleTheme(public val key: String) {
    MATE_IN_1("mateIn1"),
    MATE_IN_2("mateIn2"),
    HANGING_PIECE("hangingPiece"),
    FORK("fork"),
    PIN("pin"),
    SKEWER("skewer"),
    DISCOVERED_ATTACK("discoveredAttack"),
    BACK_RANK_MATE("backRankMate"),
    PROMOTION("promotion"),
    TRAPPED_PIECE("trappedPiece"),
    CAPTURING_DEFENDER("capturingDefender"),
    DOUBLE_CHECK("doubleCheck"),
    SMOTHERED_MATE("smotheredMate"),
    ;

    public companion object {
        public fun of(key: String): PuzzleTheme? = entries.firstOrNull { it.key == key }
    }
}

/**
 * A Lichess puzzle. [moves] start with the opponent's move that sets it up; then the solver and the opponent take
 * turns, and the solver plays the last move.
 */
public data class Puzzle(
    val id: String,
    val fen: String,
    /** The moves in UCI, space-separated, as in the pack: parsed only when the puzzle is played. */
    val uci: String,
    val rating: Int,
    val themes: Set<PuzzleTheme>,
) {
    /**
     * Parsed on first use: the pack holds 30,000 puzzles and only a few are played. `tools/puzzle-pack` already
     * checked every move with libs/chess.
     */
    val moves: List<Move> by lazy { uci.split(' ').mapNotNull(Move::parseUci) }

    /** The position before the opponent's setup move. */
    val start: Position get() = Position.fromFen(fen)

    /** Who solves it: the side that answers the setup move. */
    val solver: Side get() = start.sideToMove.opposite
}

/** How a move in a puzzle went. */
public enum class PuzzleStep {
    /** Right, and there is more to find: the opponent answers. */
    CORRECT,

    /** The last move found (or another checkmate): solved. */
    SOLVED,

    /** Not the move: the position stays, try again. */
    WRONG,
}

/**
 * Solving [puzzle]: [ply] moves of it are on the board (1 = just the setup move). [mistakes] counts wrong tries and
 * [solutionShown] whether the person asked for the answer; either makes the puzzle count as not solved.
 */
public data class PuzzleAttempt(
    val puzzle: Puzzle,
    val ply: Int = 1,
    val mistakes: Int = 0,
    val solutionShown: Boolean = false,
    /**
     * The solver's last move when it mated otherwise than the stored line: another mate, or a mate before the
     * stored line's last move. It is then move number [ply].
     */
    val otherMate: Move? = null,
) {
    /**
     * The moves as they were played: the stored ones up to the solver's own mate if it was another. The stored moves
     * after it were never played (and may not even be legal there).
     */
    val played: List<Move> get() = otherMate?.let { puzzle.moves.take(ply - 1) + it } ?: puzzle.moves

    val position: Position get() = played.take(ply).fold(puzzle.start) { position, move -> position.play(move) }

    val isSolved: Boolean get() = otherMate != null || ply >= puzzle.moves.size

    /** The move the solver should play now; `null` once solved. */
    val expected: Move? get() = if (isSolved) null else puzzle.moves.getOrNull(ply)

    /** Solved at the first try, without the answer. */
    val isClean: Boolean get() = isSolved && mistakes == 0 && !solutionShown

    /**
     * Plays the solver's [move]. A right move also plays the opponent's answer. As on Lichess, any checkmate is right
     * too, even if it is not the stored one.
     */
    public fun play(move: Move): Pair<PuzzleAttempt, PuzzleStep> {
        val expected = expected ?: return this to PuzzleStep.SOLVED
        val position = position
        val mates = position.isLegal(move) && position.play(move).isCheckmate
        return when {
            mates -> {
                val endsTheLine = move == expected && ply + 1 >= puzzle.moves.size
                copy(ply = ply + 1, otherMate = move.takeUnless { endsTheLine }) to PuzzleStep.SOLVED
            }

            move != expected -> {
                copy(mistakes = mistakes + 1) to PuzzleStep.WRONG
            }

            ply + 1 >= puzzle.moves.size -> {
                copy(ply = puzzle.moves.size) to PuzzleStep.SOLVED
            }

            else -> {
                copy(ply = ply + 2) to PuzzleStep.CORRECT
            }
        }
    }
}

/** The bundled pack, parsed once. Lines: `id`, `fen`, `moves`, `rating`, `themes`, tab-separated; `#` comments. */
public class PuzzleBook(public val puzzles: List<Puzzle>) {
    private val byId = puzzles.associateBy { it.id }

    public fun byId(id: String): Puzzle? = byId[id]

    public companion object {
        public val EMPTY: PuzzleBook = PuzzleBook(emptyList())

        /** Lines that do not parse are skipped. */
        public fun parse(tsv: String): PuzzleBook = PuzzleBook(
            tsv.lineSequence().mapNotNull { line -> if (line.startsWith("#")) null else parseLine(line) }.toList(),
        )

        private fun parseLine(line: String): Puzzle? {
            val columns = line.split('\t')
            // At least the setup move and an answer; the moves themselves are checked when played.
            val usable = columns.size >= COLUMNS && ' ' in columns[UCI]
            val rating = columns.getOrNull(RATING)?.toIntOrNull()
            if (!usable || rating == null) return null
            return Puzzle(
                id = columns[ID],
                fen = columns[FEN],
                uci = columns[UCI],
                rating = rating,
                themes = columns.getOrElse(THEMES) { "" }.split(' ').mapNotNull(PuzzleTheme::of).toSet(),
            )
        }

        private const val COLUMNS = 4
        private const val ID = 0
        private const val FEN = 1
        private const val UCI = 2
        private const val RATING = 3
        private const val THEMES = 4
    }
}
