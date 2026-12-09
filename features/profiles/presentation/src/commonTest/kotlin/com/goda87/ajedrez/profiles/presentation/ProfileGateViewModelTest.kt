package com.goda87.ajedrez.profiles.presentation

import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.profiles.domain.CreateProfileUseCase
import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.ObserveAskingWhoPlaysUseCase
import com.goda87.ajedrez.profiles.domain.ObserveProfilesUseCase
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.SelectProfileUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class ProfileGateViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val owner = RecordingDataOwner()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(repository: FakeProfileRepository) = ProfileGateViewModel(
        observeProfiles = ObserveProfilesUseCase(repository),
        observeAskingWhoPlays = ObserveAskingWhoPlaysUseCase(repository),
        createProfile = CreateProfileUseCase(repository, setOf(owner)),
        selectProfile = SelectProfileUseCase(repository),
        logger = NoOpLogger,
    )

    @Test
    fun theFirstRunCreatesAProfileThatKeepsTheOldGame() = runTest(dispatcher) {
        val repository = FakeProfileRepository()
        val viewModel = viewModel(repository)
        assertIs<ProfileGateUiState.Welcome>(viewModel.state.value)

        viewModel.onCreate()
        advanceUntilIdle()
        assertEquals(NicknameProblem.EMPTY, assertIs<ProfileGateUiState.Welcome>(viewModel.state.value).form.problem)

        viewModel.onFormChange(ProfileDraft(nickname = "Ana"))
        advanceUntilIdle()
        assertEquals(null, assertIs<ProfileGateUiState.Welcome>(viewModel.state.value).form.problem)
        viewModel.onCreate()
        advanceUntilIdle()
        assertEquals(ProfileGateUiState.Ready, viewModel.state.value)
        assertEquals(1, owner.adopted.size)
    }

    @Test
    fun withSeveralProfilesTheGateAsksWhoPlaysFromTheFirstFrame() = runTest(dispatcher) {
        val repository = FakeProfileRepository(profile("a"), profile("b"))
        val viewModel = viewModel(repository)
        assertIs<ProfileGateUiState.WhoPlays>(viewModel.state.value)

        viewModel.onChoose(ProfileId("b"))
        advanceUntilIdle()
        assertEquals(ProfileGateUiState.Ready, viewModel.state.value)
        assertEquals(ProfileId("b"), repository.activeProfileId.value)
    }

    @Test
    fun aSingleProfileGoesStraightToTheAppEvenWhenAsked() = runTest(dispatcher) {
        val repository = FakeProfileRepository(profile("a"))
        repository.askWhoPlays()
        assertEquals(ProfileGateUiState.Ready, viewModel(repository).state.value)
    }

    @Test
    fun addingASecondProfileDoesNotInterruptTheGame() = runTest(dispatcher) {
        val repository = FakeProfileRepository(profile("a"))
        val viewModel = viewModel(repository)
        CreateProfileUseCase(repository, emptySet())(ProfileDraft(nickname = "Leo"))
        advanceUntilIdle()
        assertEquals(ProfileGateUiState.Ready, viewModel.state.value)

        repository.askWhoPlays()
        advanceUntilIdle()
        assertIs<ProfileGateUiState.WhoPlays>(viewModel.state.value)
    }
}
