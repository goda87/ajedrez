package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.CoachWarnings
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class StoredCoachSettingsRepositoryTest {
    private val store = InMemoryKeyValueStore()
    private val profiles = ActiveProfileOnly(ProfileId("ana")).apply {
        this.profiles.value = listOf(profile("ana", ProfileKind.CHILD), profile("dad", ProfileKind.ADULT))
    }

    private fun profile(id: String, kind: ProfileKind) =
        PlayerProfile(ProfileId(id), id, ProfileAvatar.KNIGHT, ProfileColor.BLUE, kind)

    private fun TestScope.repository() = StoredCoachSettingsRepository(
        store = store,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        logger = NoOpLogger,
        profiles = profiles,
        scope = backgroundScope,
    )

    @Test
    fun childrenGetTheCoachAndAdultsDoNotUntilTheyChoose() = runTest {
        val repository = repository()
        assertEquals(CoachSettings.forChild, repository.settings.value)

        profiles.activeProfileId.value = ProfileId("dad")
        runCurrent()
        assertEquals(CoachSettings.forAdult, repository.settings.value)
        assertEquals(CoachWarnings.NEVER, repository.settings.value.warnings)
    }

    @Test
    fun eachProfileKeepsItsOwnChoiceAcrossRestarts() = runTest {
        val custom = CoachSettings(enabled = true, warnings = CoachWarnings.ALWAYS, showThreats = true)
        repository().save(custom)
        assertEquals(custom, repository().settings.value)

        val repository = repository()
        profiles.activeProfileId.value = ProfileId("dad")
        runCurrent()
        assertEquals(CoachSettings.forAdult, repository.settings.value)
        profiles.activeProfileId.value = ProfileId("ana")
        runCurrent()
        assertEquals(custom, repository.settings.value)
    }

    @Test
    fun aSaveQueuedBeforeASwitchLandsUnderTheProfileItWasFor() = runTest {
        val repository = repository()
        runCurrent()
        val forAna = CoachSettings(enabled = false, warnings = CoachWarnings.NEVER)
        // The switch to dad is signalled, but its reload has not taken the lock yet when Ana's save runs.
        profiles.activeProfileId.value = ProfileId("dad")
        repository.save(forAna)
        runCurrent()
        assertEquals(CoachSettings.forAdult, repository.settings.value, "dad keeps his own")
        assertEquals(forAna, repository.settingsOf("ana"))
        assertEquals(CoachSettings.forAdult, repository.settingsOf("dad"), "nothing written under dad")
    }

    @Test
    fun unreadableSettingsFallBackToTheDefault() = runTest {
        store.putString(ProfileId("ana").scopedKey(PlayKeys.COACH), "{nonsense")
        assertEquals(CoachSettings.forChild, repository().settings.value)
    }

    @Test
    fun anyProfilesSettingsCanBeReadForATwoPlayerGame() = runTest {
        val custom = CoachSettings(enabled = true, warnings = CoachWarnings.NEVER)
        repository().save(custom)
        profiles.activeProfileId.value = ProfileId("dad")
        val repository = repository()
        assertEquals(custom, repository.settingsOf("ana"))
        assertEquals(CoachSettings.forAdult, repository.settingsOf("dad"))
    }

    @Test
    fun aDeletedProfilesSideIsNotCoached() = runTest {
        assertEquals(CoachSettings.forAdult, repository().settingsOf("gone"))
    }

    @Test
    fun whoeverHearsOfNewSettingsReadsThemToo() = runTest {
        val repository = repository()
        val off = CoachSettings.forChild.copy(enabled = false)
        var read: CoachSettings? = null
        backgroundScope.launch {
            repository.settings.drop(1).collect { read = repository.settingsOf("ana") }
        }
        runCurrent()
        repository.save(off)
        runCurrent()
        assertEquals(off, read)
    }
}
