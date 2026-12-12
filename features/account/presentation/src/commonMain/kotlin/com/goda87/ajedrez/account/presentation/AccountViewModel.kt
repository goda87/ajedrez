package com.goda87.ajedrez.account.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.account.domain.AccountException
import com.goda87.ajedrez.account.domain.AccountProblem
import com.goda87.ajedrez.account.domain.AccountStatus
import com.goda87.ajedrez.account.domain.DeviceLinkCode
import com.goda87.ajedrez.account.domain.FamilyDevice
import com.goda87.ajedrez.account.domain.FamilyManagement
import com.goda87.ajedrez.account.domain.LocalChild
import com.goda87.ajedrez.account.domain.OnlineAccountRepository
import com.goda87.ajedrez.account.domain.OnlineClub
import com.goda87.ajedrez.account.domain.OnlineFamily
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.parental.ParentalGate
import com.goda87.ajedrez.parental.UnlockReason
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A player of this device, offered for linking to an online child. */
internal data class LocalPlayer(val id: String, val nickname: String, val avatarId: String)

/** An online child as the screen shows them. */
internal data class ChildRow(
    val id: String,
    val nickname: String,
    val avatarId: String,
    val localPlayer: LocalPlayer?,
    val sessionHere: Boolean,
    val clubIds: Set<String>,
)

internal sealed interface AccountUiState {
    /** Waiting for the adult's PIN. */
    data object Locked : AccountUiState

    data object NotJoined : AccountUiState

    data class Joined(
        val adultHere: Boolean,
        val children: List<ChildRow>,
        val clubs: List<OnlineClub> = emptyList(),
        val devices: List<FamilyDevice> = emptyList(),
        /** Children of this device not linked to anyone online yet: they can be added or linked. */
        val unlinkedPlayers: List<LocalPlayer> = emptyList(),
        val linkCode: DeviceLinkCode? = null,
        val busy: Boolean = false,
        val problem: AccountProblem? = null,
    ) : AccountUiState
}

/** What the account screen asks for. */
internal sealed interface AccountAction {
    data class Link(val localProfileId: String, val childId: String?) : AccountAction

    data class AddChild(val player: LocalPlayer) : AccountAction

    data class Rename(val childId: String, val nickname: String) : AccountAction

    data class ChangeAvatar(val childId: String, val avatarId: String) : AccountAction

    data class ClubChange(val childId: String, val clubId: String, val member: Boolean) : AccountAction

    data class EraseChild(val childId: String) : AccountAction

    data class CreateLinkCode(val childIds: List<String>) : AccountAction

    data object DismissLinkCode : AccountAction

    data class RevokeDevice(val deviceId: String) : AccountAction

    data object SignOut : AccountAction

    data object EraseFamily : AccountAction

    data object DismissProblem : AccountAction
}

internal sealed interface AccountEvent {
    /** The adult did not give the PIN, or the account is gone: leave the screen. */
    data object Close : AccountEvent
}

