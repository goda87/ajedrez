package com.goda87.ajedrez.account.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.account.domain.AccountException
import com.goda87.ajedrez.account.domain.AccountProblem
import com.goda87.ajedrez.account.domain.AccountStatus
import com.goda87.ajedrez.account.domain.LocalChild
import com.goda87.ajedrez.account.domain.OnlineAccountRepository
import com.goda87.ajedrez.account.domain.OnlineChild
import com.goda87.ajedrez.logging.Logger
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Joining finished: back to the account. */
internal data object JoinDone

internal data class RedeemUiState(
    val code: String = "",
    /** Children of this device not online yet: each one picked joins as a new online child. */
    val players: List<LocalPlayer> = emptyList(),
    val selected: Set<String> = emptySet(),
    /** The family's online children (only with the adult here), who can join this club too. */
    val existing: List<OnlineChild> = emptyList(),
    val selectedExisting: Set<String> = emptySet(),
    val termsAccepted: Boolean = false,
    val busy: Boolean = false,
    val problem: AccountProblem? = null,
) {
    val canSubmit: Boolean
        get() = !busy && code.isNotBlank() && termsAccepted && (selected.isNotEmpty() || selectedExisting.isNotEmpty())
}

/** Redeeming a club's invitation (plan 5.4): the adult picks who joins and accepts the terms for the family. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class RedeemViewModel(
    private val account: OnlineAccountRepository,
    profiles: ProfileRepository,
    private val logger: Logger,
) : ViewModel() {
    private val form = MutableStateFlow(RedeemUiState())
    private val events = Channel<JoinDone>(Channel.BUFFERED)
    val done: Flow<JoinDone> = events.receiveAsFlow()

    val state: StateFlow<RedeemUiState> = combine(form, account.status, profiles.profiles) { form, status, players ->
        val joined = status as? AccountStatus.Joined
        val linked = joined?.children.orEmpty().mapNotNull { it.localProfileId }.toSet()
        form.copy(
            players = players.filter { it.kind == ProfileKind.CHILD && it.id.value !in linked }
                .map { LocalPlayer(it.id.value, it.nickname, it.avatarId) },
            existing = if (joined?.adultHere == true) joined.children else emptyList(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RedeemUiState())

    fun onCodeChange(code: String) = form.update { it.copy(code = code.uppercase().take(MAX_CODE), problem = null) }

    fun onPlayerToggle(id: String) = form.update { it.copy(selected = it.selected.toggle(id)) }

    fun onExistingToggle(id: String) = form.update { it.copy(selectedExisting = it.selectedExisting.toggle(id)) }

    fun onTermsChange(accepted: Boolean) = form.update { it.copy(termsAccepted = accepted) }

    fun onSubmit() {
        val current = state.value
        if (!current.canSubmit) return
        val children = current.players.filter { it.id in current.selected }
            .map { LocalChild(it.id, it.nickname, it.avatarId) }
        viewModelScope.launch {
            form.update { it.copy(busy = true, problem = null) }
            try {
                account.redeem(current.code, children, current.selectedExisting.toList())
                events.send(JoinDone)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: AccountException) {
                logger.warn(TAG, "Redeem failed: ${failure.problem}")
                form.update { it.copy(problem = failure.problem) }
            } finally {
                form.update { it.copy(busy = false) }
            }
        }
    }

    private companion object {
        const val TAG = "Redeem"
        const val MAX_CODE = 24
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

internal data class LinkDeviceUiState(
    val code: String = "",
    val busy: Boolean = false,
    val problem: AccountProblem? = null,
) {
    val canSubmit: Boolean get() = !busy && code.length == CODE_LENGTH

    companion object {
        const val CODE_LENGTH = 6
    }
}

/**
 * Linking this device with a code from the family's adult. Each child it brings is linked to the player of this
 * device with the same nickname, when there is one; the rest the adult links by hand on the account screen.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class LinkDeviceViewModel(
    private val account: OnlineAccountRepository,
    private val profiles: ProfileRepository,
    private val logger: Logger,
) : ViewModel() {
    private val form = MutableStateFlow(LinkDeviceUiState())
    val state: StateFlow<LinkDeviceUiState> = form
    private val events = Channel<JoinDone>(Channel.BUFFERED)
    val done: Flow<JoinDone> = events.receiveAsFlow()

    fun onCodeChange(code: String) = form.update {
        it.copy(code = code.filter(Char::isDigit).take(LinkDeviceUiState.CODE_LENGTH), problem = null)
    }

    fun onSubmit() {
        if (!form.value.canSubmit) return
        viewModelScope.launch {
            form.update { it.copy(busy = true, problem = null) }
            try {
                val children = account.linkDevice(form.value.code)
                linkByNickname(children)
                events.send(JoinDone)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: AccountException) {
                logger.warn(TAG, "Link failed: ${failure.problem}")
                form.update { it.copy(problem = failure.problem) }
            } finally {
                form.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun linkByNickname(children: List<OnlineChild>) {
        val linked = (account.status.first() as? AccountStatus.Joined)?.children.orEmpty()
            .mapNotNull { it.localProfileId }.toMutableSet()
        val players = profiles.profiles.value.filter { it.kind == ProfileKind.CHILD }
        children.filter { it.localProfileId == null }.forEach { child ->
            val match = players.firstOrNull {
                it.id.value !in linked && it.nickname.trim().equals(child.nickname.trim(), ignoreCase = true)
            } ?: return@forEach
            account.link(match.id.value, child.id)
            linked += match.id.value
        }
    }

    private companion object {
        const val TAG = "LinkDevice"
    }
}

private fun <T> MutableStateFlow<T>.update(change: (T) -> T) {
    value = change(value)
}

private fun Set<String>.toggle(id: String): Set<String> = if (id in this) this - id else this + id
