package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.engine.EngineLine
import com.goda87.ajedrez.engine.EngineScore
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MoveClassifierTest {
    private val start = Position.START
    private val e4 = move("e2e4")
    private val d4 = move("d2d4")

    /** The start position, where the engine prefers d4 and scores it [cp] for white. */
    private fun startEval(cp: Int = 0) = PositionEval(start, listOf(line(start, cp(cp), "d2d4")))

    /** After 1. e4, scored [cpForBlack] from black's view (black is to move). */
    private fun afterE4(
        cpForBlack: Int,
    ) = start.play(e4).let { PositionEval(it, listOf(line(it, cp(cpForBlack), "e7e5"))) }

    @Test
    fun theEnginesMoveIsBest() {
        val afterD4 = start.play(d4).let { PositionEval(it, listOf(line(it, cp(0), "d7d5"))) }
        val verdict = MoveClassifier.classify(startEval(), d4, afterD4)
        assertEquals(MoveClass.BEST, verdict.classification)
        assertEquals(d4, verdict.bestMove)
        assertEquals(0.0, verdict.loss)
        assertTrue(verdict.accuracy > 99.9)
    }

    @Test
    fun otherMovesAreGradedByTheDropInWinningChances() {
        // Centipawns for black after 1. e4, from an even position: losses of about 1, 4, 8, 15 and 31 points.
        val expected = listOf(
            11 to MoveClass.EXCELLENT,
            43 to MoveClass.GOOD,
            88 to MoveClass.INACCURACY,
            170 to MoveClass.MISTAKE,
            390 to MoveClass.BLUNDER,
        )
        for ((cpForBlack, classification) in expected) {
            assertEquals(classification, MoveClassifier.classify(startEval(), e4, afterE4(cpForBlack)).classification)
        }
    }

    @Test
    fun aMoveThatImprovesOnTheEnginesScoreLosesNothing() {
        val verdict = MoveClassifier.classify(startEval(), e4, afterE4(-30))
        assertEquals(0.0, verdict.loss)
        assertEquals(MoveClass.EXCELLENT, verdict.classification)
    }

    @Test
    fun accuracyFollowsLichessFormula() {
        assertEquals(100.0, Accuracy.of(0.0), 0.01)
        assertTrue(abs(Accuracy.of(10.0) - 63.4) < 0.5)
        assertEquals(0.0, Accuracy.of(100.0))
    }

    @Test
    fun lettingAMateGoWhileStillFineIsAMissedWin() {
        val before = PositionEval(start, listOf(line(start, EngineScore.Mate(2), "d2d4")))
        assertEquals(MoveClass.MISSED_WIN, MoveClassifier.classify(before, e4, afterE4(-50)).classification)
    }

    @Test
    fun lettingAMateGoIntoALostPositionIsABlunder() {
        val before = PositionEval(start, listOf(line(start, EngineScore.Mate(2), "d2d4")))
        assertEquals(MoveClass.BLUNDER, MoveClassifier.classify(before, e4, afterE4(500)).classification)
    }

    @Test
    fun anotherWinningMoveIsNotAMissedWin() {
        val before = PositionEval(start, listOf(line(start, cp(600), "d2d4")))
        assertEquals(MoveClass.EXCELLENT, MoveClassifier.classify(before, e4, afterE4(-590)).classification)
    }

    @Test
    fun aSmallDropFromAWinningPositionIsNotAMissedWin() {
        // +3.5 down to +2.5: still clearly better, so only an inaccuracy.
        val before = PositionEval(start, listOf(line(start, cp(350), "d2d4")))
        assertEquals(MoveClass.INACCURACY, MoveClassifier.classify(before, e4, afterE4(-250)).classification)
    }

    @Test
    fun aSacrificeInALostPositionIsNotBrilliant() {
        val before = backRank().let { PositionEval(it.position, listOf(it.lines.first().copy(score = cp(-900)))) }
        val after = before.position.play(move("e2e8")).let {
            PositionEval(it, listOf(line(it, cp(900), "a8e8", "e1e8")))
        }
        assertEquals(MoveClass.BEST, MoveClassifier.classify(before, move("e2e8"), after).classification)
    }

    @Test
    fun anExchangeWithAnInBetweenCaptureIsNotASacrifice() {
        // 1. Qxd7+ Rxd2 (in between) 2. Qxd2: the material comes back on the third ply.
        val position = Position.fromFen("3rk3/3q4/8/8/8/8/3Q4/3RK3 w - - 0 1")
        val before = PositionEval(position, listOf(line(position, cp(0), "d2d7")))
        val after = position.play(move("d2d7")).let {
            PositionEval(it, listOf(line(it, cp(0), "d8d7", "d1d7", "e8d7")))
        }
        assertEquals(MoveClass.BEST, MoveClassifier.classify(before, move("d2d7"), after).classification)
    }

    @Test
    fun theOnlyMateBySacrificingTheQueenIsBrilliant() {
        // 1. Qe8+ Rxe8 2. Rxe8#: the queen is given up for a back-rank mate.
        val before = backRank()
        val after = before.position.play(move("e2e8")).let {
            PositionEval(it, listOf(line(it, EngineScore.Mate(-1), "a8e8", "e1e8")))
        }
        assertEquals(MoveClass.BRILLIANT, MoveClassifier.classify(before, move("e2e8"), after).classification)
    }

    @Test
    fun aSacrificeIsNotBrilliantWhenAnotherMoveMatesToo() {
        val position = backRank().position
        val before = PositionEval(
            position,
            listOf(
                line(position, EngineScore.Mate(2), "e2e8", "a8e8", "e1e8"),
                line(position, EngineScore.Mate(3), "h2h3"),
            ),
        )
        val after = position.play(move("e2e8")).let {
            PositionEval(it, listOf(line(it, EngineScore.Mate(-1), "a8e8", "e1e8")))
        }
        assertEquals(MoveClass.BEST, MoveClassifier.classify(before, move("e2e8"), after).classification)
    }

    @Test
    fun aPlainExchangeIsNotASacrifice() {
        // 1. Qxd8+ Rxd8: queens off, nothing given up.
        val position = Position.fromFen("3rk3/3q4/8/8/8/8/3Q4/3RK3 w - - 0 1")
        val before = PositionEval(position, listOf(line(position, cp(0), "d2d7")))
        val after = position.play(move("d2d7")).let { PositionEval(it, listOf(line(it, cp(0), "d8d7", "d1d7"))) }
        assertEquals(MoveClass.BEST, MoveClassifier.classify(before, move("d2d7"), after).classification)
    }

    @Test
    fun matedAndStalematedPositionsNeedNoEngine() {
        val mated = Position.fromFen("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3")
        assertEquals(0.0, PositionEval(mated, emptyList()).winForSideToMove)
        val stalemate = Position.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertEquals(50.0, PositionEval(stalemate, emptyList()).winForSideToMove)
    }

    private fun backRank(): PositionEval {
        val position = Position.fromFen("r5k1/5ppp/8/8/8/8/4QPPP/4R1K1 w - - 0 1")
        return PositionEval(position, listOf(line(position, EngineScore.Mate(2), "e2e8", "a8e8", "e1e8")))
    }
}

internal fun move(uci: String): Move = requireNotNull(Move.parseUci(uci))

internal fun cp(value: Int): EngineScore = EngineScore.Centipawns(value)

/** A line from [position]; the moves must be legal there, so tests cannot describe impossible analyses. */
internal fun line(position: Position, score: EngineScore, vararg uci: String): EngineLine {
    var current = position
    val moves = uci.map {
        move(it).also { m ->
            require(current.isLegal(m)) { "$m in ${current.fen}" }
            current =
                current.play(m)
        }
    }
    return EngineLine(moves, score, depth = 12)
}
