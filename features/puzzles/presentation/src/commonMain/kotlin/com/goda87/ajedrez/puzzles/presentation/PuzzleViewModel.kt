package com.goda87.ajedrez.puzzles.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.ArrowKind
import com.goda87.ajedrez.chessboard.BoardArrow
import com.goda87.ajedrez.chessboard.BoardUiState
import com.goda87.ajedrez.chessboard.SquareHighlight
import com.goda87.ajedrez.coach.Motif
import com.goda87.ajedrez.coach.Motifs
import com.goda87.ajedrez.coach.MoveContext
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.medals.domain.RecordPracticeUseCase
import com.goda87.ajedrez.puzzles.domain.DailyPuzzleUseCase
import com.goda87.ajedrez.puzzles.domain.ObservePuzzleProgressUseCase
import com.goda87.ajedrez.puzzles.domain.Puzzle
import com.goda87.ajedrez.puzzles.domain.PuzzleAttempt
import com.goda87.ajedrez.puzzles.domain.PuzzleBook
import com.goda87.ajedrez.puzzles.domain.PuzzleMode
import com.goda87.ajedrez.puzzles.domain.PuzzlePicker
import com.goda87.ajedrez.puzzles.domain.PuzzleStep
import com.goda87.ajedrez.puzzles.domain.PuzzleTheme
import com.goda87.ajedrez.puzzles.domain.RecordPuzzleUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a puzzle is. */
internal enum class PuzzleStatus {
    /** The opponent's setup move is about to be played. */
    SETUP,
    YOUR_TURN,

    /** A right move; the opponent answers in a moment. */
    CORRECT,
    WRONG,
    SOLVED,

    /** Streak mode: a miss (or the solution) ends it. */
    STREAK_OVER,
}

internal sealed interface PuzzleUiState {
    data object Loading : PuzzleUiState

    /** No puzzle to show: the pack could not be read, or nothing matches. */
    data object Unavailable : PuzzleUiState

    data class Solving(
        val mode: PuzzleMode,
        val board: BoardUiState,
        val solver: Side,
        val status: PuzzleStatus,
        /** Streak mode: puzzles solved in a row so far. */
        val streak: Int? = null,
        /** Rounded rating now, and the change the last puzzle made (once finished, rated modes). */
        val rating: Int,
        val ratingChange: Int? = null,
        val canHint: Boolean,
        val canShowSolution: Boolean,
        /** Solved without help. */
        val clean: Boolean = false,
        /** Shown once finished: the puzzle's themes, what the first move did, and the answer if it was missed. */
        val themes: List<PuzzleTheme> = emptyList(),
        val motif: Motif? = null,
        val solutionSan: String? = null,
    ) : PuzzleUiState {
        val isFinished: Boolean get() = status == PuzzleStatus.SOLVED || status == PuzzleStatus.STREAK_OVER
    }
}

/** Everything about the puzzle on screen. [shownPly]: moves on the board, which lags behind during animations. */
internal data class PuzzleModel(
    val mode: PuzzleMode,
    val attempt: PuzzleAttempt,
    val shownPly: Int,
    val status: PuzzleStatus,
    val hint: Int = 0,
    val streak: Int = 0,
    val ratingBefore: Int,
    val ratingAfter: Int? = null,
    /** The first mistake (or the answer shown) was recorded already: see [RecordPuzzleUseCase]. */
    val missRecorded: Boolean = false,
)

