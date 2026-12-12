package com.goda87.ajedrez.online.presentation

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.online.domain.LiveClock
import com.goda87.ajedrez.online.domain.OnlineChallenge
import com.goda87.ajedrez.online.domain.OnlineColor
import com.goda87.ajedrez.online.domain.OnlineIdentity
import com.goda87.ajedrez.online.domain.OnlineMode
import com.goda87.ajedrez.online.domain.OnlineProblem
import com.goda87.ajedrez.online.domain.OnlineUpdate
import com.goda87.ajedrez.online.domain.ReportReason
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class OnlineViewModelsTest {
    private val play = FakeOnlinePlay()
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.settle() = runCurrent()

    @Test
    fun theHomePutsYourTurnFirstAndSplitsChallenges() = runTest(dispatcher) {
        play.games["mine"] = game("mine", yourTurn = true)
        play.games["theirs"] = game("theirs", yourTurn = false)
        play.challenges = listOf(
            OnlineChallenge("in", CARLA, incoming = true, OnlineMode.TURN, null, 0),
            OnlineChallenge("out", CARLA, incoming = false, OnlineMode.LIVE, null, 0),
        )
        val vm = OnlineHomeViewModel(play, play, NoOpLogger)
        settle()
        val home = assertIs<OnlineHomeUiState.Content>(vm.state.value)
        assertEquals(listOf("mine") to listOf("theirs"), home.yourTurn.map { it.id } to home.waiting.map { it.id })
        assertEquals(listOf("in") to listOf("out"), home.incoming.map { it.id } to home.outgoing.map { it.id })
        assertEquals(listOf("Carla"), home.mates.map { it.nickname })
    }

    @Test
    fun aPlayerWhoIsNotOnlineSeesWhyAndNothingIsAsked() = runTest(dispatcher) {
        play.identity.value = null
        val vm = OnlineHomeViewModel(play, play, NoOpLogger)
        settle()
        assertEquals(OnlineHomeUiState.NotOnline, vm.state.value)
        assertEquals(emptyList(), play.calls)
    }

    @Test
    fun anEventReloadsTheHome() = runTest(dispatcher) {
        val vm = OnlineHomeViewModel(play, play, NoOpLogger)
        settle()
        play.calls.clear()
        play.games["g"] = game()
        play.updates.emit(OnlineUpdate.GameChanged("g"))
        settle()
        assertEquals(listOf("g"), (vm.state.value as OnlineHomeUiState.Content).yourTurn.map { it.id })
    }

    @Test
    fun acceptingAChallengeOpensItsGame() = runTest(dispatcher) {
        val vm = OnlineHomeViewModel(play, play, NoOpLogger)
        settle()
        vm.onAction(OnlineHomeAction.Accept("in"))
        assertEquals(OpenGame("new-game"), vm.openGame.first())
    }

    @Test
    fun aRefusedChallengeSaysWhy() = runTest(dispatcher) {
        val vm = OnlineHomeViewModel(play, play, NoOpLogger)
        settle()
        play.failWith = OnlineProblem.CHALLENGE_EXISTS
        vm.onAction(OnlineHomeAction.Challenge("c", OnlineMode.TURN, 3))
        settle()
        assertEquals(OnlineProblem.CHALLENGE_EXISTS, (vm.state.value as OnlineHomeUiState.Content).problem)
        assertEquals("challenge c TURN 3", play.calls.last { it.startsWith("challenge ") })
    }

    @Test
    fun aMoveIsSentAtTheNextPlyAndTheBoardWaitsForTheServer() = runTest(dispatcher) {
        play.games["g"] = game()
        val vm = OnlineGameViewModel(play, play, NoOpLogger)
        vm.open("g")
        settle()
        val before = assertIs<OnlineGameUiState.Content>(vm.state.value)
        assertEquals(1, before.board.movableSides.size, "only my side, on my turn")
        vm.onAction(OnlineGameAction.Play(requireNotNull(Move.parseUci("e2e4"))))
        settle()
        assertEquals("move g 0 e2e4", play.calls.last())
        val after = assertIs<OnlineGameUiState.Content>(vm.state.value)
        assertEquals(emptySet(), after.board.movableSides, "now it is Carla's turn")
        assertEquals(Move.parseUci("e2e4"), after.board.lastMove)
    }

    @Test
    fun moveAttemptsOutOfTurnSendNothing() = runTest(dispatcher) {
        play.games["g"] = game(yourTurn = false)
        val vm = OnlineGameViewModel(play, play, NoOpLogger)
        vm.open("g")
        settle()
        vm.onAction(OnlineGameAction.Play(requireNotNull(Move.parseUci("e2e4"))))
        settle()
        assertEquals(listOf("game g"), play.calls)
    }

    @Test
    fun theOpponentsReactionShowsForAFewSeconds() = runTest(dispatcher) {
        play.games["g"] = game()
        val vm = OnlineGameViewModel(play, play, NoOpLogger)
        vm.open("g")
        settle()
        play.updates.emit(OnlineUpdate.Reaction("g", "good_move"))
        settle()
        assertEquals("good_move", (vm.state.value as OnlineGameUiState.Content).reaction)
        advanceTimeBy(5.seconds)
        assertEquals(null, (vm.state.value as OnlineGameUiState.Content).reaction)
    }

    @Test
    fun reportingFromAGameSendsTheGameAlong() = runTest(dispatcher) {
        play.games["g"] = game()
        val vm = OnlineGameViewModel(play, play, NoOpLogger)
        vm.open("g")
        settle()
        vm.onAction(OnlineGameAction.Report(ReportReason.CHEATING))
        settle()
        assertEquals("report c cheating g", play.calls.last())
        assertEquals(true, (vm.state.value as OnlineGameUiState.Content).reported)
    }

    @Test
    fun theRunningClockCountsServerAndLocalTime() {
        val clock = LiveClock(whiteMs = 600_000, blackMs = 300_000, startedAt = 1_000, serverNow = 3_000)
        assertEquals(ClockDisplay(597_000, 300_000, OnlineColor.WHITE), clock.display(OnlineColor.WHITE, 1.seconds))
        assertEquals(ClockDisplay(600_000, 0, OnlineColor.BLACK), clock.display(OnlineColor.BLACK, 400.seconds))
        assertEquals(ClockDisplay(600_000, 300_000, null), clock.display(null, 10.seconds), "a finished game")
    }

    @Test
    fun liveClocksTickOnScreen() = runTest(dispatcher) {
        val time = TestTimeSource()
        play.games["g"] =
            game().copy(mode = OnlineMode.LIVE, clock = LiveClock(600_000, 600_000, startedAt = 0, serverNow = 0))
        val vm = OnlineGameViewModel(play, play, NoOpLogger, time)
        vm.open("g")
        settle()
        time += 3.seconds
        advanceTimeBy(1_001)
        assertEquals(597_000L, (vm.state.value as OnlineGameUiState.Content).clock?.whiteMs)
        // The game ends: the clock stops ticking (and the test can finish).
        play.games["g"] = play.games.getValue("g").copy(finished = true, result = "1-0")
        play.updates.emit(OnlineUpdate.GameChanged("g"))
        settle()
        assertEquals(null, (vm.state.value as OnlineGameUiState.Content).clock?.running)
    }

    @Test
    fun clocksAreMinutesAndSecondsRoundedUp() {
        assertEquals("10:00", formatClock(600_000))
        assertEquals("0:01", formatClock(1))
        assertEquals("0:00", formatClock(0))
        assertEquals("1:05", formatClock(64_001))
    }

    @Test
    fun anotherPlayerTakingTheDeviceClosesTheGame() = runTest(dispatcher) {
        play.games["g"] = game()
        val vm = OnlineGameViewModel(play, play, NoOpLogger)
        vm.open("g")
        settle()
        play.identity.value = OnlineIdentity("b", "Bruno", "rook-blue")
        settle()
        assertEquals(OnlineGameUiState.Failed(OnlineProblem.GONE), vm.state.value)
        play.games["g"] = game().copy(fen = Fens.AFTER_E4)
        play.updates.emit(OnlineUpdate.GameChanged("g"))
        settle()
        assertIs<OnlineGameUiState.Failed>(vm.state.value, "Alba's game never comes back for Bruno")
    }

    @Test
    fun anEndedSessionClosesTheGame() = runTest(dispatcher) {
        play.games["g"] = game()
        val vm = OnlineGameViewModel(play, play, NoOpLogger)
        vm.open("g")
        settle()
        play.updates.emit(OnlineUpdate.SessionEnded)
        settle()
        assertEquals(OnlineGameUiState.Failed(OnlineProblem.SESSION_ENDED), vm.state.value)
    }

    @Test
    fun blockingSaysSoAndStillLetsTheChildReport() = runTest(dispatcher) {
        play.games["g"] = game()
        val vm = OnlineGameViewModel(play, play, NoOpLogger)
        vm.open("g")
        settle()
        vm.onAction(OnlineGameAction.Block)
        settle()
        val after = vm.state.value as OnlineGameUiState.Content
        assertEquals(true to false, after.blocked to after.reported)
    }

    @Test
    fun anOldAnswerNeverStepsTheBoardBack() = runTest(dispatcher) {
        play.games["g"] = game()
        val vm = OnlineGameViewModel(play, play, NoOpLogger)
        vm.open("g")
        settle()
        vm.onAction(OnlineGameAction.Play(requireNotNull(Move.parseUci("e2e4"))))
        settle()
        play.games["g"] = game(yourTurn = true)
        play.updates.emit(OnlineUpdate.GameChanged("g"))
        settle()
        assertEquals(1, (vm.state.value as OnlineGameUiState.Content).game.moves.size)
    }

    @Test
    fun aGoodReloadClearsAnEarlierProblem() = runTest(dispatcher) {
        val vm = OnlineHomeViewModel(play, play, NoOpLogger)
        settle()
        play.failWith = OnlineProblem.UNAVAILABLE
        vm.onAction(OnlineHomeAction.Refresh)
        settle()
        assertEquals(OnlineProblem.UNAVAILABLE, (vm.state.value as OnlineHomeUiState.Content).problem)
        vm.onAction(OnlineHomeAction.Refresh)
        settle()
        assertEquals(null, (vm.state.value as OnlineHomeUiState.Content).problem)
    }
}
