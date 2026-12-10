package com.goda87.ajedrez.lessons.domain

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest

class LessonTest {
    private fun move(uci: String) = requireNotNull(Move.parseUci(uci))

    private fun square(name: String) = requireNotNull(Square.parse(name))

    /** A way through every step but the ladder mate, whose king fights back (see below). */
    private val solutions = mapOf(
        "rook" to listOf(listOf("d1d6", "d6g6", "g6g2"), listOf("e1e4", "e4b4", "b4b7", "b7b2")),
        "bishop" to listOf(listOf("c1f4", "f4d6", "d6b4")),
        "queen" to listOf(listOf("d1d3", "d3e3", "e3e6", "e6g6", "g6b6")),
        "knight" to listOf(listOf("b1c3", "c3d5", "d5f6")),
        "king" to listOf(listOf("e2d3", "d3c4", "c4c5", "c5d5", "d5e5", "e5f5")),
        "pawn" to listOf(listOf("e4d5"), listOf("e2e4", "e4e5", "e5e6", "e6e7", "e7e8q")),
        "values" to listOf(listOf("d5e6")),
        "check" to listOf(listOf("a1a8"), listOf("e4f6")),
        "checkmate" to listOf(listOf("a1a8"), listOf("h2h8"), listOf("g5f7")),
        "castling" to listOf(listOf("e1g1"), listOf("e1c1")),
        "enpassant" to listOf(listOf("e5d6")),
    )

    @Test
    fun everyStepOfEveryLessonCanBeSolved() {
        assertTrue(LessonCatalog.lessons.size >= 10, "plan 4 asks for 10 lessons")
        LessonCatalog.lessons.filter { it.id != "ladder" }.forEach { lesson ->
            val steps = assertNotNull(solutions[lesson.id], lesson.id)
            assertEquals(lesson.steps.size, steps.size, lesson.id)
            lesson.steps.zip(steps).forEachIndexed { index, (step, moves) ->
                var run = StepRun(step)
                moves.forEachIndexed { i, uci ->
                    val (next, outcome) = run.play(move(uci))
                    val expected = if (i == moves.lastIndex) StepOutcome.DONE else StepOutcome.CONTINUE
                    assertEquals(expected, outcome, "${lesson.id} step ${index + 1}, move $uci")
                    run = next
                }
            }
        }
    }

    @Test
    fun noStepStartsInCheck() {
        // A check on the board would leave only the moves that answer it, and the lesson could not teach its point.
        LessonCatalog.lessons.forEach { lesson ->
            lesson.steps.forEachIndexed { index, step ->
                assertFalse(step.position.isCheck, "${lesson.id} step ${index + 1}")
            }
        }
    }

    @Test
    fun theValuesLessonOffersAChoiceAndOnlyTheQueenIsRight() {
        val step = assertNotNull(LessonCatalog.byId("values")).steps.single()
        assertTrue(step.position.isLegal(move("d5c6")), "the knight can be taken too")
        assertEquals(StepOutcome.WRONG, StepRun(step).play(move("d5c6")).second)
        assertEquals(StepOutcome.DONE, StepRun(step).play(move("d5e6")).second)
    }

    @Test
    fun theLadderMateCanBeWonAgainstTheKingThatFightsBack() {
        var run = StepRun(assertNotNull(LessonCatalog.byId("ladder")).steps.single())
        repeat(run.step.maxMoves) {
            val (next, outcome) = run.play(ladderMove(run.position))
            if (outcome == StepOutcome.DONE) return
            assertEquals(StepOutcome.CONTINUE, outcome)
            run = next
        }
        error("no mate in ${run.step.maxMoves} moves")
    }

    private fun ladderMove(position: Position): Move = LadderPlayer(position).move()

    @Test
    fun aWrongMoveInAOneMoveStepIsRejectedAndTheBoardStays() {
        val step = assertNotNull(LessonCatalog.byId("check")).steps.first()
        val (run, outcome) = StepRun(step).play(move("a1a2"))
        assertEquals(StepOutcome.WRONG, outcome)
        assertEquals(step.position, run.position)
        assertEquals(StepOutcome.WRONG, StepRun(step).play(move("a1h8")).second, "illegal moves too")
    }

