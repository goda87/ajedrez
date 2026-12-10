package com.goda87.ajedrez.review.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.coach.GameAnalyzer
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.PositionEvaluator
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.play.domain.ArchivedGame
import com.goda87.ajedrez.play.domain.ListArchivedGamesUseCase
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.domain.contentKey
import com.goda87.ajedrez.profiles.domain.ObserveActiveProfileUseCase
import com.goda87.ajedrez.review.domain.AnalyseGameUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class ReviewViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    /** 1. e4 e5 2. Qh5 Nc6 3. Qxe5+?? Nxe5: Ana (white) gives her queen away; Hormi (a bot) takes it. */
    private val beforeBlunder = listOf("e4", "e5", "Qh5", "Nc6").fold(Game.new()) { g, m -> g.playSan(m) }
    private val afterBlunder = beforeBlunder.playSan("Qxe5+")
    private val game = afterBlunder.playSan("Nxe5")
    private val engine = ScriptedEngine(
        mapOf(
            beforeBlunder.position.fen to ("b1c3" to 30),
            afterBlunder.position.fen to ("c6e5" to 900),
            game.position.fen to ("b1c3" to -900),
        ),
    )
    private val players = Players(white = "Ana", black = "Hormi", whiteProfile = "ana")
    private val localGames = FakeLocalGames(
        current = LocalGame(Game.new()),
        archive = listOf(ArchivedGame(game, players)),
    )
    private val reviews = FakeReviewRepository()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(): ReviewViewModel {
        val analyzer = GameAnalyzer(PositionEvaluator(engine))
        return ReviewViewModel(
            games = ReviewableGames(
                ObserveLocalGameUseCase(localGames),
                ListArchivedGamesUseCase(localGames),
                ObserveActiveProfileUseCase(OneProfile()),
            ),
            analyseGame = AnalyseGameUseCase(reviews, analyzer),
            analyzer = analyzer,
            openings = OpeningBookLoader(dispatcher, NoOpLogger),
            logger = NoOpLogger,
        )
    }

    private fun TestScope.opened(key: String = game.contentKey): ReviewViewModel = viewModel().also {
        it.open(key)
        advanceUntilIdle()
    }

    private val ReviewViewModel.ready get() = assertIs<ReviewUiState.Ready>(state.value)

    @Test
    fun analysesTheGameAndPointsAtTheBlunder() = runTest(dispatcher) {
        val state = opened().ready
        assertNull(state.progress)
        assertEquals(6, state.ply)
        assertEquals(Side.WHITE, state.board.orientation)
        assertEquals(emptySet(), state.board.movableSides)
        // Only Ana's slips: the bot's moves are not hers to retry.
        val moment = state.moments.single()
        assertEquals(4, moment.index)
        assertEquals("3.", moment.number)
        assertEquals("Qxe5+", moment.san)
        assertEquals(MoveClass.BLUNDER, moment.classification)
        assertNotNull(moment.motif)
        assertEquals(MoveClass.BLUNDER, state.moves[4].classification)
        assertTrue(assertNotNull(state.whiteAccuracy) < assertNotNull(state.blackAccuracy))
        assertEquals(7, state.evals.size)
        assertNotNull(reviews.saved[game.contentKey])
    }

    @Test
    fun theBlunderShowsTheBetterMove() = runTest(dispatcher) {
        val viewModel = opened()
        viewModel.onSelectPly(5)
        val selected = assertNotNull(viewModel.ready.selected)
        assertEquals("Qxe5+", selected.san)
        assertEquals("Nc3", selected.bestSan)
        assertEquals("b1", viewModel.ready.board.arrows.single().from.name)
    }

    @Test
    fun stepsThroughTheMovesWithinTheGame() = runTest(dispatcher) {
        val viewModel = opened()
        viewModel.onNext()
        assertEquals(6, viewModel.ready.ply)
        viewModel.onFirst()
        assertEquals(0, viewModel.ready.ply)
        assertNull(viewModel.ready.selected)
        viewModel.onPrevious()
        assertEquals(0, viewModel.ready.ply)
        viewModel.onNext()
        assertEquals(beforeBlunder.positions[1], viewModel.ready.board.position)
        assertEquals(true, viewModel.ready.moves[0].isSelected)
        viewModel.onLast()
        assertEquals(6, viewModel.ready.ply)
    }

    @Test
    fun aRetryIsSolvedWithTheBestMoveAndNotWithTheSameMistake() = runTest(dispatcher) {
        val viewModel = opened()
        viewModel.onRetry(4)
        var retry = assertNotNull(viewModel.ready.retry)
        assertEquals(RetryStatus.TRYING, retry.status)
        assertEquals(beforeBlunder.position, viewModel.ready.board.position)
        assertEquals(setOf(Side.WHITE), viewModel.ready.board.movableSides)

        viewModel.onRetryMove(afterBlunder.moves.last())
        advanceUntilIdle()
        retry = assertNotNull(viewModel.ready.retry)
        assertEquals(RetryStatus.WRONG, retry.status)
        assertEquals("Qxe5+", retry.triedSan)
        assertEquals(emptyList(), viewModel.ready.board.arrows)
        assertNull(retry.solutionSan)
        viewModel.onShowSolution()
        assertEquals("c3", viewModel.ready.board.arrows.single().to.name)
        assertEquals("Nc3", viewModel.ready.retry?.solutionSan)

        viewModel.onRetryMove(beforeBlunder.position.parseSan("Nc3"))
        advanceUntilIdle()
        retry = assertNotNull(viewModel.ready.retry)
        assertEquals(RetryStatus.SOLVED, retry.status)
        assertEquals("Nc3", retry.triedSan)
        assertEquals(emptySet(), viewModel.ready.board.movableSides)

        viewModel.onExitRetry()
        assertNull(viewModel.ready.retry)
        assertEquals(5, viewModel.ready.ply)
    }

    @Test
    fun theFinishedGameOnTheBoardCanBeReviewedBeforeItIsArchived() = runTest(dispatcher) {
        val mate = listOf("f3", "e5", "g4", "Qh4#").fold(Game.new()) { g, m -> g.playSan(m) }
        localGames.current.value =
            LocalGame(mate, opponent = Opponent.Human, players = Players(black = "Ana", blackProfile = "ana"))
        val state = opened(mate.contentKey).ready
        assertEquals(Side.BLACK, state.board.orientation)
        assertEquals("Ana", state.black)
        val games = ReviewableGames(
            ObserveLocalGameUseCase(localGames),
            ListArchivedGamesUseCase(localGames),
            ObserveActiveProfileUseCase(OneProfile()),
        ).all()
        assertEquals(listOf(true, false), games.map { it.isCurrent })
    }

    @Test
    fun anUnknownGameIsNotFound() = runTest(dispatcher) {
        assertEquals(ReviewUiState.NotFound, opened("nope").state.value)
    }

    @Test
    fun aReviewedGameOpensFromTheCacheWithoutTheEngine() = runTest(dispatcher) {
        opened()
        val searches = engine.searches
        val state = opened().ready
        assertEquals(searches, engine.searches)
        assertEquals(MoveClass.BLUNDER, state.moments.single().classification)
    }
}
