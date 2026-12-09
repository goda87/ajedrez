package com.goda87.ajedrez.profiles.presentation

import app.cash.turbine.test
import com.goda87.ajedrez.profiles.domain.AskWhoPlaysUseCase
import com.goda87.ajedrez.profiles.domain.CreateProfileUseCase
import com.goda87.ajedrez.profiles.domain.DeleteProfileUseCase
import com.goda87.ajedrez.profiles.domain.MoveProfileUseCase
import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.ObserveActiveProfileUseCase
import com.goda87.ajedrez.profiles.domain.ObserveProfilesUseCase
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.UpdateProfileUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class ProfilesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val owner = RecordingDataOwner()
    private val repository = FakeProfileRepository(profile("a", "Ana"), profile("b", "Leo"))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = ProfilesViewModel(
        observeProfiles = ObserveProfilesUseCase(repository),
        observeActiveProfile = ObserveActiveProfileUseCase(repository),
        createProfile = CreateProfileUseCase(repository, setOf(owner)),
        updateProfile = UpdateProfileUseCase(repository),
        deleteProfile = DeleteProfileUseCase(repository, setOf(owner)),
        moveProfile = MoveProfileUseCase(repository),
        askWhoPlays = AskWhoPlaysUseCase(repository),
    )

    @Test
    fun rowsShowWhoIsPlayingAndWhereEachCanMove() = runTest(dispatcher) {
        viewModel().state.test {
            skipItems(1)
            val rows = awaitItem().rows
            assertEquals(listOf("Ana", "Leo"), rows.map { it.profile.nickname })
            assertEquals(listOf(true, false), rows.map { it.isActive })
            assertEquals(listOf(false, true), rows.map { it.canMoveUp })
            assertEquals(listOf(true, false), rows.map { it.canMoveDown })
        }
    }

    @Test
    fun aNewProfileSuggestsAnUnusedColorAndRejectsATakenNickname() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.state.test {
            skipItems(2)
            viewModel.onAdd()
            val editor = assertNotNull(awaitItem().editor)
            assertNull(editor.editing)
            assertEquals(ProfileColor.RED, editor.form.draft.color) // the fakes are BLUE

            viewModel.onFormChange(editor.form.draft.copy(nickname = "leo"))
            skipItems(1)
            viewModel.onSave()
            advanceUntilIdle()
            assertEquals(NicknameProblem.TAKEN, awaitItem().editor?.form?.problem)

            viewModel.onFormChange(editor.form.draft.copy(nickname = "Max"))
            skipItems(1)
            viewModel.onSave()
            advanceUntilIdle()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf("Ana", "Leo", "Max"), repository.profiles.value.map { it.nickname })
        assertNull(viewModel.state.value.editor)
    }

    @Test
    fun deletingAsksTwiceThenDeletesTheProfileAndItsData() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.state.test {
            skipItems(2)
            viewModel.onEdit(ProfileId("b"))
            assertTrue(assertNotNull(awaitItem().editor).canDelete)
            viewModel.onDelete()
            assertFalse(assertNotNull(awaitItem().deleting).sure)
            viewModel.onDeleteConfirmed()
            assertTrue(assertNotNull(awaitItem().deleting).sure)
            assertEquals(2, repository.profiles.value.size)
            viewModel.onDeleteConfirmed()
            advanceUntilIdle()
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf("Ana"), repository.profiles.value.map { it.nickname })
        assertEquals(listOf(ProfileId("b")), owner.deleted)
    }

    @Test
    fun theLastProfileOffersNoDelete() = runTest(dispatcher) {
        repository.profiles.value = repository.profiles.value.take(1)
        val viewModel = viewModel()
        viewModel.state.test {
            skipItems(2)
            viewModel.onEdit(ProfileId("a"))
            assertFalse(assertNotNull(awaitItem().editor).canDelete)
        }
    }

    @Test
    fun switchingPlayerAsksTheGate() = runTest(dispatcher) {
        repository.askingWhoPlays.value = false
        viewModel().onSwitchPlayer()
        assertTrue(repository.askingWhoPlays.value)
    }
}
