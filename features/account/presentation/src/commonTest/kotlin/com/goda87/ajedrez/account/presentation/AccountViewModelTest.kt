package com.goda87.ajedrez.account.presentation

import app.cash.turbine.test
import com.goda87.ajedrez.account.domain.AccountProblem
import com.goda87.ajedrez.account.domain.LocalChild
import com.goda87.ajedrez.account.domain.OnlineChild
import com.goda87.ajedrez.account.domain.OnlineClub
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.parental.UnlockReason
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private val account = FakeOnlineAccountRepository()
    private val alba = PlayerProfile(ProfileId("1"), "Alba", ProfileAvatar.KNIGHT, ProfileColor.RED, ProfileKind.CHILD)
    private val bruno = PlayerProfile(ProfileId("2"), "Bruno", ProfileAvatar.ROOK, ProfileColor.BLUE, ProfileKind.CHILD)
    private val mama = PlayerProfile(ProfileId("3"), "Mamá", ProfileAvatar.QUEEN, ProfileColor.GREEN, ProfileKind.ADULT)
    private val profiles = FakeProfileRepository(alba, bruno, mama)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(gate: FakeParentalGate = FakeParentalGate()) =
        AccountViewModel(account, account, profiles, AccountLock(gate), NoOpLogger).also { it.onShown() }

    @Test
    fun withoutThePinTheScreenCloses() = runTest {
        val gate = FakeParentalGate(grant = false)
        val vm = viewModel(gate)
        vm.effects.test {
            assertEquals(AccountEvent.Close, awaitItem())
        }
        assertEquals(listOf(UnlockReason.ONLINE_ACCOUNT), gate.reasons)
        assertEquals(emptyList(), account.calls, "nothing reaches the server")
    }

    @Test
    fun theAdultSeesTheFamilyWithTheDevicesPlayersLinked() = runTest {
        account.join(adult = true, OnlineChild("a", "Alba", "knight-red", localProfileId = "1"))
        account.clubs = listOf(OnlineClub("c", "4ºB", listOf("a")))
        val vm = viewModel()
        vm.state.test {
            advanceUntilIdle()
            val joined = assertIs<AccountUiState.Joined>(expectMostRecentItem())
            assertEquals("Alba", joined.children.single().localPlayer?.nickname)
            assertEquals(setOf("c"), joined.children.single().clubIds)
            assertEquals(listOf("Bruno"), joined.unlinkedPlayers.map { it.nickname }, "children only, not linked")
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf("family"), account.calls)
    }

    @Test
    fun addingAPlayerLinksThemAndReloads() = runTest {
        account.join(adult = true)
        val vm = viewModel()
        advanceUntilIdle()
        vm.onAction(AccountAction.AddChild(LocalPlayer("2", "Bruno", "rook-blue")))
        advanceUntilIdle()
        assertEquals(listOf("family", "add 2", "family"), account.calls)
    }

    @Test
    fun aFailureIsShownAndCanBeDismissed() = runTest {
        account.join(adult = true, OnlineChild("a", "Alba", "knight-red"))
        val vm = viewModel()
        vm.state.test {
            advanceUntilIdle()
            account.failWith = AccountProblem.NICKNAME_TAKEN
            vm.onAction(AccountAction.Rename("a", "Bruno"))
            advanceUntilIdle()
            assertEquals(AccountProblem.NICKNAME_TAKEN, (expectMostRecentItem() as AccountUiState.Joined).problem)
            vm.onAction(AccountAction.DismissProblem)
            assertEquals(null, (awaitItem() as AccountUiState.Joined).problem)
        }
    }

    @Test
    fun signingOutLeavesTheDeviceOutOfTheAccount() = runTest {
        account.join(adult = false, OnlineChild("a", "Alba", "knight-red", localProfileId = "1"))
        val vm = viewModel()
        vm.state.test {
            advanceUntilIdle()
            assertEquals(false, (expectMostRecentItem() as AccountUiState.Joined).adultHere)
            vm.onAction(AccountAction.SignOut)
            advanceUntilIdle()
            assertEquals(AccountUiState.NotJoined, expectMostRecentItem())
        }
        assertEquals(listOf("signOut"), account.calls, "no family to load without the adult")
    }

    @Test
    fun redeemingFromThisDeviceLoadsTheNewFamily() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        account.redeem(
            "TORRE",
            listOf(LocalChild("1", "Alba", "knight-red")),
            emptyList(),
        )
        advanceUntilIdle()
        assertEquals(listOf("redeem TORRE [1] []", "family"), account.calls)
    }

    @Test
    fun leavingTheAccountScreensLocksTheAccountAgain() = runTest {
        account.join(adult = true)
        val gate = FakeParentalGate()
        val lock = AccountLock(gate)
        val vm = AccountViewModel(account, account, profiles, lock, NoOpLogger)
        vm.onShown()
        advanceUntilIdle()
        assertEquals(true, lock.unlocked.value)
        vm.onHidden()
        assertEquals(false, lock.unlocked.value, "another tab: locked")
        vm.onShown()
        advanceUntilIdle()
        assertEquals(2, gate.reasons.size, "the PIN is asked again")
    }

    @Test
    fun aLinkShowsAtOnceWithoutReloading() = runTest {
        account.join(adult = true, OnlineChild("a", "Alba", "knight-red"))
        val vm = viewModel()
        vm.state.test {
            advanceUntilIdle()
            account.calls.clear()
            vm.onAction(AccountAction.Link("1", "a"))
            advanceUntilIdle()
            val joined = expectMostRecentItem() as AccountUiState.Joined
            assertEquals("Alba", joined.children.single().localPlayer?.nickname)
            assertEquals(listOf("link-local 1 a"), account.calls, "no network needed")
        }
    }
}
