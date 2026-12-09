package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Piece
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square

/**
 * Something a move did, worth explaining to a child (plan 3.2). Every motif is about [MoveContext.move], seen by
 * whoever played it ("the mover"). The UI turns each one into a short sentence from a template.
 */
public sealed interface Motif {
    /** Whether it deserves praise rather than a warning. */
    public val isGood: Boolean get() = false

    /** After the move, the mover's [piece] on [square] can be taken for free (or by something cheaper). */
    public data class HangingPiece(
        val square: Square,
        val piece: Piece,
        val attacker: Square,
        val attackerType: PieceType,
    ) : Motif

    /** [move] would have won the [target] on its square, and it was not played. */
    public data class MissedCapture(val move: Move, val target: Piece) : Motif

    /** [move], with a [piece], was checkmate, and it was not played. */
    public data class MissedMateInOne(val move: Move, val piece: PieceType) : Motif

    /** After the move, the opponent mates with [move], with a [piece]. */
    public data class AllowedMateInOne(val move: Move, val piece: PieceType) : Motif

    /** The move gave a [gave] for a [got] that is worth less, and the opponent can take back. */
    public data class BadTrade(val gave: PieceType, val got: PieceType) : Motif

    /** The [piece] that moved to [square] attacks two or more [targets] at once. */
    public data class Fork(val square: Square, val piece: Piece, val targets: List<Square>) : Motif {
        override val isGood: Boolean get() = true
    }

    /** The slider on [attacker] pins the piece on [pinned] to the more valuable one on [behind]. */
    public data class Pin(
        val attacker: Square,
        val pinned: Square,
        val behind: Square,
        val pinnedType: PieceType,
        val behindType: PieceType,
    ) : Motif {
        override val isGood: Boolean get() = true
    }

    /** The slider on [attacker] hits the valuable piece on [front]; when it moves, the one on [behind] falls. */
    public data class Skewer(
        val attacker: Square,
        val front: Square,
        val behind: Square,
        val frontType: PieceType,
        val behindType: PieceType,
    ) : Motif {
        override val isGood: Boolean get() = true
    }

    /** Moving out of the way let the slider on [attacker] hit the piece on [target]. */
    public data class DiscoveredAttack(
        val attacker: Square,
        val target: Square,
        val attackerType: PieceType,
        val targetType: PieceType,
    ) : Motif {
        override val isGood: Boolean get() = true
    }

    /** The queen came out early, while minor pieces are still at home. */
    public data object EarlyQueen : Motif

    /** The same piece moved again in the opening while others are still undeveloped. */
    public data class SamePieceTwice(val square: Square) : Motif

    /** The king stepped out (not castling) and lost the right to castle. */
    public data object LostCastling : Motif

    /** A knight or bishop left its starting square. */
    public data class Developed(val square: Square) : Motif {
        override val isGood: Boolean get() = true
    }

    /** A centre pawn went to d4, e4, d5 or e5. */
    public data class CentrePawn(val square: Square) : Motif {
        override val isGood: Boolean get() = true
    }

    public data object Castled : Motif {
        override val isGood: Boolean get() = true
    }
}

/**
 * A move and where it happened. [previousOwnMove] is the mover's move before this one (same game), used by the opening
 * principles; `null` at the start or when unknown. [bestMove] is the engine's choice, when known: a missed capture is
 * only reported if the engine wanted it (a capture can be poisoned).
 */
public data class MoveContext(
    val before: Position,
    val move: Move,
    val previousOwnMove: Move? = null,
    val bestMove: Move? = null,
) {
    val after: Position = before.play(move)
    val mover: Side get() = before.sideToMove
    val piece: Piece get() = requireNotNull(before[move.from]) { "No piece on ${move.from} in ${before.fen}" }
}

/** One rule. Pure and engine-free: each has its own FEN-based tests. */
public fun interface MotifDetector {
    public fun detect(context: MoveContext): List<Motif>
}

/** Every detector, in the order the explanations prefer: what decides the game first. */
public object Motifs {
    public val detectors: List<MotifDetector> = listOf(
        MissedMateInOneDetector,
        AllowedMateInOneDetector,
        HangingPieceDetector,
        MissedCaptureDetector,
        BadTradeDetector,
        ForkDetector,
        PinAndSkewerDetector,
        DiscoveredAttackDetector,
        OpeningPrinciplesDetector,
    )

    public fun detect(context: MoveContext): List<Motif> = detectors.flatMap { it.detect(context) }
}
