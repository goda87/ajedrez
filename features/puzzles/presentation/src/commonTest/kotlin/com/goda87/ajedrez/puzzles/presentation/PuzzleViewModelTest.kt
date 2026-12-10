package com.goda87.ajedrez.puzzles.presentation

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.ArrowKind
import com.goda87.ajedrez.chessboard.SquareHighlight
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.medals.domain.PracticeRepository
import com.goda87.ajedrez.medals.domain.RecordPracticeUseCase
import com.goda87.ajedrez.puzzles.domain.DailyPuzzleUseCase
import com.goda87.ajedrez.puzzles.domain.ObservePuzzleProgressUseCase
import com.goda87.ajedrez.puzzles.domain.PuzzleBook
import com.goda87.ajedrez.puzzles.domain.PuzzleMode
import com.goda87.ajedrez.puzzles.domain.PuzzleProgress
import com.goda87.ajedrez.puzzles.domain.PuzzleProgressRepository
import com.goda87.ajedrez.puzzles.domain.PuzzleRating
import com.goda87.ajedrez.puzzles.domain.PuzzleTheme
import com.goda87.ajedrez.puzzles.domain.RecordPuzzleUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

class FakePuzzleProgress(initial: PuzzleProgress = PuzzleProgress()) : PuzzleProgressRepository {
    override val progress = MutableStateFlow(initial)

    override suspend fun update(transform: (PuzzleProgress) -> PuzzleProgress) {
        progress.value = transform(progress.value)
    }
}

/** Real puzzles from the pack. */
internal object Puzzles {
    const val MATE_IN_1 = "39c5s\t3q3k/2n1r2p/3Q2pP/3P4/7r/1N1N4/PPP5/2KR1R2 b - - 0 41\td8d6 f1f8\t400\tmateIn1"
    const val FORK = "AQcMH\t4k3/5p2/p3p1p1/1p1bPN2/5PNP/8/1K6/8 b - - 0 50\te6f5 g4f6 e8e7 f6d5\t429\tfork"
}

class FakePractice : PracticeRepository {
    override val days = MutableStateFlow(emptyList<LocalDate>())

    override suspend fun record(day: LocalDate) {
        days.value = days.value + day
    }
}

class PuzzleViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val progress = FakePuzzleProgress()
    private val practice = FakePractice()
    private val today = LocalDate(2026, 12, 10)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun move(uci: String) = requireNotNull(Move.parseUci(uci))

    private fun TestScope.opened(mode: PuzzleMode, vararg lines: String): PuzzleViewModel =
        opened(mode, PuzzleBook.parse(lines.joinToString("\n")).let { book -> PuzzleBookSource { book } })

    private fun TestScope.opened(mode: PuzzleMode, books: PuzzleBookSource): PuzzleViewModel {
        val vm = PuzzleViewModel(
            books = books,
            observeProgress = ObservePuzzleProgressUseCase(progress),
            dailyPuzzle = DailyPuzzleUseCase(progress) { today },
            record = RecordPuzzleUseCase(progress),
            recordPractice = RecordPracticeUseCase(practice) { today },
            logger = NoOpLogger,
        )
        vm.open(mode)
        advanceUntilIdle()
        return vm
    }

    private val PuzzleViewModel.solving get() = assertIs<PuzzleUiState.Solving>(state.value)

    @Test
    fun aRatedPuzzleIsPlayedOutWithTheOpponentsAnswers() = runTest(dispatcher) {
        val vm = opened(PuzzleMode.Rated, Puzzles.FORK)
        var state = vm.solving
        assertEquals(PuzzleStatus.YOUR_TURN, state.status)
        assertEquals(Side.WHITE, state.board.orientation)
        assertEquals(setOf(Side.WHITE), state.board.movableSides)
        assertEquals(move("e6f5"), state.board.lastMove, "the setup move was played")

        vm.onMove(move("g4h6"))
        assertEquals(PuzzleStatus.WRONG, vm.solving.status)

        vm.onMove(move("g4f6"))
        assertEquals(PuzzleStatus.CORRECT, vm.solving.status)
        assertEquals(emptySet(), vm.solving.board.movableSides)
        advanceUntilIdle()
        state = vm.solving
        assertEquals(PuzzleStatus.YOUR_TURN, state.status)
        assertEquals(move("e8e7"), state.board.lastMove)

        vm.onMove(move("f6d5"))
        advanceUntilIdle()
        state = vm.solving
        assertEquals(PuzzleStatus.SOLVED, state.status)
        assertFalse(state.clean)
        assertEquals(listOf(PuzzleTheme.FORK), state.themes)
        assertTrue(assertNotNull(state.ratingChange) < 0, "one mistake: counted as missed")
        assertTrue(progress.progress.value.rating.rating < PuzzleRating.START)
    }

    @Test
    fun aHintShowsThePieceAndThenTheAnswerWhichCountsAsHelp() = runTest(dispatcher) {
        val vm = opened(PuzzleMode.Rated, Puzzles.MATE_IN_1)
        assertTrue(vm.solving.canHint)
        vm.onHint()
        val f1 = move("f1f8").from
        assertEquals(mapOf(f1 to SquareHighlight.HINT), vm.solving.board.highlights)
        assertTrue(vm.solving.canShowSolution)
        vm.onHint()
        assertEquals(ArrowKind.BEST, vm.solving.board.arrows.single().kind)
        vm.onMove(move("f1f8"))
        advanceUntilIdle()
        assertEquals(PuzzleStatus.SOLVED, vm.solving.status)
        assertFalse(vm.solving.clean)
    }

    @Test
    fun aStreakGrowsWithEachSolvedPuzzleAndEndsAtTheFirstMiss() = runTest(dispatcher) {
        val vm = opened(PuzzleMode.Streak, Puzzles.MATE_IN_1)
        vm.onMove(move("f1f8"))
        advanceUntilIdle()
        assertEquals(1, vm.solving.streak)
        assertNull(vm.solving.ratingChange, "streaks are not rated")

        vm.onNext()
        advanceUntilIdle()
        assertEquals(PuzzleStatus.YOUR_TURN, vm.solving.status)
        vm.onMove(move("d1d6"))
        advanceUntilIdle()
        val over = vm.solving
        assertEquals(PuzzleStatus.STREAK_OVER, over.status)
        assertEquals(1, over.streak)
        assertEquals("Rf8#", over.solutionSan)
        assertEquals(1, progress.progress.value.bestStreak)
        assertEquals(PuzzleRating(), progress.progress.value.rating)

        vm.onNext()
        advanceUntilIdle()
        assertEquals(0, vm.solving.streak)
    }

    @Test
    fun theDailyPuzzleIsMarkedSolvedAndLeadsToTraining() = runTest(dispatcher) {
        val vm = opened(PuzzleMode.Daily, Puzzles.MATE_IN_1)
        vm.onMove(move("f1f8"))
        advanceUntilIdle()
        assertEquals(true, progress.progress.value.daily?.solved)
        assertEquals(listOf(today), practice.days.value, "a finished puzzle is a practice day")
        assertEquals(today, progress.progress.value.daily?.date)
        assertTrue(vm.solving.clean)
        vm.onNext()
        advanceUntilIdle()
        assertEquals(PuzzleMode.Rated, vm.solving.mode)
    }

    @Test
    fun aMissCountsAtOnceEvenIfTheChildLeavesBeforeSolving() = runTest(dispatcher) {
        val vm = opened(PuzzleMode.Rated, Puzzles.FORK)
        vm.onMove(move("g4h6"))
        advanceUntilIdle()
        assertTrue(progress.progress.value.rating.rating < PuzzleRating.START)
        val missed = progress.progress.value.rating
        vm.onMove(move("g4h6"))
        advanceUntilIdle()
        assertEquals(missed, progress.progress.value.rating, "a puzzle is rated once")
    }

    @Test
    fun anotherMateStaysOnTheBoard() = runTest(dispatcher) {
        val vm = opened(PuzzleMode.Rated, "x\t6k1/p4ppp/8/8/8/8/8/2RR2K1 b - - 0 1\ta7a6 c1c8\t500\tbackRankMate")
        vm.onMove(move("d1d8"))
        advanceUntilIdle()
        val state = vm.solving
        assertEquals(PuzzleStatus.SOLVED, state.status)
        assertEquals(move("d1d8"), state.board.lastMove)
        assertTrue(state.board.position.isCheckmate)
    }

    @Test
    fun thePuzzlesCanBeLoadedAgainAfterAFailure() = runTest(dispatcher) {
        var failing = true
        val book = PuzzleBook.parse(Puzzles.MATE_IN_1)
        val vm = opened(PuzzleMode.Rated) {
            check(!failing) { "offline" }
            book
        }
        assertEquals(PuzzleUiState.Unavailable, vm.state.value)
        failing = false
        vm.onReload()
        advanceUntilIdle()
        assertEquals(PuzzleStatus.YOUR_TURN, vm.solving.status)
    }

    @Test
    fun withNoPuzzlesThereIsNothingToSolve() = runTest(dispatcher) {
        assertEquals(PuzzleUiState.Unavailable, opened(PuzzleMode.Rated).state.value)
        assertEquals(
            PuzzleUiState.Unavailable,
            opened(PuzzleMode.Theme(PuzzleTheme.SMOTHERED_MATE), Puzzles.MATE_IN_1).state.value,
        )
    }

    @Test
    fun routesKeepTheirMode() {
        listOf(PuzzleMode.Daily, PuzzleMode.Rated, PuzzleMode.Streak, PuzzleMode.Theme(PuzzleTheme.PIN)).forEach {
            assertEquals(it, PuzzleRoute.of(it).puzzleMode)
        }
    }
}
