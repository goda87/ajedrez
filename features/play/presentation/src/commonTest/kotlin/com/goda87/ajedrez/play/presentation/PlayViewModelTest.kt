package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.play.domain.EndGameUseCase
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.LocalGameRepository
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.PlayMoveUseCase
import com.goda87.ajedrez.play.domain.SetRotateBoardUseCase
import com.goda87.ajedrez.play.domain.StartNewGameUseCase
import com.goda87.ajedrez.play.domain.UndoMoveUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class PlayViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = object : LocalGameRepository {
        override val current = MutableStateFlow(LocalGame())
        val archive = mutableListOf<Game>()

        override suspend fun save(game: LocalGame) {
            current.value = game
        }

        override suspend fun archived(): List<Game> = archive

        override suspend fun archive(game: Game) {
            archive += game
        }
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = PlayViewModel(
        ObserveLocalGameUseCase(repository),
        PlayMoveUseCase(repository),
        UndoMoveUseCase(repository),
        EndGameUseCase(repository),
        StartNewGameUseCase(repository),
        SetRotateBoardUseCase(repository),
        NoOpLogger,
    )

    private fun move(uci: String) = requireNotNull(Move.parseUci(uci))

    @Test
    fun movesUpdateTheStateAndRotateTheBoard() = runTest(dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.onMove(move("e2e4"))
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals(listOf(MoveUi("1.", "e4", isLast = true)), state.moves)
        assertEquals(Side.BLACK, state.board.orientation)
        assertEquals(GameStatusUi.Turn(Side.BLACK, inCheck = false), state.status)
        assertTrue(state.canUndo)
    }

    @Test
    fun finishedGameLocksTheBoard() = runTest(dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        listOf("f2f3", "e7e5", "g2g4", "d8h4").forEach { vm.onMove(move(it)) }
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals(GameStatusUi.Finished(GameResult.Checkmate(Side.BLACK)), state.status)
        assertEquals(emptySet(), state.board.movableSides)
        assertEquals(listOf("1.", null, "2.", null), state.moves.map { it.number })
    }

    @Test
    fun newGameArchivesThePreviousOne() = runTest(dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.onMove(move("d2d4"))
        vm.onNewGame()
        advanceUntilIdle()
        assertEquals(1, repository.archive.size)
        assertEquals(emptyList(), vm.state.value.moves)
    }
}
