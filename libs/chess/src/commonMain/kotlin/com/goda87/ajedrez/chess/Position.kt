package com.goda87.ajedrez.chess

import kotlin.math.abs

/**
 * An immutable chess position. Two positions are equal when their full FEN is equal.
 *
 * Build one with [Position.START] or [Position.fromFen]; derive the next one with [play].
 */
public class Position private constructor(
    /** Normalised FEN, including the halfmove clock and fullmove number. */
    public val fen: String,
    private val board: Array<Piece?>,
    snapshot: KChessAdapter.Snapshot,
) {
    public val sideToMove: Side = Fen.sideToMove(fen)

    /** Every legal move, in no particular order. */
    public val legalMoves: List<Move> = snapshot.legalMoves

    /** `true` if the side to move is in check. */
    public val isCheck: Boolean = snapshot.isCheck

    public val isCheckmate: Boolean get() = isCheck && legalMoves.isEmpty()
    public val isStalemate: Boolean get() = !isCheck && legalMoves.isEmpty()

    /** Halfmoves since the last capture or pawn move (fifty-move rule counter). */
    public val halfmoveClock: Int = Fen.halfmoveClock(fen)
    public val fullmoveNumber: Int = Fen.fullmoveNumber(fen)

    /** Whether [side] still has the right to castle on either wing (it may be blocked right now). */
    public fun hasCastlingRights(side: Side): Boolean {
        val rights = Fen.castling(fen)
        return if (side == Side.WHITE) rights.any { it.isUpperCase() } else rights.any { it.isLowerCase() }
    }

    /** En passant target square, if the last move was a double pawn push. */
    public val enPassantSquare: Square? = Fen.enPassant(fen)

    /**
     * Identifies the position for threefold repetition: placement, side, castling rights and en passant only
     * when a capture is actually possible.
     */
    internal val repetitionKey: String = snapshot.repetitionKey

    public operator fun get(square: Square): Piece? = board[square.index]

    /** Occupied squares and their pieces. */
    public val pieces: Map<Square, Piece>
        get() = Square.ALL.mapNotNull { sq -> board[sq.index]?.let { sq to it } }.toMap()

    public fun kingSquare(side: Side): Square =
        Square.ALL.first { board[it.index] == Piece(side, PieceType.KING) }

    public fun isLegal(move: Move): Boolean = move in legalMoves

    /** Legal moves of the piece on [from]. */
    public fun legalMovesFrom(from: Square): List<Move> = legalMoves.filter { it.from == from }

    /** The position after [move]. Throws [IllegalMoveException] if it is not legal here. */
    public fun play(move: Move): Position {
        if (!isLegal(move)) throw IllegalMoveException("Illegal move $move in $fen")
        return fromFenUnchecked(KChessAdapter.play(fen, move))
    }

    /** `true` if [move] captures something (including en passant). */
    public fun isCapture(move: Move): Boolean =
        board[move.to.index] != null ||
            (board[move.from.index]?.type == PieceType.PAWN && move.to == enPassantSquare)

    /** `true` if [move] is castling (a king moving two files). */
    public fun isCastling(move: Move): Boolean =
        board[move.from.index]?.type == PieceType.KING && abs(move.from.file - move.to.file) == CASTLING_KING_STEP

    /** Standard Algebraic Notation of a legal [move], e.g. `Nbd7`, `exd6`, `O-O`, `e8=Q#`. */
    public fun san(move: Move): String = San.encode(this, move)

    /** Parses SAN (lenient with `0-0`, missing `=` and check marks). Throws [IllegalMoveException]. */
    public fun parseSan(san: String): Move = San.decode(this, san)

    /** Neither side can possibly checkmate (FIDE dead positions limited to the common cases). */
    public val isInsufficientMaterial: Boolean
        get() {
            val others = pieces.filterValues { it.type != PieceType.KING }
            if (others.isEmpty()) return true
            if (others.values.any { it.type != PieceType.BISHOP && it.type != PieceType.KNIGHT }) return false
            if (others.size == 1) return true
            // Only bishops, all on squares of the same colour.
            return others.values.all { it.type == PieceType.BISHOP } &&
                others.keys.map { it.isDark }.distinct().size == 1
        }

    override fun equals(other: Any?): Boolean = other is Position && other.fen == fen

    override fun hashCode(): Int = fen.hashCode()

    override fun toString(): String = fen

    public companion object {
        public const val START_FEN: String = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        public val START: Position by lazy { fromFen(START_FEN) }

        /**
         * Parses and validates a FEN. The halfmove and fullmove fields may be omitted (they default to `0 1`).
         * Throws [InvalidFenException] if malformed or impossible (missing kings, pawns on the back rank, the side
         * not to move in check…).
         */
        public fun fromFen(fen: String): Position {
            val fields = Fen.fields(fen)
            val board = Fen.validate(fields)
            val normalised = fields.joinToString(" ")
            val snapshot = runCatching { KChessAdapter.snapshot(normalised) }
                .getOrElse { throw InvalidFenException("Unreadable FEN: $fen (${it.message})") }
            if (snapshot.opponentInCheck) throw InvalidFenException("The side not to move is in check")
            return Position(snapshot.fen, board, snapshot)
        }

        private fun fromFenUnchecked(fen: String): Position =
            Position(fen, Fen.placement(fen), KChessAdapter.snapshot(fen))

        /** Files a king moves when castling. */
        private const val CASTLING_KING_STEP = 2
    }
}
