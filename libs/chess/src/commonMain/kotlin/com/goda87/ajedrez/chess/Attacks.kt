package com.goda87.ajedrez.chess

/**
 * Squares the piece on [from] attacks: where it could capture an enemy piece, ignoring pins and checks (a pinned
 * piece still attacks). Sliders stop at the first occupied square, which they attack. Empty if [from] is empty.
 */
public fun Position.attacks(from: Square): List<Square> {
    val piece = this[from] ?: return emptyList()
    return when (piece.type) {
        PieceType.PAWN -> {
            val forward = if (piece.side == Side.WHITE) 1 else -1
            listOfNotNull(offset(from, -1, forward), offset(from, 1, forward))
        }

        PieceType.KNIGHT -> {
            KNIGHT_STEPS.mapNotNull { (df, dr) -> offset(from, df, dr) }
        }

        PieceType.KING -> {
            KING_STEPS.mapNotNull { (df, dr) -> offset(from, df, dr) }
        }

        PieceType.BISHOP -> {
            slide(from, DIAGONALS)
        }

        PieceType.ROOK -> {
            slide(from, ORTHOGONALS)
        }

        PieceType.QUEEN -> {
            slide(from, DIAGONALS + ORTHOGONALS)
        }
    }
}

/** Squares of [side]'s pieces that attack [target] (see [attacks]). */
public fun Position.attackers(target: Square, side: Side): List<Square> =
    pieces.filter { (square, piece) -> piece.side == side && target in attacks(square) }.keys.toList()

/**
 * Squares from [from] in one direction (file step, rank step), up to and including the first occupied one: what a
 * slider there sees. The coach continues a ray past that piece to find pins and skewers.
 */
public fun Position.ray(from: Square, fileStep: Int, rankStep: Int): List<Square> {
    val squares = mutableListOf<Square>()
    var current = offset(from, fileStep, rankStep)
    while (current != null) {
        squares += current
        if (this[current] != null) break
        current = offset(current, fileStep, rankStep)
    }
    return squares
}

/** The eight directions a queen moves in, as (file step, rank step); bishops use the first four, rooks the rest. */
public val SLIDING_DIRECTIONS: List<Pair<Int, Int>> get() = DIAGONALS + ORTHOGONALS

/** Whether a piece of [type] slides along the direction (file step, rank step). */
public fun PieceType.slidesAlong(fileStep: Int, rankStep: Int): Boolean {
    val diagonal = fileStep != 0 && rankStep != 0
    return when (this) {
        PieceType.QUEEN -> true
        PieceType.BISHOP -> diagonal
        PieceType.ROOK -> !diagonal
        else -> false
    }
}

private fun Position.slide(from: Square, directions: List<Pair<Int, Int>>): List<Square> =
    directions.flatMap { (df, dr) -> ray(from, df, dr) }

private fun offset(square: Square, fileStep: Int, rankStep: Int): Square? {
    val file = square.file + fileStep
    val rank = square.rank + rankStep
    return if (file in 0..Geometry.LAST && rank in 0..Geometry.LAST) Square.of(file, rank) else null
}

private val DIAGONALS = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
private val ORTHOGONALS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
private val KNIGHT_STEPS = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
private val KING_STEPS = DIAGONALS + ORTHOGONALS
