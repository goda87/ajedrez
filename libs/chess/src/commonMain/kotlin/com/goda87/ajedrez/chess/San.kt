package com.goda87.ajedrez.chess

/** Standard Algebraic Notation, computed from our own legal move list (no dependency on kchesslib's SAN). */
internal object San {
    fun encode(position: Position, move: Move): String {
        if (!position.isLegal(move)) throw IllegalMoveException("Illegal move $move in ${position.fen}")
        val body = body(position, move)
        val next = position.play(move)
        val suffix = when {
            next.isCheckmate -> "#"
            next.isCheck -> "+"
            else -> ""
        }
        return body + suffix
    }

    fun decode(position: Position, san: String): Move {
        val wanted = normalise(san)
        position.legalMoves.firstOrNull { body(position, it) == wanted }?.let { return it }
        // Lenient fallback: over-disambiguated (`Ngf3`) or capture-less (`Nf3` written `Nxf3`) input.
        val match = LENIENT.matchEntire(wanted)
            ?: throw IllegalMoveException("No legal move '$san' in ${position.fen}")
        val groups = match.groupValues
        val type = groups[GROUP_PIECE].firstOrNull()?.let { PieceType.fromSanLetter(it) } ?: PieceType.PAWN
        val file = groups[GROUP_FILE].firstOrNull()
        val rank = groups[GROUP_RANK].firstOrNull()
        val target = groups[GROUP_TARGET]
        val promotion = groups[GROUP_PROMOTION].lastOrNull()?.let { PieceType.fromSanLetter(it) }
        val candidates = position.legalMoves.filter { move ->
            position[move.from]?.type == type &&
                move.to.name == target &&
                (file == null || move.from.fileChar == file) &&
                (rank == null || move.from.rankChar == rank) &&
                move.promotion == promotion
        }
        return candidates.singleOrNull()
            ?: throw IllegalMoveException("No unique legal move '$san' in ${position.fen}")
    }

    /** SAN without the check/mate suffix. */
    private fun body(position: Position, move: Move): String {
        val piece = position[move.from] ?: throw IllegalMoveException("No piece on ${move.from}")
        val capture = if (position.isCapture(move)) "x" else ""
        return when {
            position.isCastling(move) -> {
                if (move.to.file > move.from.file) "O-O" else "O-O-O"
            }

            piece.type == PieceType.PAWN -> {
                val prefix = if (capture.isEmpty()) "" else "${move.from.fileChar}x"
                prefix + move.to.name + (move.promotion?.let { "=${it.sanLetter}" } ?: "")
            }

            else -> {
                "${piece.type.sanLetter}${disambiguation(position, move, piece)}$capture${move.to.name}"
            }
        }
    }

    private fun disambiguation(position: Position, move: Move, piece: Piece): String {
        val rivals = position.legalMoves.filter {
            it.to == move.to && it.from != move.from && position[it.from] == piece
        }
        return when {
            rivals.isEmpty() -> ""
            rivals.none { it.from.file == move.from.file } -> move.from.fileChar.toString()
            rivals.none { it.from.rank == move.from.rank } -> move.from.rankChar.toString()
            else -> move.from.name
        }
    }

    private const val GROUP_PIECE = 1
    private const val GROUP_FILE = 2
    private const val GROUP_RANK = 3
    private const val GROUP_TARGET = 5
    private const val GROUP_PROMOTION = 6
    private val MISSING_EQUALS = Regex("^([a-h]x)?([a-h][18])([NBRQ])$")
    private val LENIENT = Regex("^([NBRQK])?([a-h])?([1-8])?(x)?([a-h][1-8])(=[NBRQ])?$")

    private fun normalise(san: String): String {
        val s = san.trim().trimEnd('+', '#', '!', '?').replace('0', 'O')
        // Accept `e8Q` as `e8=Q`.
        return MISSING_EQUALS.replace(s, "$1$2=$3")
    }
}
