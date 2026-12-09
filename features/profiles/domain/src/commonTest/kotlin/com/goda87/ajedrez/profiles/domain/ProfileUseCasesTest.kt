package com.goda87.ajedrez.profiles.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ProfileUseCasesTest {
    private val owner = RecordingDataOwner()

    @Test
    fun theFirstProfileAdoptsOldDataAndBecomesActive() = runTest {
        val repository = FakeProfileRepository()
        val result = CreateProfileUseCase(repository, setOf(owner))(ProfileDraft(nickname = "  Ana   M "))
        val created = assertIs<SaveProfileResult.Saved>(result).profile
        assertEquals("Ana M", created.nickname)
        assertEquals(listOf(created.id), owner.adopted)
        assertEquals(created.id, repository.activeProfileId.value)
    }

    @Test
    fun laterProfilesStartEmptyAndDoNotTakeOver() = runTest {
        val repository = FakeProfileRepository(profile("a"))
        CreateProfileUseCase(repository, setOf(owner))(ProfileDraft(nickname = "Leo"))
        assertEquals(emptyList(), owner.adopted)
        assertEquals(ProfileId("a"), repository.activeProfileId.value)
        assertEquals(2, repository.profiles.value.size)
    }

    @Test
    fun nicknamesMustBePresentShortAndUnique() = runTest {
        val repository = FakeProfileRepository(profile("a", "Ana"))
        val create = CreateProfileUseCase(repository, emptySet())
        assertEquals(SaveProfileResult.Invalid(NicknameProblem.EMPTY), create(ProfileDraft(nickname = "   ")))
        assertEquals(
            SaveProfileResult.Invalid(NicknameProblem.TOO_LONG),
            create(ProfileDraft(nickname = "x".repeat(17))),
        )
        assertEquals(SaveProfileResult.Invalid(NicknameProblem.TAKEN), create(ProfileDraft(nickname = "ana")))
        assertEquals(1, repository.profiles.value.size)
    }

    @Test
    fun aProfileKeepsItsOwnNicknameWhenEdited() = runTest {
        val repository = FakeProfileRepository(profile("a", "Ana"), profile("b", "Leo"))
        val update = UpdateProfileUseCase(repository)
        val edited = ProfileDraft(nickname = "Ana", avatar = ProfileAvatar.QUEEN)
        assertIs<SaveProfileResult.Saved>(update(ProfileId("a"), edited))
        assertEquals(ProfileAvatar.QUEEN, repository.profiles.value.first().avatar)
        assertEquals(SaveProfileResult.Invalid(NicknameProblem.TAKEN), update(ProfileId("b"), edited))
    }

    @Test
    fun deletingTheActiveProfileHandsTheDeviceToAnotherAndDeletesItsData() = runTest {
        val repository = FakeProfileRepository(profile("a"), profile("b"))
        assertTrue(DeleteProfileUseCase(repository, setOf(owner))(ProfileId("a")))
        assertEquals(listOf(ProfileId("b")), repository.profiles.value.map { it.id })
        assertEquals(ProfileId("b"), repository.activeProfileId.value)
        assertEquals(listOf(ProfileId("a")), owner.deleted)
    }

    @Test
    fun theLastProfileCannotBeDeleted() = runTest {
        val repository = FakeProfileRepository(profile("a"))
        assertFalse(DeleteProfileUseCase(repository, setOf(owner))(ProfileId("a")))
        assertEquals(1, repository.profiles.value.size)
        assertEquals(emptyList(), owner.deleted)
    }

    @Test
    fun profilesMoveOnePlaceWithinBounds() = runTest {
        val repository = FakeProfileRepository(profile("a"), profile("b"), profile("c"))
        val move = MoveProfileUseCase(repository)
        move(ProfileId("c"), -1)
        assertEquals(listOf("a", "c", "b"), repository.profiles.value.map { it.id.value })
        move(ProfileId("a"), -1)
        assertEquals(listOf("a", "c", "b"), repository.profiles.value.map { it.id.value })
    }

    @Test
    fun keysAreScopedPerProfileExceptLegacyData() {
        assertEquals("play.current", null.scopedKey("play.current"))
        assertEquals("profile.a.play.current", ProfileId("a").scopedKey("play.current"))
    }
}
