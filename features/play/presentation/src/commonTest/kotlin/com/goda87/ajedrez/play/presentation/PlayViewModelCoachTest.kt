package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import com.goda87.ajedrez.chessboard.ArrowKind
import com.goda87.ajedrez.chessboard.BoardArrow
import com.goda87.ajedrez.chessboard.SquareHighlight
import com.goda87.ajedrez.coach.Motif
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.play.domain.ArchivedGame
import com.goda87.ajedrez.play.domain.BotInfo
import com.goda87.ajedrez.play.domain.BotPlayer
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.CoachWarnings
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class PlayViewModelCoachTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = object : LocalGameRepository {
        override val current = MutableStateFlow(LocalGame())

        override suspend fun update(transform: (LocalGame) -> LocalGame) {
            current.value = transform(current.value)
        }

        override suspend fun archived(): List<ArchivedGame> = emptyList()

        override suspend fun archive(game: ArchivedGame) = Unit
    }
    private val bots = object : BotPlayer {
        override val bots = listOf(BotInfo("owl", 1000))

        /** Holds the next search until completed: a bot still thinking. */
        var holdNext: CompletableDeferred<Unit>? = null

        override suspend fun chooseMove(botId: String, game: Game): Move {
            holdNext?.let {
                holdNext = null
                it.await()
            }
            return game.position.legalMoves.first()
        }
    }
    private val coachSettings = FakeCoachSettings(CoachSettings.forChild)

    /** 1. e4 e5 2. Qh5 Nc6: white (the child) to move; 3. Qxe5+?? loses the queen to Nxe5. */
    private val beforeBlunder = listOf("e4", "e5", "Qh5", "Nc6").fold(Game.new()) { g, m -> g.playSan(m) }
    private val blunder = beforeBlunder.position.parseSan("Qxe5+")
    private val engine = ScriptedEngine(
        mapOf(
            beforeBlunder.position.fen to ("b1c3" to 30),
            beforeBlunder.play(blunder).position.fen to ("c6e5" to 900),
        ),
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(
        game: Game = beforeBlunder,
        local: LocalGame = LocalGame(game, opponent = Opponent.Bot("owl", Side.BLACK)),
    ): PlayViewModel {
        repository.current.value = local
        val vm = PlayViewModel(
            ObserveLocalGameUseCase(repository),
            ListBotsUseCase(bots),
            PlayMoveUseCase(repository),
            PlayBotMoveUseCase(repository, bots),
            UndoMoveUseCase(repository),
            EndGameUseCase(repository),
            StartNewGameUseCase(repository),
            SetRotateBoardUseCase(repository),
            RecordBotResultUseCase(repository, FakeBotResults()),
            ObserveCoachSettingsUseCase(coachSettings),
            ResolveCoachedSidesUseCase(coachSettings),
            coachWith(engine),
            NoOpLogger,
        )
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test
    fun aBlunderStopsTheBotWithAWarningUntilThePersonKeepsTheMove() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onMove(blunder)
        advanceUntilIdle()

        val coach = checkNotNull(vm.state.value.coach)
        val warning = assertIs<CoachMessage.Warning>(coach.message)
        assertEquals(MoveClass.BLUNDER, warning.classification)
        assertIs<Motif.HangingPiece>(warning.motif)
        assertEquals(5, repository.current.value.game.moves.size, "the bot waits")
        assertTrue(vm.state.value.canUndo)
        assertEquals(BotMood.WAITING, vm.state.value.bot?.mood)

        vm.onKeepMove()
        advanceUntilIdle()
        assertEquals(6, repository.current.value.game.moves.size)
        assertEquals(CoachMessage.Ready, vm.state.value.coach?.message)
    }

    @Test
    fun aNewGameStopsTheKeptMovesSearchSoTheNextKeepIsAnswered() = runTest(dispatcher) {
        val bot = Opponent.Bot("owl", Side.BLACK)
        val vm = viewModel()
        vm.onMove(blunder)
        advanceUntilIdle()
        bots.holdNext = CompletableDeferred()
        vm.onKeepMove()
        advanceUntilIdle()
        assertEquals(5, repository.current.value.game.moves.size, "the bot is still thinking")

        repository.current.value = LocalGame(Game.new(), opponent = bot)
        advanceUntilIdle()
        repository.current.value =
            LocalGame(listOf("e4", "e5", "Qh5", "Nc6").fold(Game.new()) { g, m -> g.playSan(m) }, opponent = bot)
        advanceUntilIdle()
        vm.onMove(blunder)
        advanceUntilIdle()
        assertIs<CoachMessage.Warning>(vm.state.value.coach?.message)
        vm.onKeepMove()
        advanceUntilIdle()
        assertEquals(6, repository.current.value.game.moves.size, "the second keep was not swallowed")
    }

    /** A rematch that repeats the same opening is a new game: its moves were never reviewed. */
    @Test
    fun aNewGameIsReviewedAgainEvenWithTheSameMoves() = runTest(dispatcher) {
        val bot = Opponent.Bot("owl", Side.BLACK)
        val vm = viewModel()
        vm.onMove(blunder)
        advanceUntilIdle()
        vm.onKeepMove()
        advanceUntilIdle()

        repository.current.value = LocalGame(Game.new(), opponent = bot)
        advanceUntilIdle()
        repository.current.value =
            LocalGame(listOf("e4", "e5", "Qh5", "Nc6").fold(Game.new()) { g, m -> g.playSan(m) }, opponent = bot)
        advanceUntilIdle()
        vm.onMove(blunder)
        advanceUntilIdle()

        assertIs<CoachMessage.Warning>(vm.state.value.coach?.message)
        assertEquals(5, repository.current.value.game.moves.size, "the bot waits again")
    }

    @Test
    fun takingTheMoveBackClearsTheWarningAndOnlyUndoesThePersonsMove() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onMove(blunder)
        advanceUntilIdle()
        vm.onUndo()
        advanceUntilIdle()
        assertEquals(beforeBlunder.moves, repository.current.value.game.moves)
        assertEquals(CoachMessage.Ready, vm.state.value.coach?.message)
    }

    @Test
    fun aGoodMoveIsPraisedAndTheBotAnswersAtOnce() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onMove(requireNotNull(Move.parseUci("b1c3")))
        advanceUntilIdle()
        val praise = assertIs<CoachMessage.Praise>(vm.state.value.coach?.message)
        assertEquals(MoveClass.BEST, praise.classification)
        assertEquals(6, repository.current.value.game.moves.size)
    }

    @Test
    fun noWarningWhenThePlayerAskedForNone() = runTest(dispatcher) {
        coachSettings.settings.value = CoachSettings(enabled = true, warnings = CoachWarnings.NEVER)
        val vm = viewModel()
        vm.onMove(blunder)
        advanceUntilIdle()
        assertEquals(6, repository.current.value.game.moves.size)
    }

    @Test
    fun turningTheCoachOffDuringAWarningLetsTheBotAnswer() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onMove(blunder)
        advanceUntilIdle()
        assertIs<CoachMessage.Warning>(vm.state.value.coach?.message)

        coachSettings.settings.value = CoachSettings.forAdult
        advanceUntilIdle()
        assertEquals(6, repository.current.value.game.moves.size)
        assertNull(vm.state.value.coach)
    }

    @Test
    fun withTheCoachOffThereIsNoCoachAtAll() = runTest(dispatcher) {
        coachSettings.settings.value = CoachSettings.forAdult
        val vm = viewModel()
        vm.onMove(blunder)
        advanceUntilIdle()
        assertNull(vm.state.value.coach)
        assertEquals(6, repository.current.value.game.moves.size)
    }

    @Test
    fun hintsGoFromThePieceToTheSquareToTheArrow() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(true, vm.state.value.coach?.canAskHint)
        val b1 = requireNotNull(Square.parse("b1"))
        val c3 = requireNotNull(Square.parse("c3"))

        vm.onHint()
        advanceUntilIdle()
        assertEquals(1, assertIs<CoachMessage.Hint>(vm.state.value.coach?.message).level)
        assertEquals(mapOf(b1 to SquareHighlight.HINT), vm.state.value.board.highlights)

        vm.onHint()
        advanceUntilIdle()
        assertEquals(mapOf(b1 to SquareHighlight.HINT, c3 to SquareHighlight.HINT), vm.state.value.board.highlights)

        vm.onHint()
        advanceUntilIdle()
        assertEquals(listOf(BoardArrow(b1, c3, ArrowKind.HINT)), vm.state.value.board.arrows)
        assertEquals(false, vm.state.value.coach?.canAskHint)

        // Playing a move clears the hint.
        vm.onMove(requireNotNull(Move.parseUci("g1f3")))
        advanceUntilIdle()
        assertEquals(emptyList(), vm.state.value.board.arrows)
    }

    @Test
    fun threatsAreShownWhenThePlayerAskedForThem() = runTest(dispatcher) {
        coachSettings.settings.value = CoachSettings(enabled = true, showThreats = true)
        // 1. e4 d5: the e4 pawn is attacked and undefended.
        val vm = viewModel(listOf("e4", "d5").fold(Game.new()) { g, m -> g.playSan(m) })
        advanceUntilIdle()
        val threat = vm.state.value.board.arrows.single()
        assertEquals(ArrowKind.THREAT, threat.kind)
        assertEquals("e4", threat.to.name)
    }

    @Test
    fun onceTheGameIsOverTheCoachInvitesToTheReviewInsteadOfOfferingHints() {
        val mate = listOf("f3", "e5", "g4", "Qh4#").fold(Game.new()) { g, m -> g.playSan(m) }
        val local = LocalGame(mate, opponent = Opponent.Bot("owl", Side.BLACK))
        val coach = local.toUiState().withCoach(local, mapOf(Side.WHITE to CoachSettings.forChild), CoachState()).coach
        assertEquals(CoachMessage.GameOver, coach?.message)
        assertEquals(false, coach?.canAskHint)
    }

    /** Two players: Ana (a child, coach on by default) has white; black is [black]. */
    private fun TestScope.twoPlayers(black: Players.() -> Players = { this }): PlayViewModel = viewModel(
        local = LocalGame(
            beforeBlunder,
            opponent = Opponent.Human,
            players = Players(white = "Ana", whiteProfile = "ana").black(),
        ),
    )

    @Test
    fun inATwoPlayerGameACoachedPlayersBlunderWaitsForThemBeforeTheOtherMoves() = runTest(dispatcher) {
        val vm = twoPlayers()
        advanceUntilIdle()
        assertEquals(true, vm.state.value.coach?.canAskHint)
        vm.onMove(blunder)
        advanceUntilIdle()
        assertIs<CoachMessage.Warning>(vm.state.value.coach?.message)
        assertEquals(emptySet(), vm.state.value.board.movableSides, "black waits for Ana")

        vm.onKeepMove()
        advanceUntilIdle()
        assertEquals(Side.entries.toSet(), vm.state.value.board.movableSides)
        assertEquals(5, repository.current.value.game.moves.size)
        assertEquals(false, vm.state.value.coach?.canAskHint, "the guest gets no hints")
    }

    @Test
    fun inATwoPlayerGameTakingBackTheWarnedMoveUndoesOnlyThatMove() = runTest(dispatcher) {
        val vm = twoPlayers()
        vm.onMove(blunder)
        advanceUntilIdle()
        vm.onUndo()
        advanceUntilIdle()
        assertEquals(beforeBlunder.moves, repository.current.value.game.moves)
        assertEquals(Side.entries.toSet(), vm.state.value.board.movableSides)
    }

    @Test
    fun aGuestOrAPlayerWithTheCoachOffIsNotCoached() = runTest(dispatcher) {
        coachSettings.byProfile["dad"] = CoachSettings.forAdult
        val vm = twoPlayers { copy(black = "Dad", blackProfile = "dad") }
        vm.onMove(requireNotNull(Move.parseUci("b1c3")))
        advanceUntilIdle()
        assertIs<CoachMessage.Praise>(vm.state.value.coach?.message)
        // Whatever Dad plays, the coach says nothing to him: his coach is off.
        vm.onMove(requireNotNull(Move.parseUci("a7a6")))
        advanceUntilIdle()
        assertEquals(6, repository.current.value.game.moves.size)
        // Ana's praise stays until her next move; nothing is said about Dad's.
        assertIs<CoachMessage.Praise>(vm.state.value.coach?.message)
    }

    @Test
    fun withNoCoachedPlayerATwoPlayerGameHasNoCoach() = runTest(dispatcher) {
        val vm = viewModel(local = LocalGame(beforeBlunder, opponent = Opponent.Human))
        vm.onMove(blunder)
        advanceUntilIdle()
        assertNull(vm.state.value.coach)
        assertEquals(Side.entries.toSet(), vm.state.value.board.movableSides)
    }

    @Test
    fun takingBackTheOtherPlayersMoveDoesNotWarnAboutAKeptMoveAgain() = runTest(dispatcher) {
        val vm = twoPlayers { copy(black = "Leo", blackProfile = "leo") }
        vm.onMove(blunder)
        advanceUntilIdle()
        vm.onKeepMove()
        advanceUntilIdle()
        vm.onMove(requireNotNull(Move.parseUci("c6e5")))
        advanceUntilIdle()
        vm.onUndo()
        advanceUntilIdle()
        assertEquals(5, repository.current.value.game.moves.size)
        assertFalse(vm.state.value.coach?.message is CoachMessage.Warning)
        assertEquals(Side.entries.toSet(), vm.state.value.board.movableSides)
    }

    @Test
    fun nobodyMovesWhileTheCoachLooksAtAMove() {
        val local = LocalGame(beforeBlunder.play(blunder), opponent = Opponent.Human)
        val state = local.toUiState()
            .withCoach(local, mapOf(Side.WHITE to CoachSettings.forChild), CoachState(reviewing = true))
        assertEquals(emptySet(), state.board.movableSides)
    }

    @Test
    fun duringAWarningNobodyCanResignOrAgreeADraw() = runTest(dispatcher) {
        val vm = twoPlayers()
        assertTrue(vm.state.value.canEnd)
        vm.onMove(blunder)
        advanceUntilIdle()
        assertFalse(vm.state.value.canEnd, "resigning would make the other player lose")
        vm.onKeepMove()
        advanceUntilIdle()
        assertTrue(vm.state.value.canEnd)
    }

    @Test
    fun afterAResignationTheCoachInvitesToTheReviewInsteadOfPraisingAgain() = runTest(dispatcher) {
        val vm = twoPlayers()
        vm.onMove(requireNotNull(Move.parseUci("b1c3")))
        advanceUntilIdle()
        assertIs<CoachMessage.Praise>(vm.state.value.coach?.message)
        vm.onResign()
        advanceUntilIdle()
        assertEquals(CoachMessage.GameOver, vm.state.value.coach?.message)
        assertFalse(checkNotNull(vm.state.value.coach).isReviewing)
    }
}