/**
 * The family's online account (plan 5.4), behind the parental gate: what this device holds, and — with the adult
 * here — the children's profiles, clubs and devices, refreshed from the server.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class AccountViewModel(
    private val account: OnlineAccountRepository,
    private val management: FamilyManagement,
    private val profiles: ProfileRepository,
    private val gate: ParentalGate,
    private val logger: Logger,
) : ViewModel() {
    private val unlocked = MutableStateFlow(false)
    private val family = MutableStateFlow<OnlineFamily?>(null)
    private val local = MutableStateFlow(LocalState())
    private val events = Channel<AccountEvent>(Channel.BUFFERED)
    val effects: Flow<AccountEvent> = events.receiveAsFlow()

    val state: StateFlow<AccountUiState> = combine(
        unlocked,
        account.status,
        family,
        profiles.profiles,
        local,
        ::toUiState,
    )
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AccountUiState.Locked)

    init {
        viewModelScope.launch {
            if (!gate.requestUnlock(UnlockReason.ONLINE_ACCOUNT)) {
                events.send(AccountEvent.Close)
                return@launch
            }
            unlocked.value = true
            // Load the family whenever the adult is (again) on this device: on opening, after redeeming an
            // invitation or linking; forget it when they leave.
            account.status.map { it is AccountStatus.Joined && it.adultHere }.distinctUntilChanged().collect { adult ->
                if (adult) refresh() else family.value = null
            }
        }
    }

    /** Reloads the family from the server; only with the adult here (a children-only device has nothing to load). */
    fun refresh() = act {
        val status = account.status.first()
        if (status is AccountStatus.Joined && status.adultHere) family.value = management.family()
    }

    fun onAction(action: AccountAction) {
        when (action) {
            AccountAction.DismissLinkCode -> local.value = local.value.copy(linkCode = null)

            AccountAction.DismissProblem -> local.value = local.value.copy(problem = null)

            is AccountAction.Link -> act {
                account.link(action.localProfileId, action.childId)
                reloadIfAdult()
            }

            AccountAction.SignOut -> act {
                account.signOutHere()
                family.value = null
            }

            is AccountAction.CreateLinkCode -> act {
                local.value = local.value.copy(linkCode = management.createLinkCode(action.childIds))
            }

            AccountAction.EraseFamily -> act {
                management.eraseFamily()
                family.value = null
            }

            else -> act {
                manage(action)
                reloadIfAdult()
            }
        }
    }

    private suspend fun manage(action: AccountAction) {
        when (action) {
            is AccountAction.AddChild -> management.addChild(action.player.toLocalChild())
            is AccountAction.Rename -> management.rename(action.childId, action.nickname)
            is AccountAction.ChangeAvatar -> management.changeAvatar(action.childId, action.avatarId)
            is AccountAction.ClubChange -> management.setInClub(action.childId, action.clubId, action.member)
            is AccountAction.EraseChild -> management.eraseChild(action.childId)
            is AccountAction.RevokeDevice -> management.revokeDevice(action.deviceId)
            else -> Unit
        }
    }

    private suspend fun reloadIfAdult() {
        if (family.value != null) family.value = management.family()
    }

    /** One action at a time; its failure becomes [AccountUiState.Joined.problem] and is logged. */
    private fun act(block: suspend () -> Unit) {
        if (local.value.busy) return
        viewModelScope.launch {
            local.value = local.value.copy(busy = true, problem = null)
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: AccountException) {
                logger.warn(TAG, "Account action failed: ${failure.problem}")
                if (failure.problem == AccountProblem.SESSION_ENDED) family.value = null
                local.value = local.value.copy(problem = failure.problem)
            } finally {
                local.value = local.value.copy(busy = false)
            }
        }
    }

    private fun toUiState(
        unlocked: Boolean,
        status: AccountStatus,
        family: OnlineFamily?,
        players: List<PlayerProfile>,
        local: LocalState,
    ): AccountUiState {
        if (!unlocked) return AccountUiState.Locked
        val joined = status as? AccountStatus.Joined ?: return AccountUiState.NotJoined
        val children = players.filter { it.kind == ProfileKind.CHILD }
            .map { LocalPlayer(it.id.value, it.nickname, it.avatarId) }
        val byId = children.associateBy { it.id }
        val online = family?.children ?: joined.children
        val rows = online.map { child ->
            ChildRow(
                id = child.id,
                nickname = child.nickname,
                avatarId = child.avatarId,
                localPlayer = child.localProfileId?.let(byId::get),
                sessionHere = child.sessionHere,
                clubIds = family?.clubs.orEmpty().filter { child.id in it.childIds }.map { it.id }.toSet(),
            )
        }
        val linked = rows.mapNotNull { it.localPlayer?.id }.toSet()
        return AccountUiState.Joined(
            adultHere = joined.adultHere,
            children = rows,
            clubs = family?.clubs.orEmpty(),
            devices = family?.devices.orEmpty(),
            unlinkedPlayers = children.filter { it.id !in linked },
            linkCode = local.linkCode,
            busy = local.busy,
            problem = local.problem,
        )
    }

    private data class LocalState(
        val linkCode: DeviceLinkCode? = null,
        val busy: Boolean = false,
        val problem: AccountProblem? = null,
    )

    private fun LocalPlayer.toLocalChild() = LocalChild(id, nickname, avatarId)

    private companion object {
        const val TAG = "Account"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
