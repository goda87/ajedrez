package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class BotResultsTest {
    private val results = FakeBotResults()

    /** Fool's mate: Black mates on move 2. */
    private val blackMates = listOf("f3", "e5", "g4", "Qh4#").fold(Game.new()) { g, m -> g.playSan(m) }

    private fun againstAnt(game: Game, humanSide: Side) =
        FakeLocalGameRepository(LocalGame(game, opponent = Opponent.Bot("ant", humanSide.opposite)))

    @Test
    fun aWinIsCountedOnce() = runTest {
        val repo = againstAnt(blackMates, humanSide = Side.BLACK)
        assertTrue(repo.current.value.hasUncountedResult)
        val record = RecordBotResultUseCase(repo, results)
        record()
        record()
        assertEquals(mapOf("ant" to BotRecord(wins = 1)), results.records.value)
        assertEquals(BotOutcome.WIN, repo.current.value.countedOutcome)
        assertFalse(repo.current.value.hasUncountedResult)
    }

    @Test
    fun lossesAndDrawsAreCountedToo() = runTest {
        RecordBotResultUseCase(againstAnt(blackMates, humanSide = Side.WHITE), results)()
        RecordBotResultUseCase(againstAnt(Game.new().playSan("e4").agreeDraw(), Side.WHITE), results)()
        assertEquals(mapOf("ant" to BotRecord(draws = 1, losses = 1)), results.records.value)
    }

    @Test
    fun finishingAgainAfterUndoingReplacesTheResult() = runTest {
        val repo = againstAnt(blackMates, humanSide = Side.WHITE)
        val record = RecordBotResultUseCase(repo, results)
        record()
        // The child takes the mate back and goes on to win: the win counts, the loss does not.
        UndoMoveUseCase(repo)()
        repo.save(repo.current.value.copy(game = repo.current.value.game.resign(Side.BLACK)))
        record()
        assertEquals(mapOf("ant" to BotRecord(wins = 1)), results.records.value)
    }

    @Test
    fun gamesInProgressAndBetweenPeopleAreNotCounted() = runTest {
        RecordBotResultUseCase(againstAnt(Game.new().playSan("e4"), Side.WHITE), results)()
        RecordBotResultUseCase(FakeLocalGameRepository(LocalGame(blackMates)), results)()
        assertEquals(emptyMap(), results.records.value)
    }

    @Test
    fun theNextBotIsTheWeakestNotBeaten() = runTest {
        val bots = FakeBotPlayer()
        val progress = ObserveBotProgressUseCase(bots, results)
        assertEquals(bots.bots.first().id, progress().first().nextBotId)

        results.record(bots.bots[0].id, BotOutcome.WIN)
        results.record(bots.bots[1].id, BotOutcome.LOSS)
        assertEquals(bots.bots[1].id, progress().first().nextBotId)

        bots.bots.forEach { results.record(it.id, BotOutcome.WIN) }
        assertNull(progress().first().nextBotId)
    }
}
