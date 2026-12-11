package com.goda87.ajedrez.medals.data

import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.medals.domain.PracticeStreak
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

class StoredPracticeRepositoryTest {
    private val store = InMemoryKeyValueStore()
    private val profiles = ActiveProfileOnly(ProfileId("ana"))

    private fun TestScope.repository() = StoredPracticeRepository(
        store = store,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        logger = NoOpLogger,
        profiles = profiles,
        scope = backgroundScope,
    )

    @Test
    fun daysAreKeptSortedOncePerProfile() = runTest {
        val repository = repository()
        repository.record(LocalDate(2026, 12, 3))
        repository.record(LocalDate(2026, 12, 1))
        repository.record(LocalDate(2026, 12, 3))
        assertEquals(listOf(LocalDate(2026, 12, 1), LocalDate(2026, 12, 3)), repository().days.value)
        profiles.activeProfileId.value = ProfileId("leo")
        runCurrent()
        assertEquals(emptyList(), repository.days.value)
    }

    @Test
    fun unreadableDaysStartOverAndGoWithTheProfile() = runTest {
        store.putString(ProfileId("ana").scopedKey(MedalKeys.PRACTICE), "[\"not a date\"]")
        assertEquals(emptyList(), repository().days.value)
        repository().record(LocalDate(2026, 12, 1))
        MedalsProfileData(store, StandardTestDispatcher(testScheduler)).deleteDataOf(ProfileId("ana"))
        assertEquals(emptyList(), repository().days.value)
    }

    @Test
    fun oldDaysAreKeptSoTheBestStreakStays() = runTest {
        val repository = repository()
        val start = LocalDate(2020, 1, 1)
        repeat(30) { repository.record(start.plus(it, DateTimeUnit.DAY)) }
        // Years of practising every third day afterwards.
        repeat(400) { repository.record(start.plus(40 + it * 3, DateTimeUnit.DAY)) }
        assertEquals(30, PracticeStreak.best(repository().days.value))
    }
}
