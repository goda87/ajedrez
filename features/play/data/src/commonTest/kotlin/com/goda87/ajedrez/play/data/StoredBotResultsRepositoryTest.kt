package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.play.domain.BotOutcome
import com.goda87.ajedrez.play.domain.BotRecord
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class StoredBotResultsRepositoryTest {
    private val store = InMemoryKeyValueStore()
    private val profiles = ActiveProfileOnly(ProfileId("ana"))

    private fun TestScope.repository() = StoredBotResultsRepository(
        store = store,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        logger = NoOpLogger,
        profiles = profiles,
        scope = backgroundScope,
    )

    @Test
    fun resultsSurviveARestart() = runTest {
        val repository = repository()
        repository.record("ant", BotOutcome.WIN)
        repository.record("ant", BotOutcome.DRAW)
        repository.record("owl", BotOutcome.LOSS)
        val expected = mapOf("ant" to BotRecord(wins = 1, draws = 1), "owl" to BotRecord(losses = 1))
        assertEquals(expected, repository().records.value)
    }

    @Test
    fun aReplacedResultIsTakenBack() = runTest {
        val repository = repository()
        repository.record("ant", BotOutcome.LOSS)
        repository.record("ant", BotOutcome.WIN, replacing = BotOutcome.LOSS)
        assertEquals(mapOf("ant" to BotRecord(wins = 1)), repository().records.value)
    }

    @Test
    fun eachProfileHasItsOwnResults() = runTest {
        val repository = repository()
        repository.record("ant", BotOutcome.WIN)

        profiles.activeProfileId.value = ProfileId("leo")
        runCurrent()
        assertEquals(emptyMap(), repository.records.value)
        repository.record("owl", BotOutcome.WIN)

        profiles.activeProfileId.value = ProfileId("ana")
        runCurrent()
        assertEquals(mapOf("ant" to BotRecord(wins = 1)), repository.records.value)
    }

    @Test
    fun deletingAProfileDeletesItsResults() = runTest {
        repository().record("ant", BotOutcome.WIN)
        PlayProfileData(store, StandardTestDispatcher(testScheduler)).deleteDataOf(ProfileId("ana"))
        assertNull(store.getString(ProfileId("ana").scopedKey(PlayKeys.BOTS)))
        assertEquals(emptyMap(), repository().records.value)
    }

    @Test
    fun unreadableResultsCountAsNone() = runTest {
        store.putString(ProfileId("ana").scopedKey(PlayKeys.BOTS), "{not json")
        assertEquals(emptyMap(), repository().records.value)
    }
}
