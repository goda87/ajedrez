package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.play.domain.ArchivedGame
import com.goda87.ajedrez.play.domain.BotInfo
import com.goda87.ajedrez.play.domain.BotOutcome
import com.goda87.ajedrez.play.domain.BotPlayer
import com.goda87.ajedrez.play.domain.BotRecord
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.ListBotsUseCase
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.LocalGameRepository
import com.goda87.ajedrez.play.domain.ObserveBotProgressUseCase
import com.goda87.ajedrez.play.domain.ObserveCoachSettingsUseCase
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.domain.StartNewGameUseCase
import com.goda87.ajedrez.play.domain.UpdateCoachSettingsUseCase
import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.ObserveActiveProfileUseCase
import com.goda87.ajedrez.profiles.domain.ObserveProfilesUseCase
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.SaveProfileResult
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class NewGameViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val games = object : LocalGameRepository {
        override val current = MutableStateFlow(LocalGame())

        override suspend fun update(transform: (LocalGame) -> LocalGame) {
            current.value = transform(current.value)
        }

        override suspend fun archived(): List<ArchivedGame> = emptyList()

        override suspend fun archive(game: ArchivedGame) = Unit
    }
    private val bots = object : BotPlayer {
        override val bots = listOf(BotInfo("ant", 150), BotInfo("owl", 650))

        override suspend fun chooseMove(botId: String, game: Game): Move = game.position.legalMoves.first()
    }
    private val results = FakeBotResults()
    private val coachSettings = FakeCoachSettings(CoachSettings.forChild)
    private val profiles = Profiles(profile("ana", "Ana"), profile("leo", "Leo"), profile("eva", "Eva"))

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = NewGameViewModel(
        ListBotsUseCase(bots),
        ObserveLocalGameUseCase(games),
        ObserveProfilesUseCase(profiles),
        ObserveActiveProfileUseCase(profiles),
        ObserveBotProgressUseCase(bots, results),
        ObserveCoachSettingsUseCase(coachSettings),
        UpdateCoachSettingsUseCase(coachSettings),
        StartNewGameUseCase(games),
        NoOpLogger,
    )

    @Test
    fun beatenBotsAndTheNextChallengeAreShown() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals("ant", viewModel.state.value.progress.nextBotId)

        results.record("ant", BotOutcome.WIN)
        advanceUntilIdle()
        assertEquals(BotRecord(wins = 1), viewModel.state.value.progress.records["ant"])
        assertEquals("owl", viewModel.state.value.progress.nextBotId)
    }

    @Test
    fun theActivePlayerHasWhiteAndTheNextOneBlack() = runTest(dispatcher) {
        profiles.activeProfileId.value = ProfileId("leo")
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(listOf("Ana", "Leo", "Eva"), viewModel.state.value.playerNames)
        assertEquals(Players(white = "Leo", black = "Ana"), viewModel.state.value.players)
    }

    @Test
    fun pickingTheOtherSidesPlayerSwapsThemAndGuestsAreAllowed() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onPlayerChange(Side.BLACK, "Ana")
        assertEquals(Players(white = "Leo", black = "Ana"), viewModel.state.value.players)
        viewModel.onPlayerChange(Side.WHITE, null)
        assertEquals(Players(white = null, black = "Ana"), viewModel.state.value.players)
        viewModel.onPlayerChange(Side.WHITE, "Eva")

        viewModel.onPassAndPlay()
        advanceUntilIdle()
        assertEquals(
            Players(white = "Eva", black = "Ana", whiteProfile = "eva", blackProfile = "ana"),
            games.current.value.players,
        )
    }

    @Test
    fun bothPlayersCanBeGuests() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onPlayerChange(Side.WHITE, null)
        viewModel.onPlayerChange(Side.BLACK, null)
        assertEquals(Players(), viewModel.state.value.players)

        viewModel.onPassAndPlay()
        advanceUntilIdle()
        assertEquals(Players(), games.current.value.players)
    }

    @Test
    fun theCoachSwitchFollowsAndChangesThePlayersSettings() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        assertEquals(true, viewModel.state.value.coachEnabled)
        viewModel.onCoachChange(false)
        advanceUntilIdle()
        assertEquals(false, coachSettings.settings.value.enabled)
        assertEquals(false, viewModel.state.value.coachEnabled)
    }

    @Test
    fun aBotGameNamesTheActivePlayerAndTheBot() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onSideChange(Side.BLACK)
        viewModel.onBotChosen("owl", "Búho")
        advanceUntilIdle()
        assertEquals(Players(white = "Búho", black = "Ana", blackProfile = "ana"), games.current.value.players)
    }

    private class Profiles(vararg initial: PlayerProfile) : ProfileRepository {
        override val profiles = MutableStateFlow(initial.toList())
        override val activeProfileId = MutableStateFlow(initial.firstOrNull()?.id)
        override val askingWhoPlays = MutableStateFlow(false)

        override suspend fun add(
            draft: ProfileDraft,
            problem: (List<PlayerProfile>) -> NicknameProblem?,
            beforeFirst: suspend (ProfileId) -> Unit,
        ): SaveProfileResult = error("not used")

        override suspend fun update(profile: PlayerProfile) = Unit

        override suspend fun remove(id: ProfileId) = Unit

        override suspend fun setActive(id: ProfileId) {
            activeProfileId.value = id
        }

        override fun askWhoPlays() = Unit

        override suspend fun reorder(ids: List<ProfileId>) = Unit
    }

    private fun profile(id: String, nickname: String) =
        PlayerProfile(ProfileId(id), nickname, ProfileAvatar.KNIGHT, ProfileColor.BLUE, ProfileKind.CHILD)
}
