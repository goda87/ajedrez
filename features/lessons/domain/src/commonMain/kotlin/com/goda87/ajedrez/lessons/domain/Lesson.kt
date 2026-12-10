package com.goda87.ajedrez.lessons.domain

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import com.goda87.ajedrez.chess.passTurn
import kotlin.math.abs
import kotlin.math.max

/** What a lesson step asks for. */
public sealed interface LessonGoal {
    /** Take every piece of the other side but the king. The other side stands still unless in check. */
    public data object CaptureAll : LessonGoal

    /** Take the piece on [square] (the one worth most, in "el valor de las piezas"). One move. */
    public data class Capture(val square: Square) : LessonGoal

    public data object Check : LessonGoal

    /** Checkmate. In one move unless the step allows more; then the other king fights back. */
    public data object Checkmate : LessonGoal

    public data object Castle : LessonGoal

    public data object EnPassant : LessonGoal

    /** Walk a pawn to the last rank. The other side stands still unless in check. */
    public data object Promote : LessonGoal
}

/** One position to solve. [maxMoves]: how many of the child's moves it may take; 1 = a single right move. */
public data class LessonStep(val fen: String, val goal: LessonGoal, val maxMoves: Int = 1) {
    val position: Position get() = Position.fromFen(fen)

    /** The target square to mark on the board, if any. */
    val target: Square? get() = (goal as? LessonGoal.Capture)?.square
}

/** A lesson: an id (its texts are `lesson_<id>_…` in the UI) and its steps. */
public data class Lesson(val id: String, val steps: List<LessonStep>)

/** How a move in a step went. */
public enum class StepOutcome {
    /** Goal reached. */
    DONE,

    /** Fine, keep going (multi-move steps); the other side may have answered. */
    CONTINUE,

    /** Not what was asked: the position stays, try again. */
    WRONG,

    /** The step cannot be finished any more (a piece lost, too many moves, stalemate): start it again. */
    FAILED,
}

/** Playing one step: the board and how many moves were made. */
public data class StepRun(val step: LessonStep, val position: Position = step.position, val moves: Int = 0) {
    public fun play(move: Move): Pair<StepRun, StepOutcome> {
        if (!position.isLegal(move)) return this to StepOutcome.WRONG
        val after = position.play(move)
        val played = copy(position = after, moves = moves + 1)
        return when {
            reaches(move, after) -> played to StepOutcome.DONE
            step.maxMoves == 1 -> this to StepOutcome.WRONG
            else -> answer(played)
        }
    }

    private fun reaches(move: Move, after: Position): Boolean = when (val goal = step.goal) {
        LessonGoal.CaptureAll -> after.pieces.none { (_, piece) -> piece.side != mover && piece.type != PieceType.KING }
        is LessonGoal.Capture -> move.to == goal.square && position[goal.square] != null
        LessonGoal.Check -> after.isCheck
        LessonGoal.Checkmate -> after.isCheckmate
        LessonGoal.Castle -> position.isCastling(move)
        LessonGoal.EnPassant -> position[move.from]?.type == PieceType.PAWN && move.to == position.enPassantSquare
        LessonGoal.Promote -> move.promotion != null
    }

    private val mover: Side get() = step.position.sideToMove

    private fun Position.material(side: Side): Int = pieces.count { (_, piece) -> piece.side == side }

    /** The other side's turn: it passes when it can (it stands still), except in the mate lessons, where it fights. */
    private fun answer(played: StepRun): Pair<StepRun, StepOutcome> {
        val after = played.position
        val fights = step.goal == LessonGoal.Checkmate
        val next = (if (fights) null else after.passTurn()) ?: Opponent.reply(after)?.let(after::play)
        // Out of moves, stalemate, or the other side took one of the child's pieces.
        val failed = next == null ||
            next.legalMoves.isEmpty() ||
            played.moves >= step.maxMoves ||
            next.material(mover) < after.material(mover)
        return if (failed) {
            played to StepOutcome.FAILED
        } else {
            played.copy(position = checkNotNull(next)) to
                StepOutcome.CONTINUE
        }
    }
}

/**
 * The other side in a lesson: takes what it can, otherwise heads for the centre, which is where a lone king is
 * hardest to mate.
 */
internal object Opponent {
    fun reply(position: Position): Move? = position.legalMoves.maxByOrNull { move ->
        val capture = if (position.isCapture(move)) CAPTURE_BONUS else 0
        capture - distanceToCentre(move.to)
    }

    private fun distanceToCentre(square: Square): Int {
        // Twice the distance to the middle of the board, to stay in whole numbers.
        val file = abs(2 * square.file - CENTRE_TWICE)
        val rank = abs(2 * square.rank - CENTRE_TWICE)
        return max(file, rank)
    }

    private const val CAPTURE_BONUS = 100
    private const val CENTRE_TWICE = 7
}

/**
 * Stars for a lesson, by how many tries went wrong or had to start again: none, three stars; up to
 * [TWO_STAR_SLIPS], two; more, one.
 */
public object Stars {
    public const val MAX: Int = 3
    public const val TWO_STAR_SLIPS: Int = 2

    public fun of(slips: Int): Int = when {
        slips == 0 -> MAX
        slips <= TWO_STAR_SLIPS -> 2
        else -> 1
    }
}