/**
 * Solves puzzles in one [PuzzleMode] (plan 4). The screen calls [open] with the route's mode. The opponent's setup
 * move and answers are played after a short pause, so the child sees them happen.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class PuzzleViewModel(
    private val books: PuzzleBookSource,
    private val observeProgress: ObservePuzzleProgressUseCase,
    private val dailyPuzzle: DailyPuzzleUseCase,
    private val record: RecordPuzzleUseCase,
    private val recordPractice: RecordPracticeUseCase,
    private val logger: Logger,
) : ViewModel() {
    private val _state = MutableStateFlow<PuzzleUiState>(PuzzleUiState.Loading)
    val state: StateFlow<PuzzleUiState> = _state.asStateFlow()

    private var book: PuzzleBook = PuzzleBook.EMPTY
    private var model: PuzzleModel? = null
    private var opened: PuzzleMode? = null
    private var animation: Job? = null

    fun open(mode: PuzzleMode) {
        if (opened == mode) return
        opened = mode
        load(mode)
    }

    /** After [PuzzleUiState.Unavailable]: read the pack again (it may have failed to load) and pick a puzzle. */
    fun onReload() {
        opened?.let(::load)
    }

    private fun load(mode: PuzzleMode) {
        _state.value = PuzzleUiState.Loading
        viewModelScope.launch {
            book = attempt("load the puzzles") { books.book() } ?: PuzzleBook.EMPTY
            start(mode, streak = 0)
        }
    }

    fun onMove(move: Move) {
        val current = model ?: return
        if (current.status != PuzzleStatus.YOUR_TURN && current.status != PuzzleStatus.WRONG) return
        val (attempt, step) = current.attempt.play(move)
        when (step) {
            PuzzleStep.WRONG -> {
                if (current.mode == PuzzleMode.Streak) {
                    finishStreak(current.copy(attempt = attempt))
                } else {
                    missed(current.copy(attempt = attempt, status = PuzzleStatus.WRONG))
                }
            }

            PuzzleStep.CORRECT -> {
                // Show the child's move, then the answer.
                val shown = attempt.ply - 1
                update(current.copy(attempt = attempt, shownPly = shown, status = PuzzleStatus.CORRECT, hint = 0))
                animate {
                    delay(REPLY_DELAY_MILLIS)
                    model?.let { update(it.copy(shownPly = it.attempt.ply, status = PuzzleStatus.YOUR_TURN)) }
                }
            }

            PuzzleStep.SOLVED -> {
                solved(current.copy(attempt = attempt, shownPly = attempt.ply, hint = 0))
            }
        }
    }

    /** First the piece to move; then the arrow, which gives the answer away (it counts as not solved). */
    fun onHint() {
        val current = model ?: return
        if (current.status != PuzzleStatus.YOUR_TURN && current.status != PuzzleStatus.WRONG) return
        if (current.hint == 0) {
            update(current.copy(hint = 1))
        } else if (current.mode == PuzzleMode.Streak) {
            finishStreak(current.copy(attempt = current.attempt.copy(solutionShown = true), hint = 2))
        } else {
            missed(current.copy(attempt = current.attempt.copy(solutionShown = true), hint = 2))
        }
    }

    /** The next puzzle: after the daily one, training at the player's level; after a lost streak, a new streak. */
    fun onNext() {
        val current = model ?: return
        if (current.status != PuzzleStatus.SOLVED && current.status != PuzzleStatus.STREAK_OVER) return
        viewModelScope.launch {
            when (current.mode) {
                PuzzleMode.Daily -> {
                    start(PuzzleMode.Rated, streak = 0)
                }

                PuzzleMode.Streak -> {
                    val kept = if (current.status == PuzzleStatus.SOLVED) current.streak else 0
                    start(PuzzleMode.Streak, kept)
                }

                else -> {
                    start(current.mode, streak = 0)
                }
            }
        }
    }

    private suspend fun start(mode: PuzzleMode, streak: Int) {
        val puzzle = attempt("pick a puzzle") { pick(mode, streak) }
        if (puzzle == null) {
            model = null
            _state.value = PuzzleUiState.Unavailable
            return
        }
        val rating = observeProgress().value.rating.rating.roundToInt()
        update(
            PuzzleModel(
                mode = mode,
                attempt = PuzzleAttempt(puzzle),
                shownPly = 0,
                status = PuzzleStatus.SETUP,
                streak = streak,
                ratingBefore = rating,
            ),
        )
        animate {
            delay(SETUP_DELAY_MILLIS)
            model?.let { update(it.copy(shownPly = 1, status = PuzzleStatus.YOUR_TURN)) }
        }
    }

    private suspend fun pick(mode: PuzzleMode, streak: Int): Puzzle? {
        val progress = observeProgress().value
        val rating = progress.rating.rating.roundToInt()
        return when (mode) {
            PuzzleMode.Daily -> dailyPuzzle(book)?.let { book.byId(it.puzzleId) }
            PuzzleMode.Rated -> PuzzlePicker.near(book, rating, progress.recent)
            is PuzzleMode.Theme -> PuzzlePicker.near(book, rating, progress.recent, mode.theme)
            PuzzleMode.Streak -> PuzzlePicker.near(book, PuzzlePicker.streakTarget(streak), progress.recent)
        }
    }

    /**
     * A wrong move or the answer shown: recorded at once, the first time, so leaving the puzzle cannot erase the miss
     * (a later solve no longer changes the rating).
     */
    private fun missed(next: PuzzleModel) {
        update(next.copy(missRecorded = true))
        if (next.missRecorded) return
        viewModelScope.launch { recordFinally("record the miss") { record(next.attempt, next.mode) } }
    }

    private fun solved(done: PuzzleModel) {
        val streak = if (done.mode == PuzzleMode.Streak) done.streak + 1 else done.streak
        update(done.copy(status = PuzzleStatus.SOLVED, streak = streak))
        viewModelScope.launch {
            recordFinally("record the puzzle") {
                record(done.attempt, done.mode, streak)
                recordPractice()
            }
            val after = observeProgress().value.rating.rating.roundToInt()
            model?.takeIf { it.attempt.puzzle == done.attempt.puzzle }?.let { update(it.copy(ratingAfter = after)) }
        }
    }

    private fun finishStreak(over: PuzzleModel) {
        update(over.copy(status = PuzzleStatus.STREAK_OVER, shownPly = over.attempt.ply))
        viewModelScope.launch {
            recordFinally("record the streak") {
                record(over.attempt, PuzzleMode.Streak, over.streak)
                recordPractice()
            }
        }
    }

    /** Records even if the child leaves right away (the ViewModel is cleared): what happened, happened. */
    private suspend fun recordFinally(what: String, block: suspend () -> Unit) {
        withContext(NonCancellable) { attempt(what, block) }
    }

    private fun animate(block: suspend () -> Unit) {
        animation?.cancel()
        animation = viewModelScope.launch { block() }
    }

    private fun update(next: PuzzleModel) {
        model = next
        _state.value = next.toUiState()
    }

    private suspend fun <T> attempt(what: String, block: suspend () -> T): T? = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (
        @Suppress("TooGenericExceptionCaught") error: Exception,
    ) {
        logger.error(TAG, "Could not $what", error)
        null
    }

    private companion object {
        const val TAG = "PuzzleViewModel"
        const val SETUP_DELAY_MILLIS = 600L
        const val REPLY_DELAY_MILLIS = 450L
    }
}

