package com.goda87.ajedrez.puzzlepack

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SelectionTest {
    // Real rows from the Lichess database.
    private val mateInOne = "0000H,r4rk1/pp3ppp/8/2bqp2b/3N4/P2Bn2P/1PPN1P2/R1BQ1RK1 w - - 1 15,d1h5 d5g2,916,78,100," +
        "1270,mate mateIn1 middlegame oneMove,https://lichess.org/game/EwHRkfas#29,French_Defense,"
    private val tooHard = "00008,r6k/pp2r2p/4Rp1Q/3p4/8/1N1P2R1/PqP2bPP/7K b - - 0 24,f2g3 e6e7 b2b1 b3c1 b1c1 h6c1," +
        "1866,76,95,10675,crushing hangingPiece long middlegame,https://lichess.org/game/787zsVup/black#48,,"

    private fun puzzle(line: String) = requireNotNull(LichessPuzzle.parse(line))

    @Test
    fun parsesARowAndSkipsTheHeader() {
        val puzzle = puzzle(mateInOne)
        assertEquals("0000H", puzzle.id)
        assertEquals(listOf("d1h5", "d5g2"), puzzle.moves)
        assertEquals(916, puzzle.rating)
        assertTrue("mateIn1" in puzzle.themes)
        assertNull(LichessPuzzle.parse("PuzzleId,FEN,Moves,Rating,RatingDeviation,Popularity,NbPlays,Themes,GameUrl"))
    }

    @Test
    fun keepsEasyPopularShortTacticsOnly() {
        val rules = PackRules()
        assertTrue(rules.accepts(puzzle(mateInOne)))
        assertFalse(rules.accepts(puzzle(tooHard)))
        assertFalse(rules.accepts(puzzle(mateInOne).copy(popularity = 50)))
        assertFalse(rules.accepts(puzzle(mateInOne).copy(themes = setOf("endgame", "short"))))
    }

    @Test
    fun checksEveryMoveWithTheRules() {
        assertTrue(isPlayable(puzzle(mateInOne)))
        assertFalse(isPlayable(puzzle(mateInOne).copy(moves = listOf("d1h5", "d5d1"))))
        assertFalse(isPlayable(puzzle(mateInOne).copy(fen = "not a fen")))
    }

    @Test
    fun takesTheMostPopularOfEachBandInRatingOrder() {
        val base = puzzle(mateInOne)
        val puzzles = listOf(
            base.copy(id = "a", rating = 905, popularity = 90),
            base.copy(id = "b", rating = 950, popularity = 99),
            base.copy(id = "c", rating = 990, popularity = 95),
            base.copy(id = "d", rating = 1210, popularity = 86),
        )
        val pack = select(puzzles.asSequence(), PackRules(perBand = 2))
        assertEquals(listOf("c", "b", "d").sorted(), pack.map { it.id }.sorted())
        assertEquals(listOf("b", "c", "d"), pack.map { it.id })
    }

    @Test
    fun packLinesKeepOnlyTheKidThemes() {
        assertEquals(
            "0000H\tr4rk1/pp3ppp/8/2bqp2b/3N4/P2Bn2P/1PPN1P2/R1BQ1RK1 w - - 1 15\td1h5 d5g2\t916\tmateIn1",
            packLine(puzzle(mateInOne)),
        )
    }
}
