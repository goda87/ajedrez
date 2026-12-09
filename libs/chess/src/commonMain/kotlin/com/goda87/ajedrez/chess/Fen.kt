package com.goda87.ajedrez.chess

/** FEN parsing and validation, kept apart from [Position] so each check stays small. */
internal object Fen {
    private const val FIELD_COUNT = 6
    private const val FIELD_COUNT_WITHOUT_COUNTERS = 4
    private const val PLACEMENT = 0
    private const val SIDE = 1
    private const val CASTLING = 2
    private const val EN_PASSANT = 3
    private const val HALFMOVES = 4
    private const val FULLMOVES = 5

    /** Ranks on which an en passant target square can exist (3rd and 6th, 0-based). */
    private val EN_PASSANT_RANKS = setOf(2, 5)
    private val CASTLING_FIELD = Regex("^(-|K?Q?k?q?)$")

    /** Splits a FEN into its six fields, defaulting the move counters. Throws [InvalidFenException]. */
    fun fields(fen: String): List<String> {
        val fields = fen.trim().split(Regex("\\s+"))
        return when (fields.size) {
            FIELD_COUNT -> fields
            FIELD_COUNT_WITHOUT_COUNTERS -> fields + listOf("0", "1")
            else -> throw InvalidFenException("FEN needs 4 or 6 fields: $fen")
        }
    }

    fun sideToMove(fen: String): Side = if (fen.split(' ')[SIDE] == "w") Side.WHITE else Side.BLACK

    fun halfmoveClock(fen: String): Int = fen.split(' ')[HALFMOVES].toInt()

    fun fullmoveNumber(fen: String): Int = fen.split(' ')[FULLMOVES].toInt()

    fun castling(fen: String): String = fen.split(' ')[CASTLING]

    fun enPassant(fen: String): Square? = Square.parse(fen.split(' ')[EN_PASSANT])

    fun placement(fen: String): Array<Piece?> = parsePlacement(fen.substringBefore(' '))

    /** Validates everything but the "side not to move is in check" rule, which needs move generation. */
    fun validate(fields: List<String>): Array<Piece?> {
        val board = parsePlacement(fields[PLACEMENT])
        fail(fields[SIDE] != "w" && fields[SIDE] != "b") { "Bad side to move: ${fields[SIDE]}" }
        fail(fields[CASTLING].isEmpty() || !CASTLING_FIELD.matches(fields[CASTLING])) {
            "Bad castling field: ${fields[CASTLING]}"
        }
        fail(fields[EN_PASSANT] != "-" && Square.parse(fields[EN_PASSANT])?.rank !in EN_PASSANT_RANKS) {
            "Bad en passant field: ${fields[EN_PASSANT]}"
        }
        val halfmoves = fields[HALFMOVES].toIntOrNull()
        val fullmoves = fields[FULLMOVES].toIntOrNull()
        fail(halfmoves == null || halfmoves < 0 || fullmoves == null || fullmoves < 1) {
            "Bad move counters: ${fields[HALFMOVES]} ${fields[FULLMOVES]}"
        }
        validateMaterial(board)
        return board
    }

    private fun validateMaterial(board: Array<Piece?>) {
        for (side in Side.entries) {
            val kings = board.count { it == Piece(side, PieceType.KING) }
            fail(kings != 1) { "Expected one $side king, found $kings" }
        }
        val backRank = (0..Geometry.LAST).flatMap { listOf(Square.of(it, 0), Square.of(it, Geometry.LAST)) }
        fail(backRank.any { board[it.index]?.type == PieceType.PAWN }) { "Pawns on the first or last rank" }
    }

    private fun parsePlacement(placement: String): Array<Piece?> {
        val ranks = placement.split('/')
        fail(ranks.size != Geometry.SIZE) { "Placement needs 8 ranks: $placement" }
        val board = arrayOfNulls<Piece>(Geometry.SQUARES)
        ranks.forEachIndexed { i, row -> parseRank(row, Geometry.LAST - i, board) }
        return board
    }

    private fun parseRank(row: String, rank: Int, board: Array<Piece?>) {
        var file = 0
        for (c in row) {
            if (c in '1'..'8') {
                file += c - '0'
            } else {
                val piece = Piece.fromFenChar(c)
                fail(piece == null || file > Geometry.LAST) { "Bad rank ${rank + 1}: $row" }
                board[Square.of(file, rank).index] = piece
                file++
            }
        }
        fail(file != Geometry.SIZE) { "Rank ${rank + 1} has $file files: $row" }
    }

    private inline fun fail(condition: Boolean, message: () -> String) {
        if (condition) throw InvalidFenException(message())
    }
}