internal fun PuzzleModel.toUiState(): PuzzleUiState.Solving {
    val puzzle = attempt.puzzle
    val finished = status == PuzzleStatus.SOLVED || status == PuzzleStatus.STREAK_OVER
    val waiting = status == PuzzleStatus.YOUR_TURN || status == PuzzleStatus.WRONG
    return PuzzleUiState.Solving(
        mode = mode,
        board = board(waiting),
        solver = puzzle.solver,
        status = status,
        streak = streak.takeIf { mode == PuzzleMode.Streak },
        rating = ratingAfter ?: ratingBefore,
        ratingChange = ratingAfter?.let { it - ratingBefore }?.takeIf { mode != PuzzleMode.Streak },
        canHint = waiting && hint == 0,
        canShowSolution = waiting && hint == 1,
        clean = attempt.isClean,
        themes = if (finished) puzzle.themes.sortedBy { it.ordinal } else emptyList(),
        motif = if (finished) firstMoveMotif(puzzle) else null,
        solutionSan = attempt.expected?.takeIf { status == PuzzleStatus.STREAK_OVER }?.let(attempt.position::san),
    )
}

/** The board at [PuzzleModel.shownPly]; the answer as an arrow once given away, the piece to move as a hint. */
private fun PuzzleModel.board(waiting: Boolean): BoardUiState {
    val puzzle = attempt.puzzle
    val expected = attempt.expected
    val showAnswer = hint >= 2 || status == PuzzleStatus.STREAK_OVER
    val played = attempt.played
    return BoardUiState(
        position = played.take(shownPly).fold(puzzle.start) { position, move -> position.play(move) },
        orientation = puzzle.solver,
        movableSides = if (waiting) setOf(puzzle.solver) else emptySet(),
        lastMove = played.getOrNull(shownPly - 1),
        arrows = listOfNotNull(expected?.takeIf { showAnswer }?.let { BoardArrow(it.from, it.to, ArrowKind.BEST) }),
        highlights = expected?.takeIf { hint == 1 }?.let { mapOf(it.from to SquareHighlight.HINT) }.orEmpty(),
    )
}

/** What the solver's first move did (a fork, a mate…), for the coach to say once it is over. */
private fun firstMoveMotif(puzzle: Puzzle): Motif? {
    val before = puzzle.start.play(puzzle.moves[0])
    val move = puzzle.moves[1]
    return Motifs.detect(MoveContext(before, move, bestMove = move)).firstOrNull { it.isGood }
}
