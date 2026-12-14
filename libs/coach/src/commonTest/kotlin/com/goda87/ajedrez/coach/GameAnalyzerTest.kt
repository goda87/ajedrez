package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.engine.ChessEngine
import com.goda87.ajedrez.engine.EngineLine
import com.goda87.ajedrez.engine.SearchLimits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class GameAnalyzerTest {
    /** Likes the first legal move it is told about, scored even; records what it was asked. */
    private class ScriptedEngine(private val best: Map<String, String>) : ChessEngine {
        val analysed = mutableListOf<Position>()

        override suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int?): Move = error("not used")

        override suspend fun analyse(position: Position, limits: SearchLimits, lines: Int): List<EngineLine> {
            analysed += position
            val uci = best[position.fen] ?: position.legalMoves.first().uci
            return listOf(line(position, cp(0), uci))
        }
    }

    private val foolsMate = listOf("f3", "e5", "g4", "Qh4#").fold(Game.new()) { g, m -> g.playSan(m) }

    @Test
    fun eachPositionIsAnalysedOnceAndOnlyOnceAcrossReviews() = runTest {
        val engine = ScriptedEngine(emptyMap())
        val analyzer = GameAnalyzer(PositionEvaluator(engine))
        val progress = mutableListOf<Pair<Int, Int>>()

        val analysis = analyzer.analyse(foolsMate) { done, total -> progress += done to total }

        // Five positions, but the last one is mate: the engine is not needed there.
        assertEquals(4, engine.analysed.size)
        assertEquals((1..5).map { it to 5 }, progress)
        assertEquals(4, analysis.verdicts.size)

        analyzer.analyse(foolsMate)
        assertEquals(4, engine.analysed.size)
    }

    @Test
    fun theMatingMoveWinsAndEachSideHasItsOwnAccuracy() = runTest {
        val beforeMate = foolsMate.positions[3]
        val engine = ScriptedEngine(mapOf(beforeMate.fen to "d8h4"))
        val analysis = GameAnalyzer(PositionEvaluator(engine)).analyse(foolsMate)

        val mate = analysis.verdicts.last()
        assertEquals(MoveClass.BEST, mate.classification)
        assertEquals(100.0, mate.winAfter)
        assertEquals(Side.BLACK, analysis.moverOf(3))
        assertEquals(2, analysis.verdictsOf(Side.WHITE).size)
        assertEquals(setOf(Side.WHITE, Side.BLACK), Side.entries.filter { analysis.accuracyOf(it) != null }.toSet())
    }

    @Test
    fun anEmptyAnswerFromTheEngineIsAskedAgainNextTime() = runTest {
        var calls = 0
        val engine = object : ChessEngine {
            override suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int?): Move = error("not used")

            override suspend fun analyse(position: Position, limits: SearchLimits, lines: Int): List<EngineLine> {
                calls++
                return if (calls == 1) emptyList() else ScriptedEngine(emptyMap()).analyse(position, limits, lines)
            }
        }
        val evaluator = PositionEvaluator(engine)
        assertTrue(evaluator.evaluate(Position.START).lines.isEmpty())
        assertTrue(evaluator.evaluate(Position.START).lines.isNotEmpty())
        assertEquals(2, calls)
    }

    @Test
    fun aSingleMoveCanBeClassifiedDuringAGame() = runTest {
        val start = Position.START
        val engine = ScriptedEngine(mapOf(start.fen to "e2e4"))
        val verdict = GameAnalyzer(PositionEvaluator(engine)).classify(start, move("e2e4"))
        assertEquals(MoveClass.BEST, verdict.classification)
    }
}
