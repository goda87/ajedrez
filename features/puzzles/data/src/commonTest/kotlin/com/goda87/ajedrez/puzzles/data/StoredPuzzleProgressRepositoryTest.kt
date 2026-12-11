package com.goda87.ajedrez.puzzles.data

import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.puzzles.domain.DailyPuzzle
import com.goda87.ajedrez.puzzles.domain.PuzzleProgress
import com.goda87.ajedrez.puzzles.domain.PuzzleRating
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class StoredPuzzleProgressRepositoryTest {
    private val store = InMemoryKeyValueStore()
    private val profiles = ActiveProfileOnly(ProfileId("ana"))

    private fun TestScope.repository() = StoredPuzzleProgressRepository(
        store = store,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        logger = NoOpLogger,
        profiles = profiles,
        scope = backgroundScope,
    )

    private val progress = PuzzleProgress(
        rating = PuzzleRating(712.5, 120.0),
        recent = listOf("a", "b"),
        solved = 9,
        bestStreak = 4,
        daily = DailyPuzzle(LocalDate(2026, 12, 10), "b", solved = true),
    )

    @Test
    fun eachProfileKeepsItsProgressAcrossRestarts() = runTest {
        repository().update { progress }
        assertEquals(progress, repository().progress.value)

        val repository = repository()
        profiles.activeProfileId.value = ProfileId("leo")
        runCurrent()
        assertEquals(PuzzleProgress(), repository.progress.value)
        profiles.activeProfileId.value = ProfileId("ana")
        runCurrent()
        assertEquals(progress, repository.progress.value)
    }

    @Test
    fun unreadableProgressStartsOver() = runTest {
        store.putString(ProfileId("ana").scopedKey(PuzzleKeys.PROGRESS), "{broken")
        assertEquals(PuzzleProgress(), repository().progress.value)
    }

    @Test
    fun aDeletedProfileTakesItsPuzzlesWithIt() = runTest {
        repository().update { progress }
        PuzzlesProfileData(store, StandardTestDispatcher(testScheduler)).deleteDataOf(ProfileId("ana"))
        assertEquals(PuzzleProgress(), repository().progress.value)
    }
}
