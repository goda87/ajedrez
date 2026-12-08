package com.goda87.ajedrez.engine.bots

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.engine.EngineLine
import com.goda87.ajedrez.engine.EngineScore
import com.goda87.ajedrez.engine.FakeChessEngine
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class BotsTest {
    private fun game(fen: String) = Game.new(Position.fromFen(fen))

    private fun kotlinBot(depth: Int, quiescence: Boolean = false, seed: Int = 1) =
        KotlinBot(BotStrategy.Kotlin(depth, quiescence, noiseCentipawns = 0, blunderChance = 0.0), Random(seed))

    @Test
    fun depthOneTakesAHangingQueen() = runTest {
        // White rook on a1, black queen on a8 undefended.
        val move = kotlinBot(1).chooseMove(game("q6k/8/8/8/8/8/8/R6K w - - 0 1"))
        assertEquals("a1a8", move.uci)
    }

    @Test
    fun depthOneMatesInOne() = runTest {
        val move = kotlinBot(1).chooseMove(game("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1"))
        assertEquals("a1a8", move.uci)
    }

    @Test
    fun depthTwoDoesNotGrabAPoisonedPawn() = runTest {
        // Qxb7?? loses the queen to Rxb7; depth one would take it.
        val fen = "1r4k1/1p3ppp/8/8/8/8/5PPP/1Q4K1 w - - 0 1"
        assertEquals("b1b7", kotlinBot(1).chooseMove(game(fen)).uci)
        assertNotEquals("b1b7", kotlinBot(2).chooseMove(game(fen)).uci)
    }

    @Test
    fun quiescenceSeesTheRecapture() = runTest {
        // Nxe5? Nxe5 loses a knight for a pawn: only capture search sees the recapture at depth one.
        val fen = "4k3/8/2n5/4p3/8/5N2/8/4K3 w - - 0 1"
        assertNotEquals("f3e5", kotlinBot(1, quiescence = true).chooseMove(game(fen)).uci)
    }

    @Test
    fun naiveBotAlwaysPlaysALegalMove() = runTest {
        val bot = KotlinBot(BotStrategy.Kotlin(0, false, 0, 1.0), Random(7))
        var g = Game.new()
        repeat(40) {
            if (g.isOver) return@runTest
            val move = bot.chooseMove(g)
            assertTrue(g.position.isLegal(move))
            g = g.play(move)
        }
    }

    @Test
    fun softmaxWithTinyTemperaturePicksTheBest() {
        val scored = listOf("a" to 10, "b" to 50, "c" to -200)
        repeat(20) { assertEquals("b", Softmax.pick(scored, 0.01, Random(it))) }
    }

    @Test
    fun softmaxWithHighTemperatureSpreadsChoices() {
        val scored = listOf("a" to 10, "b" to 50, "c" to 0)
        val picks = (0 until 200).map { Softmax.pick(scored, 1_000.0, Random(it)) }.toSet()
        assertEquals(setOf("a", "b", "c"), picks)
    }

    @Test
    fun mateScoresOrderSensibly() {
        assertTrue(EngineScore.Mate(1).toCentipawns() > EngineScore.Mate(3).toCentipawns())
        assertTrue(EngineScore.Mate(-5).toCentipawns() > EngineScore.Mate(-1).toCentipawns())
        assertTrue(EngineScore.Mate(-5).toCentipawns() < EngineScore.Centipawns(-900).toCentipawns())
    }

    @Test
    fun sampledBotPicksAmongEngineLines() = runTest {
        val e4 = requireNotNull(Move.parseUci("e2e4"))
        val d4 = requireNotNull(Move.parseUci("d2d4"))
        val engine = FakeChessEngine {
            listOf(
                EngineLine(listOf(e4), EngineScore.Centipawns(40), 6),
                EngineLine(listOf(d4), EngineScore.Centipawns(-500), 6),
            )
        }
        val bot = SampledStockfishBot(engine, BotStrategy.SampledStockfish(6, 2, 10.0, 0.0), Random(3))
        assertEquals(e4, bot.chooseMove(Game.new()))
    }

    @Test
    fun sampledBotDoesNotBlunderInTheOpening() = runTest {
        val e4 = requireNotNull(Move.parseUci("e2e4"))
        val engine = FakeChessEngine { listOf(EngineLine(listOf(e4), EngineScore.Centipawns(40), 6)) }
        val bot = SampledStockfishBot(engine, BotStrategy.SampledStockfish(6, 1, 10.0, blunderChance = 1.0), Random(3))
        assertEquals(e4, bot.chooseMove(Game.new()))
    }

    @Test
    fun catalogIsALadder() {
        val elos = BotCatalog.all.map { it.approxElo }
        assertEquals(elos.sorted(), elos)
        assertEquals(BotCatalog.all.size, BotCatalog.all.map { it.id }.toSet().size)
    }
}
