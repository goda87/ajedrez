package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class BotGameUseCasesTest {
    private fun move(uci: String) = requireNotNull(Move.parseUci(uci))

    private suspend fun botGame(humanSide: Side): FakeLocalGameRepository {
        val repo = FakeLocalGameRepository()
        StartNewGameUseCase(repo)(NewGameChoice.AgainstBot("ant", humanSide))
        return repo
    }

    @Test
    fun startingAgainstABotPicksSides() = runTest {
        val repo = botGame(Side.BLACK)
        assertEquals(Opponent.Bot("ant", Side.WHITE), repo.current.value.opponent)
        assertTrue(repo.current.value.isBotTurn)
        assertEquals(Side.BLACK, repo.current.value.orientation)

        StartNewGameUseCase(repo)(NewGameChoice.AgainstBot("ant", null), Random(1))
        assertTrue(repo.current.value.opponent is Opponent.Bot)
    }

    @Test
    fun personCannotMoveForTheBot() = runTest {
        val repo = botGame(Side.BLACK)
        assertFalse(PlayMoveUseCase(repo)(move("e2e4")))
        assertEquals(setOf(Side.BLACK), repo.current.value.humanSides)
    }

    @Test
    fun botMovesOnlyOnItsTurn() = runTest {
        val repo = botGame(Side.WHITE)
        val bots = FakeBotPlayer()
        assertFalse(PlayBotMoveUseCase(repo, bots)())
        PlayMoveUseCase(repo)(move("e2e4"))
        assertTrue(PlayBotMoveUseCase(repo, bots)())
        assertEquals(2, repo.current.value.game.moves.size)
        assertFalse(repo.current.value.isBotTurn)
    }

    @Test
    fun botMoveIsDroppedIfTheGameChangedWhileThinking() = runTest {
        val repo = botGame(Side.WHITE)
        PlayMoveUseCase(repo)(move("e2e4"))
        val bots = FakeBotPlayer().apply { gate = CompletableDeferred() }
        val thinking = async { PlayBotMoveUseCase(repo, bots)() }
        runCurrent()
        UndoMoveUseCase(repo)()
        bots.gate?.complete(Unit)
        assertFalse(thinking.await())
        assertTrue(repo.current.value.game.moves.isEmpty())
    }

    @Test
    fun undoTakesBackTheBotReplyToo() = runTest {
        val repo = botGame(Side.WHITE)
        val bots = FakeBotPlayer()
        PlayMoveUseCase(repo)(move("e2e4"))
        PlayBotMoveUseCase(repo, bots)()
        UndoMoveUseCase(repo)()
        assertTrue(repo.current.value.game.moves.isEmpty())
    }

    @Test
    fun undoAfterTheBotMatesGivesThePersonTheirMoveBack() = runTest {
        val repo = botGame(Side.WHITE)
        repo.update { it.copy(game = it.game.playSan("f3").playSan("e5").playSan("g4").playSan("Qh4#")) }
        UndoMoveUseCase(repo)()
        // Not just the mate off: then it would be the bot's turn, and it would play the mate again.
        assertEquals(listOf("f3", "e5"), repo.current.value.game.sanMoves)
        assertFalse(repo.current.value.isBotTurn)
    }

    @Test
    fun undoWhenTheBotOpenedKeepsItsFirstMoveOff() = runTest {
        val repo = botGame(Side.BLACK)
        val bots = FakeBotPlayer()
        PlayBotMoveUseCase(repo, bots)()
        PlayMoveUseCase(repo)(move("e7e5"))
        PlayBotMoveUseCase(repo, bots)()
        UndoMoveUseCase(repo)()
        // Back to black to move after the bot's first move.
        assertEquals(1, repo.current.value.game.moves.size)
        assertEquals(Side.BLACK, repo.current.value.game.position.sideToMove)
    }

    @Test
    fun resigningAgainstABotLosesForThePerson() = runTest {
        val repo = botGame(Side.BLACK)
        EndGameUseCase(repo)(GameEnding.RESIGNATION)
        assertEquals(GameResult.Resignation(Side.WHITE), repo.current.value.game.result)
    }

    @Test
    fun noDrawByAgreementAgainstABot() = runTest {
        val repo = botGame(Side.WHITE)
        EndGameUseCase(repo)(GameEnding.DRAW_BY_AGREEMENT)
        assertEquals(null, repo.current.value.game.result)
    }
}
