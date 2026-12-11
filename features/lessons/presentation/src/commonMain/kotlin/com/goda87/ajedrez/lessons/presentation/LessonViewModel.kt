package com.goda87.ajedrez.lessons.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chessboard.BoardUiState
import com.goda87.ajedrez.chessboard.SquareHighlight
import com.goda87.ajedrez.lessons.domain.FinishLessonUseCase
import com.goda87.ajedrez.lessons.domain.Lesson
import com.goda87.ajedrez.lessons.domain.LessonCatalog
import com.goda87.ajedrez.lessons.domain.Stars
import com.goda87.ajedrez.lessons.domain.StepOutcome
import com.goda87.ajedrez.lessons.domain.StepRun
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.medals.domain.RecordPracticeUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How the current step is going. */
internal enum class LessonStatus {
    PLAYING,
    WRONG,

    /** The step could not be finished; it started again. */
    FAILED,
    STEP_DONE,
    FINISHED,
}

internal sealed interface LessonUiState {
    data object Loading : LessonUiState

    data object NotFound : LessonUiState

    data class Playing(
        val lessonId: String,
        /** 0-based. */
        val step: Int,
        val steps: Int,
        val board: BoardUiState,
        val status: LessonStatus,
        /** Once finished. */
        val stars: Int? = null,
        /** The lesson after this one, if any. */
        val nextLessonId: String? = null,
        /** Moves were made in this step, so starting it again changes something (and costs a slip). */
        val canRestart: Boolean = false,
    ) : LessonUiState
}

/** One lesson, step by step (plan 4). Mistakes and restarts cost stars; the best result is kept per player. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class LessonViewModel(
    private val finishLesson: FinishLessonUseCase,
    private val recordPractice: RecordPracticeUseCase,
    private val logger: Logger,
) : ViewModel() {
    private val _state = MutableStateFlow<LessonUiState>(LessonUiState.Loading)
    val state: StateFlow<LessonUiState> = _state.asStateFlow()

    private var lesson: Lesson? = null
    private var stepIndex = 0
    private var run: StepRun? = null
    private var lastMove: Move? = null
    private var slips = 0
    private var status = LessonStatus.PLAYING

    fun open(lessonId: String) {
        if (lesson?.id == lessonId) return
        val found = LessonCatalog.byId(lessonId)
        if (found == null) {
            _state.value = LessonUiState.NotFound
            return
        }
        lesson = found
        slips = 0
        startStep(0)
    }

    fun onMove(move: Move) {
        val current = run ?: return
        if (status != LessonStatus.PLAYING && status != LessonStatus.WRONG && status != LessonStatus.FAILED) return
        val (next, outcome) = current.play(move)
        when (outcome) {
            StepOutcome.CONTINUE -> {
                run = next
                lastMove = move
                status = LessonStatus.PLAYING
            }

            StepOutcome.WRONG -> {
                slips++
                status = LessonStatus.WRONG
            }

            StepOutcome.FAILED -> {
                slips++
                run = StepRun(current.step)
                lastMove = null
                status = LessonStatus.FAILED
            }

            StepOutcome.DONE -> {
                run = next
                lastMove = move
                viewModelScope.launch { attempt("record the practice") { recordPractice() } }
                status = if (stepIndex == checkNotNull(lesson).steps.lastIndex) finish() else LessonStatus.STEP_DONE
            }
        }
        publish()
    }

    fun onNextStep() {
        if (status == LessonStatus.STEP_DONE) startStep(stepIndex + 1)
    }

    /** Only with moves on the board: a fresh board has nothing to restart, and must not cost a star. */
    fun onRestartStep() {
        val current = run ?: return
        if (status == LessonStatus.FINISHED || status == LessonStatus.STEP_DONE || current.moves == 0) return
        slips++
        run = StepRun(current.step)
        lastMove = null
        status = LessonStatus.PLAYING
        publish()
    }

    private fun startStep(index: Int) {
        stepIndex = index
        run = StepRun(checkNotNull(lesson).steps[index])
        lastMove = null
        status = LessonStatus.PLAYING
        publish()
    }

    private fun finish(): LessonStatus {
        val id = checkNotNull(lesson).id
        val stars = Stars.of(slips)
        viewModelScope.launch { attempt("save the stars of $id") { finishLesson(id, stars) } }
        return LessonStatus.FINISHED
    }

    private suspend fun attempt(what: String, block: suspend () -> Unit) = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (
        @Suppress("TooGenericExceptionCaught") error: Exception,
    ) {
        logger.error(TAG, "Could not $what", error)
    }

    private fun publish() {
        val lesson = lesson ?: return
        val run = run ?: return
        val step = run.step
        val playing = status != LessonStatus.STEP_DONE && status != LessonStatus.FINISHED
        val index = LessonCatalog.lessons.indexOf(lesson)
        _state.value = LessonUiState.Playing(
            lessonId = lesson.id,
            step = stepIndex,
            steps = lesson.steps.size,
            board = BoardUiState(
                position = run.position,
                orientation = step.position.sideToMove,
                movableSides = if (playing) setOf(step.position.sideToMove) else emptySet(),
                lastMove = lastMove,
                highlights = step.target?.takeIf { playing }?.let { mapOf(it to SquareHighlight.HINT) }.orEmpty(),
            ),
            status = status,
            stars = Stars.of(slips).takeIf { status == LessonStatus.FINISHED },
            nextLessonId = LessonCatalog.lessons.getOrNull(index + 1)?.id,
            canRestart = playing && run.moves > 0,
        )
    }

    private companion object {
        const val TAG = "LessonViewModel"
    }
}