    @Test
    fun theOtherSideStandsStillUnlessInCheck() {
        val step = assertNotNull(LessonCatalog.byId("rook")).steps.first()
        val (run, outcome) = StepRun(step).play(move("d1d2"))
        assertEquals(StepOutcome.CONTINUE, outcome)
        assertEquals(Side.WHITE, run.position.sideToMove)
        assertEquals(
            step.position.pieces.filterValues { it.side == Side.BLACK },
            run.position.pieces.filterValues {
                it.side ==
                    Side.BLACK
            },
        )
        // A check makes the king step aside; the pawn stays.
        val lonely = LessonStep("7k/p7/8/8/8/8/8/1R5K w - - 0 1", LessonGoal.CaptureAll, maxMoves = 4)
        val (checked, outcome2) = StepRun(lonely).play(move("b1b8"))
        assertEquals(StepOutcome.CONTINUE, outcome2)
        assertEquals(null, checked.position[square("h8")])
        assertEquals(lonely.position[square("a7")], checked.position[square("a7")])
        // A piece left where the other side can take it, in check, is lost: start again.
        assertEquals(StepOutcome.FAILED, StepRun(step).play(move("d1h1")).second)
    }

    @Test
    fun runningOutOfMovesFailsTheStep() {
        val step = LessonStep("7k/8/3p2p1/8/8/8/6p1/K2R4 w - - 0 1", LessonGoal.CaptureAll, maxMoves = 2)
        val (first, _) = StepRun(step).play(move("d1d2"))
        assertEquals(StepOutcome.FAILED, first.play(move("d2d3")).second)
    }

    @Test
    fun starsGoDownWithSlips() {
        assertEquals(listOf(3, 2, 2, 1), listOf(0, 1, 2, 3).map(Stars::of))
    }

    @Test
    fun finishingKeepsTheBestResult() = runTest {
        val repository = object : LessonProgressRepository {
            override val progress = MutableStateFlow(LessonProgress())

            override suspend fun update(transform: (LessonProgress) -> LessonProgress) {
                progress.value = transform(progress.value)
            }
        }
        val finish = FinishLessonUseCase(repository)
        finish("rook", 2)
        finish("rook", 1)
        finish("bishop", 3)
        assertEquals(mapOf("rook" to 2, "bishop" to 3), repository.progress.value.stars)
    }
}

/**
 * The ladder as a child learns it, pushing the king up the board: one rook cuts the rank below the king, the other
 * checks on the king's rank; a rook the king comes close to moves away along its rank first.
 */
private class LadderPlayer(private val position: Position) {
    private val rookMoves = position.legalMoves.filter { position[it.from]?.type == PieceType.ROOK }
    private val king = position.kingSquare(Side.BLACK)
    private val rooks = position.pieces.filter { (_, piece) ->
        piece.side == Side.WHITE && piece.type == PieceType.ROOK
    }.keys
    private val farFile = if (king.file < BOARD_MIDDLE) LAST_FILE else 0

    fun move(): Move = mate() ?: rescue() ?: climb() ?: rookMoves.first(::safe)

    private fun mate(): Move? = rookMoves.firstOrNull { position.play(it).isCheckmate }

    /** A rook the king touches runs to the far side. */
    private fun rescue(): Move? = rooks.firstOrNull { distance(it) <= 1 }?.let(::slide)

    /** Bring the next rook to its rank: the checker if the cut is in place, else the one that will cut. */
    private fun climb(): Move? {
        val cutter = rooks.firstOrNull { it.rank == king.rank - 1 }
        val mover = rooks.first { it != cutter }
        val targetRank = if (cutter != null) king.rank else king.rank - 1
        val up = rookMoves.firstOrNull { it.from == mover && it.to.file == mover.file && it.to.rank == targetRank }
        return up?.takeIf { safe(it) && abs(mover.file - king.file) > 1 } ?: slide(mover)
    }

    private fun slide(rook: Square): Move? =
        rookMoves.firstOrNull { it.from == rook && it.to.rank == rook.rank && it.to.file == farFile && safe(it) }

    private fun distance(square: Square) = maxOf(abs(square.file - king.file), abs(square.rank - king.rank))

    private fun safe(move: Move) = distance(move.to) > 1

    private companion object {
        const val BOARD_MIDDLE = 4
        const val LAST_FILE = 7
    }
}
