package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Piece
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.SLIDING_DIRECTIONS
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import com.goda87.ajedrez.chess.attackers
import com.goda87.ajedrez.chess.attacks
import com.goda87.ajedrez.chess.ray
import com.goda87.ajedrez.chess.slidesAlong

/** Material value for comparisons; the king is worth more than everything else together. */
internal val PieceType.worth: Int get() = if (this == PieceType.KING) Worth.KING else value

private object Worth {
    const val KING = 1000
}

/** A target worth talking about: a piece (not a pawn) or the king. */
private val Piece.isValuable: Boolean get() = type != PieceType.PAWN

/**
 * Whether the piece on [square] can be won by the side to move: a legal capture exists, and either nothing defends it
 * or the cheapest capturer is worth less. Ignores longer exchanges: a first-level answer for a child.
 */
internal fun Position.capturableForProfit(square: Square): Move? {
    val target = this[square]?.takeIf { it.side != sideToMove && it.type != PieceType.KING } ?: return null
    // Legal captures only: a pinned attacker cannot take.
    val cheapest = legalMoves.filter { it.to == square }.minByOrNull { checkNotNull(this[it.from]).type.worth }
    val defended = attackers(square, target.side).isNotEmpty()
    return cheapest?.takeIf { !defended || checkNotNull(this[it.from]).type.worth < target.type.worth }
}

private fun Position.isMateAfter(move: Move): Boolean = play(move).isCheckmate

internal object MissedMateInOneDetector : MotifDetector {
    override fun detect(context: MoveContext): List<Motif> {
        if (context.after.isCheckmate) return emptyList()
        val mate = context.before.legalMoves.firstOrNull(context.before::isMateAfter) ?: return emptyList()
        return listOf(Motif.MissedMateInOne(mate, checkNotNull(context.before[mate.from]).type))
    }
}

internal object AllowedMateInOneDetector : MotifDetector {
    override fun detect(context: MoveContext): List<Motif> {
        val after = context.after
        val mate = after.legalMoves.firstOrNull(after::isMateAfter) ?: return emptyList()
        return listOf(Motif.AllowedMateInOne(mate, checkNotNull(after[mate.from]).type))
    }
}

/** The most valuable of the mover's pieces the opponent can now win. */
internal object HangingPieceDetector : MotifDetector {
    override fun detect(context: MoveContext): List<Motif> {
        val after = context.after
        return after.pieces
            .filter { (_, piece) -> piece.side == context.mover && piece.type != PieceType.KING }
            .mapNotNull { (square, piece) ->
                after.capturableForProfit(square)?.let { capture ->
                    Motif.HangingPiece(square, piece, capture.from, checkNotNull(after[capture.from]).type)
                }
            }
            .maxByOrNull { it.piece.type.worth }
            ?.let(::listOf)
            .orEmpty()
    }
}

/** A capture that wins material was there (and the engine wanted it), and the move did not take as much. */
internal object MissedCaptureDetector : MotifDetector {
    override fun detect(context: MoveContext): List<Motif> {
        val before = context.before
        val best = context.bestMove
            ?.takeIf { it != context.move && before.isCapture(it) && before.capturableForProfit(it.to) != null }
            ?: return emptyList()
        val target = checkNotNull(before[best.to])
        val taken = before[context.move.to]?.takeIf { it.side != context.mover }
        val tookAsMuch = taken != null && taken.type.worth >= target.type.worth
        return if (tookAsMuch) emptyList() else listOf(Motif.MissedCapture(best, target))
    }
}

/** Took something cheaper with something dearer, and it can be taken back. */
internal object BadTradeDetector : MotifDetector {
    override fun detect(context: MoveContext): List<Motif> {
        val got = context.before[context.move.to] ?: return emptyList()
        val gave = context.piece
        if (gave.type == PieceType.KING || got.type.worth >= gave.type.worth) return emptyList()
        val recapture = context.after.legalMoves.any { it.to == context.move.to }
        return if (recapture) listOf(Motif.BadTrade(gave.type, got.type)) else emptyList()
    }
}

/** The moved piece now attacks two or more valuable targets: the king, or pieces dearer than it or undefended. */
internal object ForkDetector : MotifDetector {
    override fun detect(context: MoveContext): List<Motif> {
        val after = context.after
        val square = context.move.to
        val piece = checkNotNull(after[square])
        val targets = after.attacks(square).filter { target ->
            val victim = after[target] ?: return@filter false
            victim.side != context.mover &&
                victim.isValuable &&
                (victim.type.worth > piece.type.worth || after.attackers(target, victim.side).isEmpty())
        }
        return if (targets.size >= 2) listOf(Motif.Fork(square, piece, targets)) else emptyList()
    }
}

