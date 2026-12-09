package com.goda87.ajedrez.arena

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.engine.ChessEngine
import com.goda87.ajedrez.engine.EngineLine
import com.goda87.ajedrez.engine.SearchLimits
import com.goda87.ajedrez.engine.bots.BotFactory
import com.goda87.ajedrez.engine.bots.ChessBot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class ArenaTest {
    private fun games(white: String, black: String, whiteScore: Double, count: Int) =
        List(count) { GameRecord(white, black, whiteScore, plies = 40) }

    @Test
    fun equalResultsGiveEqualRatingsAtTheAnchor() {
        val elo = fitElo(games("a", "b", 1.0, 10) + games("b", "a", 1.0, 10), anchor = "a", anchorElo = 1_320.0)
        assertEquals(1_320.0, elo.getValue("a"), 0.001)
        assertEquals(1_320.0, elo.getValue("b"), 0.001)
    }

    @Test
    fun aThreeToOneScoreIsAboutTwoHundredPoints() {
        // 75 % ⇔ 400·log10(3) ≈ 191 points.
        val records = games("strong", "weak", 1.0, 300) + games("strong", "weak", 0.0, 100)
        val elo = fitElo(records, anchor = "weak", anchorElo = 0.0, priorDraws = 0.0)
        assertEquals(191.0, elo.getValue("strong"), 1.0)
        assertEquals(191.0, headToHead(records, "strong", "weak").eloDifference, 1.0)
    }

    @Test
    fun ratingsChainThroughCommonOpponents() {
        // a beats b 75 %, b beats c 75 %: a is about twice the gap above c without ever meeting it.
        val records = games("a", "b", 1.0, 300) + games("a", "b", 0.0, 100) +
            games("b", "c", 1.0, 300) + games("b", "c", 0.0, 100)
        val elo = fitElo(records, anchor = "c", anchorElo = 0.0, priorDraws = 0.0)
        assertEquals(382.0, elo.getValue("a"), 2.0)
    }

    @Test
    fun aPerfectScoreStaysFinite() {
        val elo = fitElo(games("a", "b", 1.0, 10), anchor = "b", anchorElo = 0.0)
        assertTrue(elo.getValue("a").isFinite() && elo.getValue("a") > 0)
    }

    @Test
    fun headToHeadCountsBothColours() {
        val records = games("a", "b", 1.0, 2) + games("b", "a", 0.5, 2) + games("a", "c", 0.0, 5)
        val h2h = headToHead(records, "a", "b")
        assertEquals(4, h2h.games)
        assertEquals(0.75, h2h.score)
    }

    @Test
    fun recordsSurviveTheirFileFormat() {
        val record = GameRecord("ant", "sf1320", 0.5, 123)
        assertEquals(record, GameRecord.parse(record.toLine()))
        assertEquals(null, GameRecord.parse("garbage"))
    }

    @Test
    fun longGamesAreAdjudicatedADraw() = runBlocking {
        val factory = BotFactory(NoEngine, Dispatchers.Default)
        val ant = Players.require("ant")
        val game = playGame(factory.create(ant, Random(1)), factory.create(ant, Random(2)), maxPlies = 6)
        assertEquals(6, game.moves.size)
        assertEquals(0.5, game.whiteScore)
    }

    @Test
    fun aGameIsPlayedToTheEnd() = runBlocking {
        val foolsMate = listOf("f2f3", "e7e5", "g2g4", "d8h4").map { requireNotNull(Move.parseUci(it)) }
        val scripted = ChessBot { game -> foolsMate[game.moves.size] }
        val game = playGame(scripted, scripted)
        assertTrue(game.isOver)
        assertEquals(0.0, game.whiteScore)
    }

    @Test
    fun everyCalibrationPlayerExists() {
        Players.calibrationPairs.flatMap { listOf(it.first, it.second) }.forEach { Players.require(it) }
        assertTrue(Players.ANCHOR in Players.strategies)
    }

    /** The Kotlin bots never call the engine. */
    private object NoEngine : ChessEngine {
        override suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int?): Move = error("unused")

        override suspend fun analyse(position: Position, limits: SearchLimits, lines: Int): List<EngineLine> =
            error("unused")
    }
}
