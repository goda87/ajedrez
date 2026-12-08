package com.goda87.ajedrez.chess

/**
 * An immutable game: a starting position plus the moves played. Automatic endings (mate, stalemate, threefold
 * repetition, fifty-move rule, insufficient material) are detected after every move; resignation, agreement and
 * timeout are recorded explicitly.
 */
public class Game private constructor(
    public val initialPosition: Position,
    public val moves: List<Move>,
    /** `positions[0]` is [initialPosition]; `positions[i]` is the position after `moves[i - 1]`. */
    public val positions: List<Position>,
    /** SAN of each move, aligned with [moves]. */
    public val sanMoves: List<String>,
    private val manualResult: GameResult?,
) {
    public val position: Position get() = positions.last()

    public val result: GameResult? = manualResult ?: automaticResult()

    public val isOver: Boolean get() = result != null

    public val lastMove: Move? get() = moves.lastOrNull()

    /** Plays [move]. Throws [IllegalMoveException] if illegal and [IllegalStateException] if the game is over. */
    public fun play(move: Move): Game {
        check(!isOver) { "The game is over: $result" }
        val san = position.san(move)
        val next = position.play(move)
        return Game(initialPosition, moves + move, positions + next, sanMoves + san, null)
    }

    /** Plays a move written in SAN. */
    public fun playSan(san: String): Game {
        check(!isOver) { "The game is over: $result" }
        return play(position.parseSan(san))
    }

    /**
     * Takes back a declared result (resignation, agreement, timeout) if there is one, otherwise the last move.
     * No-op on an empty game.
     */
    public fun undo(): Game = when {
        manualResult != null -> Game(initialPosition, moves, positions, sanMoves, null)
        moves.isEmpty() -> this
        else -> Game(initialPosition, moves.dropLast(1), positions.dropLast(1), sanMoves.dropLast(1), null)
    }

    public fun resign(side: Side): Game = finish(GameResult.Resignation(side.opposite))

    public fun agreeDraw(): Game = finish(GameResult.Agreement)

    public fun timeout(side: Side): Game = finish(GameResult.Timeout(side.opposite))

    private fun finish(result: GameResult): Game {
        check(!isOver) { "The game is over: ${this.result}" }
        return Game(initialPosition, moves, positions, sanMoves, result)
    }

    private fun automaticResult(): GameResult? {
        val current = position
        return when {
            current.isCheckmate -> {
                GameResult.Checkmate(current.sideToMove.opposite)
            }

            current.isStalemate -> {
                GameResult.Stalemate
            }

            current.isInsufficientMaterial -> {
                GameResult.InsufficientMaterial
            }

            positions.count { it.repetitionKey == current.repetitionKey } >= REPETITIONS_FOR_DRAW -> {
                GameResult.ThreefoldRepetition
            }

            current.halfmoveClock >= FIFTY_MOVES_IN_PLIES -> {
                GameResult.FiftyMoveRule
            }

            else -> {
                null
            }
        }
    }

    /** PGN export. [tags] override the defaults (`Event`, `White`, `Black`…). */
    public fun toPgn(tags: Map<String, String> = emptyMap()): String = Pgn.write(this, tags)

    override fun equals(other: Any?): Boolean =
        other is Game && other.initialPosition == initialPosition && other.moves == moves && other.result == result

    override fun hashCode(): Int = 31 * (31 * initialPosition.hashCode() + moves.hashCode()) + result.hashCode()

    public companion object {
        private const val REPETITIONS_FOR_DRAW = 3
        private const val FIFTY_MOVES_IN_PLIES = 100

        public fun new(initialPosition: Position = Position.START): Game =
            Game(initialPosition, emptyList(), listOf(initialPosition), emptyList(), null)

        /** Rebuilds a game from its start and UCI moves (e.g. from storage), optionally with a manual result. */
        public fun fromUci(initialFen: String, uciMoves: List<String>, manualResult: GameResult? = null): Game {
            var game = new(Position.fromFen(initialFen))
            for (uci in uciMoves) {
                game = game.play(Move.parseUci(uci) ?: throw IllegalMoveException("Malformed UCI move '$uci'"))
            }
            return if (manualResult != null && !game.isOver) game.finish(manualResult) else game
        }

        /** Parses the first game of a PGN text: tags, SAN movetext; comments, NAGs and variations are skipped. */
        public fun fromPgn(pgn: String): Game = Pgn.read(pgn)
    }
}
