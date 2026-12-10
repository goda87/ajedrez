package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.engine.NativeStockfishBackend
import com.goda87.ajedrez.engine.SearchLimits
import com.goda87.ajedrez.engine.StockfishChessEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** The thresholds against the real Stockfish, on mistakes a child really makes. */
class RealEngineCoachTest {
    private val engine = StockfishChessEngine(NativeStockfishBackend(Dispatchers.IO), Dispatchers.Default)

    @Test
    fun defendingAgainstScholarsMateTheWrongWayIsABlunderAndTheMateIsBest() = runBlocking {
        val game = listOf("e4", "e5", "Bc4", "Nc6", "Qh5", "Nf6", "Qxf7#").fold(Game.new()) { g, m -> g.playSan(m) }
        val analysis = GameAnalyzer(PositionEvaluator(engine)).analyse(game)
        val classes = analysis.verdicts.map { it.classification }

        assertEquals(MoveClass.BLUNDER, classes[5], "3... Nf6?? allows mate: $classes")
        assertEquals(MoveClass.BEST, classes[6], "4. Qxf7#: $classes")
        assertTrue(classes.take(5).none { it >= MoveClass.MISTAKE }, "the opening moves are fine: $classes")
    }

    @Test
    fun hangingTheQueenIsABlunder() = runBlocking {
        // 1. e4 e5 2. Qh5 Nc6 3. Qxe5+?? Nxe5: the queen takes a defended pawn.
        val game = listOf("e4", "e5", "Qh5", "Nc6").fold(Game.new()) { g, m -> g.playSan(m) }
        val verdict = GameAnalyzer(PositionEvaluator(engine)).classify(game.position, game.position.parseSan("Qxe5+"))
        assertEquals(MoveClass.BLUNDER, verdict.classification)
        assertTrue(verdict.loss > CoachThresholds().mistake, "loss ${verdict.loss}")
    }

    /** Not an assertion on speed (CI machines vary): it prints the cost of reviewing a 40-move game. */
    @Test
    fun reviewOfAFortyMoveGame() = runBlocking {
        var game = Game.new()
        while (game.moves.size < 80 && !game.isOver) {
            game = game.play(engine.bestMove(game, SearchLimits(moveTimeMillis = 20), elo = 1400))
        }
        lateinit var analysis: GameAnalysis
        val time = measureTime { analysis = GameAnalyzer(PositionEvaluator(engine)).analyse(game) }
        val counts = analysis.verdicts.groupingBy { it.classification }.eachCount()
        println("Reviewed ${game.moves.size} plies in $time: $counts")
        // The rare classes deserve a look when tuning the thresholds.
        analysis.verdicts.forEachIndexed { i, v ->
            if (v.classification == MoveClass.BRILLIANT || v.classification == MoveClass.MISSED_WIN) {
                val swing = "${v.winBefore.toInt()} -> ${v.winAfter.toInt()}"
                println("  ply ${i + 1} ${game.sanMoves[i]} ${v.classification} ($swing) in ${game.positions[i].fen}")
            }
        }
        assertEquals(game.moves.size, analysis.verdicts.size)
    }
}
