package com.goda87.ajedrez.profiles.data

import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.SaveProfileResult
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class StoredProfileRepositoryTest {
    private val store = InMemoryKeyValueStore()

    private fun TestScope.repository() = StoredProfileRepository(
        store,
        StandardTestDispatcher(testScheduler),
        NoOpLogger,
    )

    private val ana = ProfileDraft("Ana", ProfileAvatar.QUEEN, ProfileColor.PURPLE, ProfileKind.CHILD)
    private val leo = ProfileDraft("Leo", ProfileAvatar.ROOK, ProfileColor.GREEN, ProfileKind.CHILD)

    private suspend fun ProfileRepository.added(draft: ProfileDraft): PlayerProfile =
        assertIs<SaveProfileResult.Saved>(add(draft)).profile

    @Test
    fun twoQuickTapsCannotCreateTheSameNicknameTwice() = runTest {
        val repository = repository()
        val taken: (List<PlayerProfile>) -> NicknameProblem? = { existing ->
            NicknameProblem.TAKEN.takeIf { existing.any { it.nickname == "Ana" } }
        }
        val results = List(2) { async { repository.add(ana, taken) } }.awaitAll()
        assertEquals(1, results.count { it is SaveProfileResult.Saved })
        assertEquals(listOf("Ana"), repository.profiles.value.map { it.nickname })
    }

    @Test
    fun theFirstProfileIsPreparedBeforeAnyoneSeesIt() = runTest {
        val repository = repository()
        val seen = mutableListOf<List<PlayerProfile>>()
        val profile = assertIs<SaveProfileResult.Saved>(
            repository.add(ana, beforeFirst = { seen += repository.profiles.value }),
        ).profile
        assertEquals(listOf(emptyList()), seen)
        assertEquals(profile.id, repository.activeProfileId.value)
        repository.add(leo, beforeFirst = { error("only for the first profile") })
    }

    @Test
    fun profilesAndTheActiveOneSurviveARestart() = runTest {
        val first = repository()
        first.added(ana)
        val second = first.added(leo)
        first.setActive(second.id)

        val restarted = repository()
        assertEquals(listOf(ana, leo), restarted.profiles.value.map { it.draft })
        assertEquals(second.id, restarted.activeProfileId.value)
    }

    @Test
    fun withSeveralProfilesTheAppAsksWhoPlaysOnEveryStart() = runTest {
        val first = repository()
        val anaProfile = first.added(ana)
        assertFalse(first.askingWhoPlays.value)
        first.added(leo)

        val restarted = repository()
        assertTrue(restarted.askingWhoPlays.value)
        restarted.setActive(anaProfile.id)
        assertFalse(restarted.askingWhoPlays.value)
        restarted.askWhoPlays()
        assertTrue(restarted.askingWhoPlays.value)
    }

    @Test
    fun removingTheActiveProfileFallsBackToTheFirstLeft() = runTest {
        val repository = repository()
        val anaProfile = repository.added(ana)
        val leoProfile = repository.added(leo)
        repository.setActive(leoProfile.id)
        repository.remove(leoProfile.id)
        assertEquals(anaProfile.id, repository.activeProfileId.value)
        repository.remove(anaProfile.id)
        assertNull(repository.activeProfileId.value)
        assertEquals(emptyList(), repository().profiles.value)
    }

    @Test
    fun reorderingIsKept() = runTest {
        val repository = repository()
        val a = repository.added(ana)
        val l = repository.added(leo)
        repository.reorder(listOf(l.id, a.id))
        assertEquals(listOf("Leo", "Ana"), repository().profiles.value.map { it.nickname })
    }

    @Test
    fun unknownValuesFromANewerVersionFallBackToDefaults() = runTest {
        store.putString(
            "profiles.list",
            """[{"id":"x","nickname":"Ana","avatar":"DRAGON","color":"GOLD","kind":"ROBOT","extra":1}]""",
        )
        val profile = repository().profiles.value.single()
        assertEquals(ProfileDraft(nickname = "Ana"), profile.draft)
    }

    @Test
    fun corruptDataStartsWithoutProfiles() = runTest {
        store.putString("profiles.list", "{nope")
        assertEquals(emptyList(), repository().profiles.value)
        assertNull(repository().activeProfileId.value)
    }
}
