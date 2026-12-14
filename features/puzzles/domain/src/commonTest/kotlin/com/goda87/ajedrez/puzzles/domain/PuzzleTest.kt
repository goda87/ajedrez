package com.goda87.ajedrez.puzzles.domain

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Real puzzles from the bundled pack. */
internal object Samples {
    const val MATE_IN_1 = "39c5s\t3q3k/2n1r2p/3Q2pP/3P4/7r/1N1N4/PPP5/2KR1R2 b - - 0 41\td8d6 f1f8\t400\tmateIn1"
    const val MATE_IN_2 = "7rWwx\tQ2qk3/5p2/4p2p/2B2np1/PP6/8/5PPP/6K1 w - - 2 38\ta8e4 d8d1 e4e1 d1e1\t400\tmateIn2"
    const val FORK = "AQcMH\t4k3/5p2/p3p1p1/1p1bPN2/5PNP/8/1K6/8 b - - 0 50\te6f5 g4f6 e8e7 f6d5\t429\tfork"
    val BOOK = PuzzleBook.parse("# header\n$MATE_IN_1\n$MATE_IN_2\n$FORK\nbroken line\n")
}

class PuzzleTest {
    private fun move(uci: String) = requireNotNull(Move.parseUci(uci))

    @Test
    fun parsesThePackAndSkipsCommentsAndJunk() {
        assertEquals(3, Samples.BOOK.puzzles.size)
        val fork = assertNotNull(Samples.BOOK.byId("AQcMH"))
        assertEquals(429, fork.rating)
        assertEquals(setOf(PuzzleTheme.FORK), fork.themes)
        assertEquals(Side.WHITE, fork.solver)
        assertNull(Samples.BOOK.byId("nope"))
    }

    @Test
    fun aMateInOneIsSolvedWithTheMate() {
        val attempt = PuzzleAttempt(assertNotNull(Samples.BOOK.byId("39c5s")))
        assertEquals(move("f1f8"), attempt.expected)
        val (solved, step) = attempt.play(move("f1f8"))
        assertEquals(PuzzleStep.SOLVED, step)
        assertTrue(solved.isSolved)
        assertTrue(solved.isClean)
    }

    @Test
    fun aRightMoveIsAnsweredAndAWrongOneCountsAsAMistake() {
        val attempt = PuzzleAttempt(assertNotNull(Samples.BOOK.byId("AQcMH")))
        val (wrong, wrongStep) = attempt.play(move("g4h6"))
        assertEquals(PuzzleStep.WRONG, wrongStep)
        assertEquals(attempt.position, wrong.position)
        assertEquals(1, wrong.mistakes)

        val (afterFork, step) = wrong.play(move("g4f6"))
        assertEquals(PuzzleStep.CORRECT, step)
        assertEquals(3, afterFork.ply, "the opponent answered Ke7")
        assertEquals(move("f6d5"), afterFork.expected)
        val (solved, last) = afterFork.play(move("f6d5"))
        assertEquals(PuzzleStep.SOLVED, last)
        assertFalse(solved.isClean, "one mistake on the way")
    }

    @Test
    fun anyCheckmateSolvesThePuzzle() {
        // After 1... a6, both Rc8# and Rd8# mate on the back rank; the pack stores Rc8#.
        val puzzle = PuzzleBook.parse("x\t6k1/p4ppp/8/8/8/8/8/2RR2K1 b - - 0 1\ta7a6 c1c8\t500\tbackRankMate")
            .puzzles.single()
        val (other, solved) = PuzzleAttempt(puzzle).play(move("d1d8"))
        assertEquals(PuzzleStep.SOLVED, solved)
        // The board keeps the child's mate, not the stored one.
        assertEquals(listOf(move("a7a6"), move("d1d8")), other.played)
        assertEquals(PuzzleAttempt(puzzle).position.play(move("d1d8")), other.position)
        assertEquals(PuzzleStep.WRONG, PuzzleAttempt(puzzle).play(move("d1d7")).second)
        // A longer puzzle: right moves are answered until the last one.
        val mateInTwo = PuzzleAttempt(assertNotNull(Samples.BOOK.byId("7rWwx")))
        val (afterCheck, step) = mateInTwo.play(move("d8d1"))
        assertEquals(PuzzleStep.CORRECT, step)
        assertEquals(PuzzleStep.SOLVED, afterCheck.play(move("d1e1")).second)
    }

    /** A mate found before the stored line's last move ends the puzzle there; the rest of the line never happened. */
    @Test
    fun anEarlierMateInALongerPuzzleSolvesItWhereItWasPlayed() {
        // The stored line is 2. Rc7 a5 3. Rd8#, but Rd8# mates at once.
        val puzzle = PuzzleBook.parse("x\t6k1/p4ppp/8/8/8/8/8/2RR2K1 b - - 0 1\ta7a6 c1c7 a6a5 d1d8\t600\tbackRankMate")
            .puzzles.single()
        val (early, step) = PuzzleAttempt(puzzle).play(move("d1d8"))
        assertEquals(PuzzleStep.SOLVED, step)
        assertTrue(early.isSolved)
        assertTrue(early.isClean)
        assertNull(early.expected)
        assertEquals(listOf(move("a7a6"), move("d1d8")), early.played)
        assertEquals(2, early.ply)
        assertTrue(early.position.isCheckmate)
    }

    @Test
    fun theRatingGoesUpWhenSolvedAndDownWhenNot() {
        val start = PuzzleRating()
        val up = start.after(600, solved = true)
        val down = start.after(600, solved = false)
        assertTrue(up.rating > start.rating && down.rating < start.rating)
        assertTrue(up.deviation < start.deviation)
        // Beating an easy puzzle gains less than beating a hard one.
        assertTrue(start.after(400, true).rating - start.rating < start.after(900, true).rating - start.rating)
        // Many results later, the steps are small.
        val settled = (1..60).fold(start) { r, i -> r.after(700, solved = i % 2 == 0) }
        assertTrue(settled.deviation <= 80.0)
        assertTrue(kotlin.math.abs(settled.after(700, true).rating - settled.rating) < 20)
    }

    @Test
    fun thePickerPrefersTheRightLevelAndUnseenPuzzles() {
        val book = Samples.BOOK
        assertEquals("AQcMH", PuzzlePicker.near(book, 500, emptyList(), random = Random(1))?.id)
        assertEquals("AQcMH", PuzzlePicker.near(book, 900, emptyList(), PuzzleTheme.FORK)?.id)
        val unseen = PuzzlePicker.near(book, 400, listOf("39c5s"), PuzzleTheme.MATE_IN_1)
        assertEquals("39c5s", unseen?.id, "with nothing else of the theme, a seen one comes back")
        val notSeen = (1..20).map { PuzzlePicker.near(book, 400, listOf("39c5s"), random = Random(it))?.id }.toSet()
        assertTrue("39c5s" !in notSeen)
        assertNull(PuzzlePicker.near(PuzzleBook.EMPTY, 400, emptyList()))
        assertEquals(480, PuzzlePicker.streakTarget(2))
    }
}
