package com.goda87.ajedrez.medals.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class MedalsTest {
    private fun day(d: Int) = LocalDate(2026, 12, d)

    @Test
    fun aRestDayKeepsTheStreakAndTwoEndIt() {
        val days = listOf(day(1), day(2), day(4), day(5), day(8), day(9))
        assertEquals(4, PracticeStreak.best(days), "1, 2, (3 off), 4, 5")
        assertEquals(2, PracticeStreak.current(days, day(10)))
        assertEquals(2, PracticeStreak.current(days, day(11)), "the 10th is a rest day")
        assertEquals(0, PracticeStreak.current(days, day(12)))
        assertEquals(0, PracticeStreak.current(emptyList(), day(1)))
        assertEquals(0, PracticeStreak.best(emptyList()))
    }

    @Test
    fun practiceIsRecordedOncePerDay() = runTest {
        val repository = object : PracticeRepository {
            override val days = MutableStateFlow(emptyList<LocalDate>())

            override suspend fun record(day: LocalDate) {
                days.value = days.value + day
            }
        }
        var today = day(1)
        val record = RecordPracticeUseCase(repository) { today }
        record()
        record()
        today = day(2)
        record()
        assertEquals(listOf(day(1), day(2)), repository.days.value)
    }

    @Test
    fun medalsFollowTheMilestones() {
        assertEquals(emptySet(), Medal.earnedWith(MedalFacts(lessonsTotal = 12)))
        val earned = Medal.earnedWith(
            MedalFacts(
                lessonsFinished = 12,
                lessonsTotal = 12,
                perfectLessons = 11,
                puzzlesSolved = 55,
                bestPuzzleStreak = 10,
                puzzleRating = 1001,
                bestPracticeStreak = 7,
            ),
        )
        assertTrue(Medal.ALL_THE_LESSONS in earned && Medal.ALL_THE_STARS !in earned)
        assertTrue(Medal.PUZZLES_50 in earned && Medal.PUZZLES_200 !in earned)
        assertTrue(Medal.STREAK_10 in earned && Medal.STREAK_20 !in earned)
        assertTrue(Medal.LEVEL_1000 in earned && Medal.LEVEL_1200 !in earned)
        assertTrue(Medal.DAYS_7 in earned && Medal.DAYS_30 !in earned)
        assertTrue(Medal.HALF_THE_LESSONS in Medal.earnedWith(MedalFacts(lessonsFinished = 6, lessonsTotal = 12)))
    }
}
