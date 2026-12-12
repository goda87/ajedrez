package com.goda87.ajedrez.online.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.online.domain.OnlineChallenge
import com.goda87.ajedrez.online.domain.OnlineCircleRepository
import com.goda87.ajedrez.online.domain.OnlineException
import com.goda87.ajedrez.online.domain.OnlineGame
import com.goda87.ajedrez.online.domain.OnlineGamesRepository
import com.goda87.ajedrez.online.domain.OnlineIdentity
import com.goda87.ajedrez.online.domain.OnlineMate
import com.goda87.ajedrez.online.domain.OnlineMode
import com.goda87.ajedrez.online.domain.OnlineProblem
import com.goda87.ajedrez.online.domain.OnlineUpdate
import com.goda87.ajedrez.online.domain.ReportReason
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

internal sealed interface OnlineHomeUiState {
    data object Loading : OnlineHomeUiState

    /** The active player has no online session on this device. */
    data object NotOnline : OnlineHomeUiState

    data class Content(
        val me: OnlineIdentity,
        /** "Te toca": active games waiting for the player's move. */
        val yourTurn: List<OnlineGame> = emptyList(),
        val waiting: List<OnlineGame> = emptyList(),
        val incoming: List<OnlineChallenge> = emptyList(),
        val outgoing: List<OnlineChallenge> = emptyList(),
        val mates: List<OnlineMate> = emptyList(),
        val loaded: Boolean = false,
        val busy: Boolean = false,
        val problem: OnlineProblem? = null,
    ) : OnlineHomeUiState
}

internal sealed interface OnlineHomeAction {
    data class Challenge(val mateId: String, val mode: OnlineMode, val daysPerMove: Int?) : OnlineHomeAction

    data class Accept(val challengeId: String) : OnlineHomeAction

    data class Decline(val challengeId: String) : OnlineHomeAction

    data class Cancel(val challengeId: String) : OnlineHomeAction

    data class Block(val mateId: String) : OnlineHomeAction

    data class Report(val mateId: String, val reason: ReportReason) : OnlineHomeAction

    data object Refresh : OnlineHomeAction

    data object DismissProblem : OnlineHomeAction
}

/** Opening a game that just started (an accepted challenge). */
internal data class OpenGame(val gameId: String)

/**
 * The "Online" tab (plan 5.4) for the active player: games ("Te toca" first), challenges and the children they
 * may challenge. Live updates reload it while it is on screen.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class OnlineHomeViewModel(
    private val circle: OnlineCircleRepository,
    private val games: OnlineGamesRepository,
    private val logger: Logger,
) : ViewModel() {
    private val _state = MutableStateFlow<OnlineHomeUiState>(OnlineHomeUiState.Loading)
    val state: StateFlow<OnlineHomeUiState> = _state
    private val events = Channel<OpenGame>(Channel.BUFFERED)
    val openGame: Flow<OpenGame> = events.receiveAsFlow()

    init {
        viewModelScope.launch {
            // A new active player ("¿Quién juega?") starts over: their identity, their lists, their event stream.
            circle.identity.collectLatest { me ->
                if (me == null) {
                    _state.value = OnlineHomeUiState.NotOnline
                    return@collectLatest
                }
                _state.value = OnlineHomeUiState.Content(me)
                coroutineScope {
                    launch { reload() }
                    games.updates().collect { update ->
                        if (update is OnlineUpdate.Reload || update is OnlineUpdate.GameChanged) reload()
                    }
                }
            }
        }
    }

    fun onAction(action: OnlineHomeAction) {
        when (action) {
            OnlineHomeAction.DismissProblem -> content { it.copy(problem = null) }

            OnlineHomeAction.Refresh -> viewModelScope.launch { reload() }

            is OnlineHomeAction.Accept -> act { me ->
                val gameId = circle.accept(action.challengeId)
                if ((_state.value as? OnlineHomeUiState.Content)?.me == me) events.send(OpenGame(gameId))
            }

            else -> act { perform(action) }
        }
    }

    private suspend fun perform(action: OnlineHomeAction) {
        when (action) {
            is OnlineHomeAction.Challenge -> circle.challenge(action.mateId, action.mode, action.daysPerMove)
            is OnlineHomeAction.Decline -> circle.decline(action.challengeId)
            is OnlineHomeAction.Cancel -> circle.cancel(action.challengeId)
            is OnlineHomeAction.Block -> circle.block(action.mateId)
            is OnlineHomeAction.Report -> circle.report(action.mateId, action.reason, gameId = null)
            else -> Unit
        }
    }

    private suspend fun reload() {
        val me = (_state.value as? OnlineHomeUiState.Content)?.me ?: return
        try {
            val mates = circle.mates()
            val challenges = circle.challenges()
            val active = games.games()
            // Fetched for whoever was playing when it started: another player since gets none of it.
            content(me) {
                it.copy(
                    yourTurn = active.filter(OnlineGame::yourTurn),
                    waiting = active.filterNot(OnlineGame::yourTurn),
                    incoming = challenges.filter(OnlineChallenge::incoming),
                    outgoing = challenges.filterNot(OnlineChallenge::incoming),
                    mates = mates,
                    loaded = true,
                    problem = null,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: OnlineException) {
            logger.warn(TAG, "Online lists failed: ${failure.problem}")
            content(me) { it.copy(problem = failure.problem) }
        }
    }

    /** One action at a time; then the lists reload. A failure becomes [OnlineHomeUiState.Content.problem]. */
    private fun act(block: suspend (OnlineIdentity) -> Unit) {
        val current = _state.value as? OnlineHomeUiState.Content ?: return
        if (current.busy) return
        val me = current.me
        content(me) { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            try {
                block(me)
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: OnlineException) {
                logger.warn(TAG, "Online action failed: ${failure.problem}")
                content(me) { it.copy(problem = failure.problem) }
            } finally {
                content(me) { it.copy(busy = false) }
            }
        }
    }

    private fun content(change: (OnlineHomeUiState.Content) -> OnlineHomeUiState.Content) {
        (_state.value as? OnlineHomeUiState.Content)?.let { _state.value = change(it) }
    }

    /** Changes the content only while [me] is still the one shown. */
    private fun content(me: OnlineIdentity, change: (OnlineHomeUiState.Content) -> OnlineHomeUiState.Content) {
        (_state.value as? OnlineHomeUiState.Content)?.takeIf { it.me == me }?.let { _state.value = change(it) }
    }

    private companion object {
        const val TAG = "OnlineHome"
    }
}
