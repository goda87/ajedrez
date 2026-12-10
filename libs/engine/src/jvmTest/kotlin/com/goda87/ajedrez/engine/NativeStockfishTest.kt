package com.goda87.ajedrez.engine

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.engine.bots.BotCatalog
import com.goda87.ajedrez.engine.bots.BotFactory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

/** Against the real Stockfish JNI library: the desktop app runs exactly this. */
class NativeStockfishTest {
    private val engine = StockfishChessEngine(NativeStockfishBackend(Dispatchers.IO), Dispatchers.Default)

    @Test
    fun findsMateInOne() = runBlocking {
        val lines = engine.analyse(Position.fromFen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1"), SearchLimits(depth = 8), 3)
        assertEquals("a1a8", lines.first().firstMove.uci)
        assertEquals(EngineScore.Mate(1), lines.first().score)
        assertEquals(3, lines.size)
    }

    @Test
    fun weakenedEngineStillPlaysLegalMoves() = runBlocking {
        var game = Game.new()
        repeat(6) {
            val move = engine.bestMove(game, SearchLimits(moveTimeMillis = 50), elo = 1320)
            assertTrue(game.position.isLegal(move))
            game = game.play(move)
        }
    }

    @Test
    fun cancelledInfiniteSearchFreesTheEngine() = runBlocking {
        val search = async { engine.analyse(Position.START, SearchLimits(depth = 99)) }
        delay(200)
        search.cancel()
        search.join()
        val move = engine.bestMove(Game.new(), SearchLimits(depth = 4))
        assertTrue(Position.START.isLegal(move))
    }

    @Test
    fun everyBotOfTheCatalogPlays() = runBlocking {
        val factory = BotFactory(engine, Dispatchers.Default)
        for (profile in BotCatalog.all) {
            val bot = factory.create(profile.strategy, Random(1))
            val game = Game.new().playSan("e4")
            assertTrue(game.position.isLegal(bot.chooseMove(game)), profile.id)
        }
    }
}