/** The moved slider lines up two enemy pieces: a pin if the one behind is dearer, a skewer if the front one is. */
internal object PinAndSkewerDetector : MotifDetector {
    override fun detect(context: MoveContext): List<Motif> {
        val after = context.after
        val from = context.move.to
        val slider = checkNotNull(after[from])
        return SLIDING_DIRECTIONS
            .filter { (df, dr) -> slider.type.slidesAlong(df, dr) }
            .mapNotNull { (df, dr) ->
                val front = after.ray(from, df, dr).lastOrNull() ?: return@mapNotNull null
                val behind = after.ray(front, df, dr).lastOrNull() ?: return@mapNotNull null
                val frontPiece = after[front]
                val behindPiece = after[behind]
                if (frontPiece == null || behindPiece == null) return@mapNotNull null
                if (frontPiece.side == context.mover || behindPiece.side == context.mover) return@mapNotNull null
                when {
                    frontPiece.type != PieceType.KING && frontPiece.type.worth < behindPiece.type.worth &&
                        behindPiece.isValuable -> {
                        Motif.Pin(from, front, behind, frontPiece.type, behindPiece.type)
                    }

                    frontPiece.type.worth > behindPiece.type.worth && behindPiece.isValuable -> {
                        Motif.Skewer(from, front, behind, frontPiece.type, behindPiece.type)
                    }

                    else -> {
                        null
                    }
                }
            }
    }
}

private val SLIDERS = setOf(PieceType.BISHOP, PieceType.ROOK, PieceType.QUEEN)

/** Another of the mover's sliders now hits a valuable enemy piece, because the moved piece got out of its way. */
internal object DiscoveredAttackDetector : MotifDetector {
    override fun detect(context: MoveContext): List<Motif> {
        val before = context.before
        val after = context.after
        return after.pieces
            .filter { (square, piece) -> piece.side == context.mover && square != context.move.to }
            .filter { (_, piece) -> piece.type in SLIDERS }
            .flatMap { (square, _) ->
                val wasBlocked = context.move.from in before.attacks(square)
                if (!wasBlocked) return@flatMap emptyList()
                (after.attacks(square) - before.attacks(square).toSet())
                    .filter { target -> after[target]?.let { it.side != context.mover && it.isValuable } == true }
                    .map { target ->
                        Motif.DiscoveredAttack(
                            square,
                            target,
                            checkNotNull(after[square]).type,
                            checkNotNull(after[target]).type,
                        )
                    }
            }
    }
}

/** Opening advice for the first moves: praise development and castling, warn about the classic slips. */
internal object OpeningPrinciplesDetector : MotifDetector {
    private const val OPENING_MOVES = 10
    private const val EARLY_QUEEN_MOVES = 6
    private const val UNDEVELOPED_TO_WORRY = 2

    override fun detect(context: MoveContext): List<Motif> {
        if (context.before.fullmoveNumber > OPENING_MOVES) return emptyList()
        return warnings(context) + praise(context)
    }

    private fun warnings(context: MoveContext): List<Motif> {
        val before = context.before
        val move = context.move
        val type = context.piece.type
        val isCapture = before.isCapture(move)
        val othersAtHome = (undevelopedMinors(before, context.mover) - setOf(move.from)).size >= UNDEVELOPED_TO_WORRY
        val kingWalk = type == PieceType.KING && !before.isCastling(move) && before.hasCastlingRights(context.mover)
        val earlyQueen = type == PieceType.QUEEN && before.fullmoveNumber <= EARLY_QUEEN_MOVES && othersAtHome
        val again = context.previousOwnMove?.to == move.from && type != PieceType.PAWN && type != PieceType.KING
        return listOfNotNull(
            // In check, the move may have been forced.
            Motif.LostCastling.takeIf { kingWalk && !before.isCheck },
            Motif.EarlyQueen.takeIf { earlyQueen && !isCapture },
            Motif.SamePieceTwice(move.to).takeIf { again && othersAtHome && !isCapture && !before.isCheck },
        )
    }

    private fun praise(context: MoveContext): List<Motif> {
        val move = context.move
        val piece = context.piece
        return listOfNotNull(
            Motif.Castled.takeIf { context.before.isCastling(move) },
            Motif.Developed(move.to).takeIf { move.from in minorHomes(context.mover) && piece.isMinor },
            Motif.CentrePawn(move.to).takeIf { piece.type == PieceType.PAWN && move.to in centre(context.mover) },
        )
    }

    private val Piece.isMinor: Boolean get() = type == PieceType.KNIGHT || type == PieceType.BISHOP

    private fun undevelopedMinors(position: Position, side: Side): Set<Square> =
        minorHomes(side).filter { home -> position[home]?.let { it.side == side && it.isMinor } == true }.toSet()

    private fun minorHomes(side: Side): Set<Square> {
        val rank = if (side == Side.WHITE) "1" else "8"
        return listOf("b", "c", "f", "g").map { file -> checkNotNull(Square.parse(file + rank)) }.toSet()
    }

    private fun centre(side: Side): Set<Square> {
        val rank = if (side == Side.WHITE) "4" else "5"
        return listOf("d", "e").map { file -> checkNotNull(Square.parse(file + rank)) }.toSet()
    }
}
