package com.goda87.ajedrez.medals.presentation

import com.goda87.ajedrez.lessons.domain.LessonCatalog
import com.goda87.ajedrez.lessons.domain.LessonProgress
import com.goda87.ajedrez.lessons.domain.LessonProgressRepository
import com.goda87.ajedrez.lessons.domain.ObserveLessonProgressUseCase
import com.goda87.ajedrez.medals.domain.Medal
import com.goda87.ajedrez.medals.domain.ObservePracticeStreakUseCase
import com.goda87.ajedrez.medals.domain.ObservePracticeUseCase
import com.goda87.ajedrez.medals.domain.PracticeRepository
import com.goda87.ajedrez.puzzles.domain.ObservePuzzleProgressUseCase
import com.goda87.ajedrez.puzzles.domain.PuzzleProgress
import com.goda87.ajedrez.puzzles.domain.PuzzleProgressRepository
import com.goda87.ajedrez.puzzles.domain.PuzzleRating
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

class MedalsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val puzzles = object : PuzzleProgressRepository {
        override val progress = MutableStateFlow(PuzzleProgress())

        override suspend fun update(transform: (PuzzleProgress) -> PuzzleProgress) = Unit
    }
    private val lessons = object : LessonProgressRepository {
        override val progress = MutableStateFlow(LessonProgress())

        override suspend fun update(transform: (LessonProgress) -> LessonProgress) = Unit
    }
    private val practice = object : PracticeRepository {
        override val days = MutableStateFlow(emptyList<LocalDate>())

        override suspend fun record(day: LocalDate) = Unit
    }

    private val today = MutableStateFlow(LocalDate(2026, 12, 10))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun medalsAndTheStreakFollowTheProgress() = runTest(dispatcher) {
        val vm = MedalsViewModel(
            ObservePuzzleProgressUseCase(puzzles),
            ObserveLessonProgressUseCase(lessons),
            ObservePracticeUseCase(practice),
            ObservePracticeStreakUseCase(practice, { today.value }, { today }),
        )
        backgroundScope.launch { vm.state.collect {} }
        assertEquals(emptySet(), vm.state.value.earned)

        lessons.progress.value = LessonProgress(LessonCatalog.lessons.associate { it.id to 3 })
        puzzles.progress.value = PuzzleProgress(rating = PuzzleRating(812.0, 90.0), solved = 12, bestStreak = 5)
        practice.days.value = listOf(LocalDate(2026, 12, 7), LocalDate(2026, 12, 8), LocalDate(2026, 12, 10))
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals(3, state.streak)
        assertTrue(Medal.ALL_THE_STARS in state.earned)
        assertTrue(Medal.PUZZLES_10 in state.earned && Medal.PUZZLES_50 !in state.earned)
        assertTrue(Medal.STREAK_5 in state.earned && Medal.LEVEL_800 in state.earned)
        assertTrue(Medal.DAYS_3 in state.earned && Medal.DAYS_7 !in state.earned)
    }

    private fun TestScope.subscribed(): MedalsViewModel {
        val vm = MedalsViewModel(
            ObservePuzzleProgressUseCase(puzzles),
            ObserveLessonProgressUseCase(lessons),
            ObservePracticeUseCase(practice),
            ObservePracticeStreakUseCase(practice, { today.value }, { today }),
        )
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test
    fun aLevelReachedStaysEarnedWhenTheRatingDrops() = runTest(dispatcher) {
        val vm = subscribed()
        puzzles.progress.value = PuzzleProgress(rating = PuzzleRating(790.0, 90.0), peakRating = 812.0)
        advanceUntilIdle()
        assertTrue(Medal.LEVEL_800 in vm.state.value.earned)
    }

    @Test
    fun starsOfLessonsTheAppNoLongerHasDoNotCount() = runTest(dispatcher) {
        val vm = subscribed()
        val all = LessonCatalog.lessons.map { it.id }
        lessons.progress.value = LessonProgress((all.drop(1) + "renamed").associateWith { 3 })
        advanceUntilIdle()
        assertTrue(Medal.ALL_THE_LESSONS !in vm.state.value.earned)
        assertTrue(Medal.ALL_THE_STARS !in vm.state.value.earned)
    }

    @Test
    fun theStreakEndsAtMidnightWhileTheScreenIsOpen() = runTest(dispatcher) {
        val vm = subscribed()
        practice.days.value = listOf(LocalDate(2026, 12, 9), LocalDate(2026, 12, 10))
        advanceUntilIdle()
        assertEquals(2, vm.state.value.streak)
        today.value = LocalDate(2026, 12, 13)
        advanceUntilIdle()
        assertEquals(0, vm.state.value.streak)
    }
}
