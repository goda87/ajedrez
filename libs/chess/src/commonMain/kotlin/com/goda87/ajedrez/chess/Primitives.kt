package com.goda87.ajedrez.chess

import kotlin.jvm.JvmInline

internal object Geometry {
    /** Files and ranks per side of the board. */
    const val SIZE: Int = 8

    /** Highest file or rank index. */
    const val LAST: Int = SIZE - 1

    const val SQUARES: Int = SIZE * SIZE
}

private object Material {
    const val MINOR: Int = 3
    const val ROOK: Int = 5
    const val QUEEN: Int = 9
}

/** The two players. */
public enum class Side {
    WHITE,
    BLACK,
    ;

    public val opposite: Side get() = if (this == WHITE) BLACK else WHITE
}

/** Kinds of chess pieces, with their conventional material value in pawns. */
public enum class PieceType(public val sanLetter: Char?, public val value: Int) {
    PAWN(null, 1),
    KNIGHT('N', Material.MINOR),
    BISHOP('B', Material.MINOR),
    ROOK('R', Material.ROOK),
    QUEEN('Q', Material.QUEEN),
    KING('K', 0),
    ;

    public companion object {
        /** Pieces a pawn may promote to, strongest first. */
        public val PROMOTIONS: List<PieceType> = listOf(QUEEN, ROOK, BISHOP, KNIGHT)

        public fun fromSanLetter(letter: Char): PieceType? =
            entries.firstOrNull { it.sanLetter == letter.uppercaseChar() }
    }
}

/** A coloured piece. */
public data class Piece(val side: Side, val type: PieceType) {
    /** FEN letter: uppercase for white, lowercase for black. */
    public val fenChar: Char
        get() {
            val letter = type.sanLetter ?: 'P'
            return if (side == Side.WHITE) letter else letter.lowercaseChar()
        }

    override fun toString(): String = fenChar.toString()

    public companion object {
        public fun fromFenChar(c: Char): Piece? {
            val type = if (c.uppercaseChar() == 'P') PieceType.PAWN else PieceType.fromSanLetter(c) ?: return null
            return Piece(if (c.isUpperCase()) Side.WHITE else Side.BLACK, type)
        }
    }
}

/**
 * A board square, `index = rank * 8 + file`: a1 = 0, b1 = 1 … h8 = 63. `file` and `rank` are 0-based.
 */
@JvmInline
public value class Square(public val index: Int) {
    init {
        require(index in 0 until Geometry.SQUARES) { "Square index out of range: $index" }
    }

    public val file: Int get() = index % Geometry.SIZE
    public val rank: Int get() = index / Geometry.SIZE
    public val fileChar: Char get() = 'a' + file
    public val rankChar: Char get() = '1' + rank

    /** `true` for dark squares (a1 is dark). */
    public val isDark: Boolean get() = (file + rank) % 2 == 0

    /** Algebraic name, e.g. `e4`. */
    public val name: String get() = "$fileChar$rankChar"

    override fun toString(): String = name

    public companion object {
        public val ALL: List<Square> = (0 until Geometry.SQUARES).map(::Square)

        public fun of(file: Int, rank: Int): Square {
            require(file in 0..Geometry.LAST && rank in 0..Geometry.LAST) { "Invalid file/rank: $file/$rank" }
            return Square(rank * Geometry.SIZE + file)
        }

        /** Parses `e4`; returns `null` if malformed. */
        public fun parse(name: String): Square? {
            val file = (name.getOrNull(0) ?: return null) - 'a'
            val rank = (name.getOrNull(1) ?: return null) - '1'
            return if (name.length == 2 && file in 0..Geometry.LAST &&
                rank in 0..Geometry.LAST
            ) {
                of(file, rank)
            } else {
                null
            }
        }
    }
}

/** A move in coordinate form. Castling is the king's two-square move (`e1g1`). */
public data class Move(val from: Square, val to: Square, val promotion: PieceType? = null) {
    init {
        require(from != to) { "A move needs two different squares" }
        require(promotion == null || promotion in PieceType.PROMOTIONS) { "Invalid promotion: $promotion" }
    }

    /** UCI notation: `e2e4`, `e7e8q`. */
    public val uci: String
        get() = from.name + to.name + (promotion?.sanLetter?.lowercaseChar()?.toString() ?: "")

    override fun toString(): String = uci

    public companion object {
        /** Parses UCI notation; returns `null` if malformed (legality is not checked). */
        public fun parseUci(uci: String): Move? {
            val (from, to, promotion) = UCI.matchEntire(uci)?.destructured ?: return null
            val fromSquare = Square.parse(from)
            val toSquare = Square.parse(to)
            return if (fromSquare == null || toSquare == null || fromSquare == toSquare) {
                null
            } else {
                Move(fromSquare, toSquare, promotion.firstOrNull()?.let(PieceType::fromSanLetter))
            }
        }

        private val UCI = Regex("^([a-h][1-8])([a-h][1-8])([nbrq]?)$")
    }
}

/** Thrown for a malformed or impossible FEN. */
public class InvalidFenException(message: String) : IllegalArgumentException(message)

/** Thrown when a move is not legal in the position it is applied to. */
public class IllegalMoveException(message: String) : IllegalArgumentException(message)
