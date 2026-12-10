package com.goda87.ajedrez.lessons.data

import com.goda87.ajedrez.lessons.domain.LessonProgress
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class StoredLessonProgressRepositoryTest {
    private val store = InMemoryKeyValueStore()
    private val profiles = ActiveProfileOnly(ProfileId("ana"))

    private fun TestScope.repository() = StoredLessonProgressRepository(
        store = store,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        logger = NoOpLogger,
        profiles = profiles,
        scope = backgroundScope,
    )

    private val progress = LessonProgress(mapOf("rook" to 3, "ladder" to 1))

    @Test
    fun eachProfileKeepsItsStars() = runTest {
        repository().update { progress }
        assertEquals(progress, repository().progress.value)
        val repository = repository()
        profiles.activeProfileId.value = ProfileId("leo")
        runCurrent()
        assertEquals(LessonProgress(), repository.progress.value)
    }

    @Test
    fun unreadableStarsStartOverAndADeletedProfileTakesThemWithIt() = runTest {
        store.putString(ProfileId("ana").scopedKey(LessonKeys.PROGRESS), "nope")
        assertEquals(LessonProgress(), repository().progress.value)
        repository().update { progress }
        LessonsProfileData(store, StandardTestDispatcher(testScheduler)).deleteDataOf(ProfileId("ana"))
        assertEquals(LessonProgress(), repository().progress.value)
    }
}
