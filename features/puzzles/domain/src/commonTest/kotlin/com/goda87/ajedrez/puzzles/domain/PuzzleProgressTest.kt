package com.goda87.ajedrez.puzzles.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class FakePuzzleProgress(initial: PuzzleProgress = PuzzleProgress()) : PuzzleProgressRepository {
    override val progress = MutableStateFlow(initial)

    override suspend fun update(transform: (PuzzleProgress) -> PuzzleProgress) {
        progress.value = transform(progress.value)
    }
}

class PuzzleProgressTest {
    private val repository = FakePuzzleProgress()
    private var date = LocalDate(2026, 12, 10)
    private val daily = DailyPuzzleUseCase(repository) { date }
    private val record = RecordPuzzleUseCase(repository)
    private val mateInOne = checkNotNull(Samples.BOOK.byId("39c5s"))

    @Test
    fun theDailyPuzzleStaysAllDayAndChangesTheNext() = runTest {
        val first = assertNotNull(daily(Samples.BOOK))
        assertEquals(first, daily(Samples.BOOK))
        assertEquals(first, repository.progress.value.daily)
        date = LocalDate(2026, 12, 11)
        assertEquals(date, daily(Samples.BOOK)?.date)
    }

    @Test
    fun solvingTheDailyPuzzleMarksItAndRaisesTheRating() = runTest {
        repository.progress.value = PuzzleProgress(daily = DailyPuzzle(date, mateInOne.id))
        val solved = PuzzleAttempt(mateInOne).play(mateInOne.moves[1]).first
        record(solved, PuzzleMode.Daily)
        val progress = repository.progress.value
        assertEquals(true, progress.daily?.solved)
        assertTrue(progress.rating.rating > PuzzleRating.START)
        assertEquals(listOf(mateInOne.id), progress.recent)
        assertEquals(1, progress.solved)
    }

    @Test
    fun aMistakeLowersTheRatingEvenIfSolvedLater() = runTest {
        val attempt = PuzzleAttempt(mateInOne, mistakes = 1).play(mateInOne.moves[1]).first
        record(attempt, PuzzleMode.Rated)
        assertTrue(repository.progress.value.rating.rating < PuzzleRating.START)
        assertEquals(1, repository.progress.value.solved)
    }

    @Test
    fun aStreakKeepsTheRatingAndRemembersTheBest() = runTest {
        record(PuzzleAttempt(mateInOne, mistakes = 1), PuzzleMode.Streak, streak = 7)
        record(PuzzleAttempt(mateInOne, mistakes = 1), PuzzleMode.Streak, streak = 3)
        assertEquals(PuzzleRating(), repository.progress.value.rating)
        assertEquals(7, repository.progress.value.bestStreak)
    }

    @Test
    fun theSolvedDailyPuzzleCannotBeReplayedForPoints() = runTest {
        repository.progress.value = PuzzleProgress(daily = DailyPuzzle(date, mateInOne.id))
        val solved = PuzzleAttempt(mateInOne).play(mateInOne.moves[1]).first
        record(solved, PuzzleMode.Daily)
        val once = repository.progress.value
        record(solved, PuzzleMode.Daily)
        record(solved, PuzzleMode.Daily)
        assertEquals(once.rating, repository.progress.value.rating)
        assertEquals(1, repository.progress.value.solved)
    }

    @Test
    fun aMissIsKeptEvenIfTheChildLeavesAndSolvesItCleanlyLater() = runTest {
        repository.progress.value = PuzzleProgress(daily = DailyPuzzle(date, mateInOne.id))
        // The first mistake is recorded at once.
        record(PuzzleAttempt(mateInOne, mistakes = 1), PuzzleMode.Daily)
        val missed = repository.progress.value
        assertTrue(missed.rating.rating < PuzzleRating.START)
        assertEquals(false, missed.daily?.solved)
        assertEquals(0, missed.solved)

        val clean = PuzzleAttempt(mateInOne).play(mateInOne.moves[1]).first
        record(clean, PuzzleMode.Daily)
        assertEquals(missed.rating, repository.progress.value.rating)
        assertEquals(true, repository.progress.value.daily?.solved)
        assertEquals(1, repository.progress.value.solved)
    }

    @Test
    fun theHighestRatingIsKeptWhenTheRatingDrops() = runTest {
        val solved = PuzzleAttempt(mateInOne).play(mateInOne.moves[1]).first
        record(solved, PuzzleMode.Rated)
        val peak = repository.progress.value.rating.rating
        val other = checkNotNull(Samples.BOOK.byId("7rWwx"))
        record(PuzzleAttempt(other, mistakes = 1), PuzzleMode.Rated)
        assertTrue(repository.progress.value.rating.rating < peak)
        assertEquals(peak, repository.progress.value.peakRating)
    }
}
