package com.goda87.ajedrez.lessons.presentation

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.lessons.domain.FinishLessonUseCase
import com.goda87.ajedrez.lessons.domain.LessonCatalog
import com.goda87.ajedrez.lessons.domain.LessonProgress
import com.goda87.ajedrez.lessons.domain.LessonProgressRepository
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.medals.domain.PracticeRepository
import com.goda87.ajedrez.medals.domain.RecordPracticeUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

class FakeLessonProgress : LessonProgressRepository {
    override val progress = MutableStateFlow(LessonProgress())

    override suspend fun update(transform: (LessonProgress) -> LessonProgress) {
        progress.value = transform(progress.value)
    }
}

class FakePractice : PracticeRepository {
    override val days = MutableStateFlow(emptyList<LocalDate>())

    override suspend fun record(day: LocalDate) {
        days.value = days.value + day
    }
}

class LessonViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val progress = FakeLessonProgress()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun move(uci: String) = requireNotNull(Move.parseUci(uci))

    private val practice = FakePractice()

    private fun opened(id: String) = LessonViewModel(
        FinishLessonUseCase(progress),
        RecordPracticeUseCase(practice) { LocalDate(2026, 12, 10) },
        NoOpLogger,
    ).also { it.open(id) }

    private val LessonViewModel.playing get() = assertIs<LessonUiState.Playing>(state.value)

    @Test
    fun aLessonGoesStepByStepAndEndsWithStars() = runTest(dispatcher) {
        val vm = opened("check")
        assertEquals(0, vm.playing.step)
        assertEquals(2, vm.playing.steps)
        assertEquals(setOf(Side.WHITE), vm.playing.board.movableSides)

        vm.onMove(move("a1a8"))
        assertEquals(LessonStatus.STEP_DONE, vm.playing.status)
        assertEquals(emptySet(), vm.playing.board.movableSides)
        vm.onNextStep()
        assertEquals(1, vm.playing.step)

        vm.onMove(move("e4f6"))
        advanceUntilIdle()
        assertEquals(LessonStatus.FINISHED, vm.playing.status)
        assertEquals(3, vm.playing.stars)
        assertEquals("checkmate", vm.playing.nextLessonId)
        assertEquals(mapOf("check" to 3), progress.progress.value.stars)
        assertEquals(listOf(LocalDate(2026, 12, 10)), practice.days.value, "once per day")
    }

    @Test
    fun aMistakeCostsAStar() = runTest(dispatcher) {
        val vm = opened("values")
        vm.onMove(move("d5c6"))
        assertEquals(LessonStatus.WRONG, vm.playing.status)
        assertFalse(vm.playing.canRestart, "a one-move step has nothing to restart")
        vm.onRestartStep()
        vm.onMove(move("d5e6"))
        advanceUntilIdle()
        assertEquals(2, vm.playing.stars)
        assertEquals(2, progress.progress.value.stars["values"])
    }

    @Test
    fun onlyARestartWithMovesOnTheBoardCostsAStar() = runTest(dispatcher) {
        val vm = opened("rook")
        assertFalse(vm.playing.canRestart)
        vm.onRestartStep()
        vm.onRestartStep()
        vm.onMove(move("d1d6"))
        assertTrue(vm.playing.canRestart)
        vm.onRestartStep()
        assertFalse(vm.playing.canRestart)
        listOf("d1d6", "d6g6", "g6g2").forEach { vm.onMove(move(it)) }
        vm.onNextStep()
        listOf("e1e4", "e4b4", "b4b7", "b7b2").forEach { vm.onMove(move(it)) }
        advanceUntilIdle()
        assertEquals(2, vm.playing.stars, "one restart, one star")
    }

    @Test
    fun aFailedStepStartsAgain() = runTest(dispatcher) {
        // The rook goes where the g2 pawn takes it, giving check: the step starts again.
        val vm = opened("rook")
        vm.onMove(move("d1h1"))
        assertEquals(LessonStatus.FAILED, vm.playing.status)
        assertEquals(LessonCatalog.byId("rook")?.steps?.first()?.position, vm.playing.board.position)
        assertEquals(setOf(Side.WHITE), vm.playing.board.movableSides)
    }

    @Test
    fun theTargetToCaptureIsMarked() {
        val vm = opened("values")
        assertEquals(setOf("e6"), vm.playing.board.highlights.keys.map { it.name }.toSet())
    }

    @Test
    fun theLastLessonHasNoNextOneAndUnknownLessonsAreNotFound() {
        assertNull(opened(LessonCatalog.lessons.last().id).playing.nextLessonId)
        assertEquals(LessonUiState.NotFound, opened("nope").state.value)
    }

    @Test
    fun everyLessonHasATitleAndATextPerStep() {
        LessonCatalog.lessons.forEach { lesson ->
            assertEquals(lesson.steps.size, lessonTexts[lesson.id]?.steps?.size, lesson.id)
        }
        assertEquals(LessonCatalog.lessons.map { it.id }.toSet(), lessonTexts.keys)
    }
}
