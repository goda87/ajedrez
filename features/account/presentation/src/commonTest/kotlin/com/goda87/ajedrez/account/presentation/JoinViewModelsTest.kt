package com.goda87.ajedrez.account.presentation

import com.goda87.ajedrez.account.domain.AccountProblem
import com.goda87.ajedrez.account.domain.AccountStatus
import com.goda87.ajedrez.account.domain.OnlineChild
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class JoinViewModelsTest {
    private val account = FakeOnlineAccountRepository()
    private val alba = PlayerProfile(ProfileId("1"), "Alba", ProfileAvatar.KNIGHT, ProfileColor.RED, ProfileKind.CHILD)
    private val bruno = PlayerProfile(ProfileId("2"), "Bruno", ProfileAvatar.ROOK, ProfileColor.BLUE, ProfileKind.CHILD)
    private val profiles = FakeProfileRepository(alba, bruno)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun redeemingNeedsACodeSomeoneAndTheTerms() = runTest {
        val vm = RedeemViewModel(account, profiles, AccountLock(FakeParentalGate()), NoOpLogger).also { it.onShown() }
        vm.state.launchIn(backgroundScope)
        advanceUntilIdle()
        assertEquals(listOf("Alba", "Bruno"), vm.state.value.players.map { it.nickname })
        vm.onCodeChange("torre-7kq2x")
        vm.onPlayerToggle("1")
        advanceUntilIdle()
        assertFalse(vm.state.value.canSubmit, "terms not accepted")
        vm.onTermsChange(true)
        advanceUntilIdle()
        assertTrue(vm.state.value.canSubmit)
        vm.onSubmit()
        advanceUntilIdle()
        assertEquals(listOf("redeem TORRE-7KQ2X [1] []"), account.calls)
        assertEquals(listOf("Bruno"), vm.state.value.players.map { it.nickname }, "Alba is online now")
    }

    @Test
    fun aRefusedInvitationSaysWhy() = runTest {
        val vm = RedeemViewModel(account, profiles, AccountLock(FakeParentalGate()), NoOpLogger).also { it.onShown() }
        vm.state.launchIn(backgroundScope)
        vm.onCodeChange("X")
        vm.onPlayerToggle("1")
        vm.onTermsChange(true)
        advanceUntilIdle()
        account.failWith = AccountProblem.INVITE_INVALID
        vm.onSubmit()
        advanceUntilIdle()
        assertEquals(AccountProblem.INVITE_INVALID, vm.state.value.problem)
        assertIs<AccountStatus.NotJoined>(account.status.value)
    }

    @Test
    fun aLinkedDeviceMatchesChildrenToPlayersByNickname() = runTest {
        account.linkedChildren =
            listOf(OnlineChild("a", "alba ", "knight-red", null), OnlineChild("z", "Zoe", "pawn-blue", null))
        val vm = LinkDeviceViewModel(account, profiles, AccountLock(FakeParentalGate()), NoOpLogger).also {
            it.onShown()
        }
        advanceUntilIdle()
        vm.onCodeChange("12a3456789")
        assertEquals("123456", vm.state.value.code, "digits only, six")
        vm.onSubmit()
        advanceUntilIdle()
        assertEquals(listOf("link 123456", "link-local 1 a"), account.calls, "Zoe has no player here")
    }

    @Test
    fun aDoubleTapRedeemsOnce() = runTest {
        val vm = RedeemViewModel(account, profiles, AccountLock(FakeParentalGate()), NoOpLogger).also { it.onShown() }
        vm.state.launchIn(backgroundScope)
        vm.onCodeChange("TORRE")
        vm.onPlayerToggle("1")
        vm.onTermsChange(true)
        advanceUntilIdle()
        vm.onSubmit()
        vm.onSubmit()
        advanceUntilIdle()
        assertEquals(1, account.calls.count { it.startsWith("redeem") })
    }

    @Test
    fun withoutThePinTheJoinScreenClosesAndSendsNothing() = runTest {
        val vm = RedeemViewModel(account, profiles, AccountLock(FakeParentalGate(grant = false)), NoOpLogger)
        vm.onShown()
        assertEquals(JoinDone, vm.done.first())
        vm.onCodeChange("TORRE")
        vm.onSubmit()
        advanceUntilIdle()
        assertEquals(emptyList(), account.calls)
    }
}
