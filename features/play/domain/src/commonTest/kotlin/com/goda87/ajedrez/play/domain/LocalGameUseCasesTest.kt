package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class LocalGameUseCasesTest {
    private fun move(uci: String) = requireNotNull(Move.parseUci(uci))

    @Test
    fun playsLegalMovesOnly() = runTest {
        val repo = FakeLocalGameRepository()
        val play = PlayMoveUseCase(repo)
        assertTrue(play(move("e2e4")))
        assertFalse(play(move("e2e4")))
        assertEquals(listOf("e4"), repo.current.value.game.sanMoves)
    }

    @Test
    fun noMovesAfterTheGameIsOver() = runTest {
        val repo = FakeLocalGameRepository()
        EndGameUseCase(repo)(GameEnding.RESIGNATION)
        assertEquals(GameResult.Resignation(Side.BLACK), repo.current.value.game.result)
        assertFalse(PlayMoveUseCase(repo)(move("e2e4")))
    }

    @Test
    fun undoReopensAResignedGame() = runTest {
        val repo = FakeLocalGameRepository()
        PlayMoveUseCase(repo)(move("e2e4"))
        EndGameUseCase(repo)(GameEnding.DRAW_BY_AGREEMENT)
        UndoMoveUseCase(repo)()
        assertEquals(null, repo.current.value.game.result)
        assertEquals(1, repo.current.value.game.moves.size)
    }

    @Test
    fun newGameArchivesOnlyGamesWithMovesAndKeepsDisplayOptions() = runTest {
        val repo = FakeLocalGameRepository(LocalGame(rotateBoard = false))
        StartNewGameUseCase(repo)()
        assertTrue(repo.archive.isEmpty())
        PlayMoveUseCase(repo)(move("d2d4"))
        StartNewGameUseCase(repo)()
        assertEquals(listOf("d4"), repo.archive.single().game.sanMoves)
        assertEquals(Game.new(), repo.current.value.game)
        assertFalse(repo.current.value.rotateBoard)
    }

    @Test
    fun orientationFollowsTheSideToMoveWhenRotating() = runTest {
        val repo = FakeLocalGameRepository()
        PlayMoveUseCase(repo)(move("e2e4"))
        assertEquals(Side.BLACK, repo.current.value.orientation)
        SetRotateBoardUseCase(repo)(false)
        assertEquals(Side.WHITE, repo.current.value.orientation)
    }

    @Test
    fun newGamesNameThePlayersAndTheArchiveKeepsTheNames() = runTest {
        val repo = FakeLocalGameRepository()
        val anaAndLeo = Players(white = "Ana", black = "Leo", whiteProfile = "ana", blackProfile = "leo")
        StartNewGameUseCase(repo)(NewGameChoice.PassAndPlay(anaAndLeo))
        assertEquals(anaAndLeo, repo.current.value.players)
        PlayMoveUseCase(repo)(move("e2e4"))

        val againstOwl = NewGameChoice.AgainstBot("owl", Side.BLACK, "Ana", "Búho", humanProfile = "ana")
        StartNewGameUseCase(repo)(againstOwl)
        assertEquals(anaAndLeo, repo.archive.single().players)
        assertEquals(setOf("ana", "leo"), repo.archive.single().players.profiles)
        assertEquals(Players(white = "Búho", black = "Ana", blackProfile = "ana"), repo.current.value.players)
    }

    @Test
    fun pgnCarriesTheNamesOrQuestionMarks() {
        val game = Game.new().playSan("e4")
        val pgn = game.toPgn(Players(white = "Ana"))
        assertTrue("[White \"Ana\"]" in pgn, pgn)
        assertTrue("[Black \"?\"]" in pgn, pgn)
    }
}
