package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.play.domain.ArchivedGame
import com.goda87.ajedrez.play.domain.BotInfo
import com.goda87.ajedrez.play.domain.BotOutcome
import com.goda87.ajedrez.play.domain.BotPlayer
import com.goda87.ajedrez.play.domain.BotRecord
import com.goda87.ajedrez.play.domain.EndGameUseCase
import com.goda87.ajedrez.play.domain.ListBotsUseCase
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.LocalGameRepository
import com.goda87.ajedrez.play.domain.ObserveCoachSettingsUseCase
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.PlayBotMoveUseCase
import com.goda87.ajedrez.play.domain.PlayMoveUseCase
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.domain.RecordBotResultUseCase
import com.goda87.ajedrez.play.domain.ResolveCoachedSidesUseCase
import com.goda87.ajedrez.play.domain.SetRotateBoardUseCase
import com.goda87.ajedrez.play.domain.StartNewGameUseCase
import com.goda87.ajedrez.play.domain.UndoMoveUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class PlayViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = object : LocalGameRepository {
        override val current = MutableStateFlow(LocalGame())
        val archive = mutableListOf<ArchivedGame>()

        override suspend fun update(transform: (LocalGame) -> LocalGame) {
            current.value = transform(current.value)
        }

        override suspend fun archived(): List<ArchivedGame> = archive

        override suspend fun archive(game: ArchivedGame) {
            archive += game
        }
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val bots = object : BotPlayer {
        override val bots = listOf(BotInfo("ant", 150))
        var thinkMillis = 1_000L

        override suspend fun chooseMove(botId: String, game: Game): Move {
            delay(thinkMillis)
            return game.position.legalMoves.first()
        }
    }

    private val results = FakeBotResults()
    private val coachSettings = FakeCoachSettings()
    private var engine = ScriptedEngine()

    private fun viewModel() = PlayViewModel(
        ObserveLocalGameUseCase(repository),
        ListBotsUseCase(bots),
        PlayMoveUseCase(repository),
        PlayBotMoveUseCase(repository, bots),
        UndoMoveUseCase(repository),
        EndGameUseCase(repository),
        StartNewGameUseCase(repository),
        SetRotateBoardUseCase(repository),
        RecordBotResultUseCase(repository, results),
        ObserveCoachSettingsUseCase(coachSettings),
        ResolveCoachedSidesUseCase(coachSettings),
        coachWith(engine),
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
    fun rematchArchivesThePreviousGameAndKeepsTheOpponent() = runTest(dispatcher) {
        val players = Players(white = "Ana", black = "Hormi", whiteProfile = "ana")
        repository.current.value = LocalGame(opponent = Opponent.Bot("ant", Side.BLACK), players = players)
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.onMove(move("d2d4"))
        advanceUntilIdle()
        vm.onResign()
        vm.onRematch()
        advanceUntilIdle()
        assertEquals(1, repository.archive.size)
        assertEquals(emptyList(), vm.state.value.moves)
        assertEquals(Opponent.Bot("ant", Side.BLACK), repository.current.value.opponent)
        // The child is still the child: the review and the profile's archive tell them from the bot by their profile.
        assertEquals(players, repository.current.value.players)
    }

    @Test
    fun botAnswersAfterThinking() = runTest(dispatcher) {
        repository.current.value = LocalGame(opponent = Opponent.Bot("ant", Side.BLACK))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.onMove(move("e2e4"))
        advanceTimeBy(500)
        assertEquals(BotMood.THINKING, vm.state.value.bot?.mood)
        assertFalse(vm.state.value.canUndo, "no undo while the bot thinks")
        advanceUntilIdle()
        assertEquals(2, vm.state.value.moves.size)
        assertEquals(GameStatusUi.Turn(Side.WHITE, inCheck = false, isYourTurn = true), vm.state.value.status)
        assertEquals(setOf(Side.WHITE), vm.state.value.board.movableSides)
    }

    @Test
    fun botOpensWhenItHasWhite() = runTest(dispatcher) {
        repository.current.value = LocalGame(opponent = Opponent.Bot("ant", Side.WHITE))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()
        assertEquals(1, vm.state.value.moves.size)
        assertEquals(Side.BLACK, vm.state.value.board.orientation)
    }

    @Test
    fun resigningWhileTheBotThinksStopsIt() = runTest(dispatcher) {
        repository.current.value = LocalGame(opponent = Opponent.Bot("ant", Side.WHITE))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        advanceTimeBy(100)
        vm.onResign()
        advanceUntilIdle()
        assertEquals(GameResult.Resignation(Side.WHITE), repository.current.value.game.result)
        assertTrue(repository.current.value.game.moves.isEmpty())
    }

    @Test
    fun theResultAgainstABotIsCountedOnceForThePlayer() = runTest(dispatcher) {
        repository.current.value = LocalGame(opponent = Opponent.Bot("ant", Side.BLACK))
        val vm = viewModel()
        backgroundScope.launch { vm.state.collect {} }
        vm.onResign()
        advanceUntilIdle()
        assertEquals(mapOf("ant" to BotRecord(losses = 1)), results.records.value)
        assertEquals(BotOutcome.LOSS, repository.current.value.countedOutcome)

        viewModel() // a new screen on the same finished game counts nothing more
        advanceUntilIdle()
        assertEquals(mapOf("ant" to BotRecord(losses = 1)), results.records.value)
    }
}
