package com.goda87.ajedrez.review.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.coach.GameAnalysis
import com.goda87.ajedrez.coach.GameAnalyzer
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.MoveVerdict
import com.goda87.ajedrez.coach.PositionEvaluator
import com.goda87.ajedrez.engine.ChessEngine
import com.goda87.ajedrez.engine.EngineLine
import com.goda87.ajedrez.engine.EngineScore
import com.goda87.ajedrez.engine.SearchLimits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class GameReviewTest {
    private val game = listOf("e4", "e5", "Nf3", "Nc6").fold(Game.new()) { g, san -> g.playSan(san) }

    @Test
    fun analysesOnceAndThenServesTheCache() = runTest {
        val engine = CountingEngine()
        val repository = FakeReviewRepository()
        val analyse = AnalyseGameUseCase(repository, GameAnalyzer(PositionEvaluator(engine)))

        val first = analyse("key", game).toList()
        assertEquals(AnalysisProgress.Running(0, 5), first.first())
        assertEquals(AnalysisProgress.Running(5, 5), first[first.lastIndex - 1])
        val done = assertIs<AnalysisProgress.Done>(first.last())
        assertEquals(4, done.analysis.verdicts.size)
        assertEquals(done.analysis, repository.saved["key"])
        assertEquals(5, engine.searches)

        val second = analyse("key", game).toList()
        assertEquals(listOf<AnalysisProgress>(AnalysisProgress.Done(done.analysis)), second)
        assertEquals(5, engine.searches)
    }

    @Test
    fun aCachedAnalysisOfAnotherLengthIsRedone() = runTest {
        val repository = FakeReviewRepository()
        repository.saved["key"] = GameAnalysis(Side.WHITE, emptyList())
        val analyse = AnalyseGameUseCase(repository, GameAnalyzer(PositionEvaluator(CountingEngine())))
        val done = assertIs<AnalysisProgress.Done>(analyse("key", game).toList().last())
        assertEquals(4, done.analysis.verdicts.size)
    }

    @Test
    fun keyMomentsAreTheCostliestSlipsOfTheChosenSidesInPlayOrder() {
        val classes = listOf(
            MoveClass.BLUNDER to 40.0, // white
            MoveClass.MISTAKE to 25.0, // black
            MoveClass.INACCURACY to 12.0, // white
            MoveClass.GOOD to 3.0, // black
            MoveClass.MISSED_WIN to 30.0, // white
            MoveClass.BEST to 0.0, // black
            MoveClass.MISTAKE to 22.0, // white
            MoveClass.BLUNDER to 60.0, // black
        )
        val analysis = GameAnalysis(Side.WHITE, classes.map { (c, loss) -> verdict(c, loss) })
        assertEquals(listOf(0, 4, 6), KeyMoments.of(analysis, setOf(Side.WHITE)))
        assertEquals(listOf(1, 7), KeyMoments.of(analysis, setOf(Side.BLACK)))
        assertEquals(listOf(0, 4, 7), KeyMoments.of(analysis, Side.entries.toSet()))
        assertEquals(emptyList(), KeyMoments.of(analysis, emptySet()))
    }

    @Test
    fun onlyExcellentOrBetterSolvesAMoment() {
        assertTrue(verdict(MoveClass.BEST, 0.0).solvesMoment)
        assertTrue(verdict(MoveClass.BRILLIANT, 0.0).solvesMoment)
        assertTrue(verdict(MoveClass.EXCELLENT, 1.0).solvesMoment)
        assertFalse(verdict(MoveClass.GOOD, 4.0).solvesMoment)
        assertFalse(verdict(MoveClass.MISSED_WIN, 15.0).solvesMoment)
    }

    private fun verdict(classification: MoveClass, loss: Double) =
        MoveVerdict(requireNotNull(Move.parseUci("e2e4")), classification, null, 60.0, 60.0 - loss)
}

class FakeReviewRepository : ReviewRepository {
    val saved = mutableMapOf<String, GameAnalysis>()

    override suspend fun cached(gameKey: String): GameAnalysis? = saved[gameKey]

    override suspend fun save(gameKey: String, analysis: GameAnalysis) {
        saved[gameKey] = analysis
    }
}

/** Every position scores 0 with its first legal move; counts the searches. */
class CountingEngine : ChessEngine {
    var searches = 0

    override suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int?): Move = error("not used")

    override suspend fun analyse(position: Position, limits: SearchLimits, lines: Int): List<EngineLine> {
        searches++
        return listOf(EngineLine(listOf(position.legalMoves.first()), EngineScore.Centipawns(0), depth = 12))
    }
}
