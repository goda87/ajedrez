package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.engine.ChessEngine
import com.goda87.ajedrez.engine.EngineLine
import com.goda87.ajedrez.engine.SearchLimits
import com.goda87.ajedrez.engine.bots.BotCatalog
import com.goda87.ajedrez.engine.bots.BotFactory
import com.goda87.ajedrez.logging.NoOpLogger
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class EngineBotPlayerTest {
    private object BrokenEngine : ChessEngine {
        override suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int?): Move = error("engine crashed")

        override suspend fun analyse(position: Position, limits: SearchLimits, lines: Int): List<EngineLine> =
            error("engine crashed")
    }

    private fun TestScope.player() = EngineBotPlayer(
        BotFactory(BrokenEngine, StandardTestDispatcher(testScheduler)),
        NoOpLogger,
    ).apply {
        random = Random(1)
        timeSource = testScheduler.timeSource
    }

    @Test
    fun listsTheWholeLadder() = runTest {
        assertEquals(BotCatalog.all.map { it.id }, player().bots.map { it.id })
    }

    @Test
    fun takesAtLeastTheProfileThinkTime() = runTest {
        val move = player().chooseMove("ant", Game.new())
        assertTrue(Position.START.isLegal(move))
        assertTrue(testScheduler.currentTime >= requireNotNull(BotCatalog.byId("ant")).thinkTimeMillis.first)
    }

    @Test
    fun fallsBackToTheSimplestBotWhenTheEngineFails() = runTest {
        val move = player().chooseMove("robot", Game.new())
        assertTrue(Position.START.isLegal(move))
    }

    @Test
    fun unknownBotStillPlays() = runTest {
        assertTrue(Position.START.isLegal(player().chooseMove("no-such-bot", Game.new())))
    }
}
