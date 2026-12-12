package com.goda87.ajedrez.online.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.BoardUiState
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.online.domain.LiveClock
import com.goda87.ajedrez.online.domain.OnlineCircleRepository
import com.goda87.ajedrez.online.domain.OnlineColor
import com.goda87.ajedrez.online.domain.OnlineException
import com.goda87.ajedrez.online.domain.OnlineGame
import com.goda87.ajedrez.online.domain.OnlineGamesRepository
import com.goda87.ajedrez.online.domain.OnlineProblem
import com.goda87.ajedrez.online.domain.OnlineUpdate
import com.goda87.ajedrez.online.domain.ReportReason
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the clocks show now: [running] is the side whose time is going down. */
internal data class ClockDisplay(val whiteMs: Long, val blackMs: Long, val running: OnlineColor?)

internal sealed interface OnlineGameUiState {
    data object Loading : OnlineGameUiState

    data class Failed(val problem: OnlineProblem) : OnlineGameUiState

    data class Content(
        val game: OnlineGame,
        val board: BoardUiState,
        val clock: ClockDisplay? = null,
        val sending: Boolean = false,
        val problem: OnlineProblem? = null,
        /** The opponent's last reaction, shown for a few seconds. */
        val reaction: String? = null,
        /** Reported from here: an adult will look at it. */
        val reported: Boolean = false,
        /** Blocked from here: silent, nobody is told. */
        val blocked: Boolean = false,
    ) : OnlineGameUiState
}

internal sealed interface OnlineGameAction {
    data class Play(val move: Move) : OnlineGameAction

    data object Resign : OnlineGameAction

    /** Offers a draw, or accepts the opponent's. */
    data object OfferDraw : OnlineGameAction

    data object DeclineDraw : OnlineGameAction

    data class React(val reactionId: String) : OnlineGameAction

    data class Report(val reason: ReportReason) : OnlineGameAction

    data object Block : OnlineGameAction

    data object DismissProblem : OnlineGameAction
}

/**
 * One online game (plan 5.4), refereed by the server: the board lets the player move only on their turn, sends the
 * move, and shows the game as the server answers. Live updates reload it; live games run their clocks here.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class OnlineGameViewModel(
    private val games: OnlineGamesRepository,
    private val circle: OnlineCircleRepository,
    private val logger: Logger,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : ViewModel() {
    private val _state = MutableStateFlow<OnlineGameUiState>(OnlineGameUiState.Loading)
    val state: StateFlow<OnlineGameUiState> = _state
    private var gameId: String? = null
    private var receivedAt: TimeMark = timeSource.markNow()
    private var reactionJob: Job? = null
    private var ticker: Job? = null
    private var closed = false

    /** Opens [id] once; the route calls it on every composition. */
    fun open(id: String) {
        if (gameId == id) return
        gameId = id
        viewModelScope.launch {
            // The game belongs to whoever was playing when it opened: another player ("¿Quién juega?") or a
            // session that ended closes it, rather than showing it to someone else.
            val player = circle.identity.first()
            val next = circle.identity.drop(1).first { it != player }
            close(if (next == null) OnlineProblem.NOT_ONLINE else OnlineProblem.GONE)
        }
        viewModelScope.launch { reload() }
        viewModelScope.launch {
            games.updates().collect { update ->
                when {
                    update is OnlineUpdate.GameChanged && update.gameId == id -> reload()
                    update is OnlineUpdate.Reload -> reload()
                    update is OnlineUpdate.Reaction && update.gameId == id -> showReaction(update.reactionId)
                    update is OnlineUpdate.SessionEnded -> close(OnlineProblem.SESSION_ENDED)
                }
            }
        }
    }

    private fun close(problem: OnlineProblem) {
        ticker?.cancel()
        ticker = null
        closed = true
        _state.value = OnlineGameUiState.Failed(problem)
    }

    fun onAction(action: OnlineGameAction) {
        val id = gameId ?: return
        when (action) {
            OnlineGameAction.DismissProblem -> content { it.copy(problem = null) }

            is OnlineGameAction.Play -> play(id, action.move)

            OnlineGameAction.Resign -> send { games.resign(id) }

            OnlineGameAction.OfferDraw -> send { games.offerDraw(id) }

            OnlineGameAction.DeclineDraw -> send { games.declineDraw(id) }

            is OnlineGameAction.React -> quietly { games.react(id, action.reactionId) }

            is OnlineGameAction.Report -> quietly {
                circle.report(current()?.game?.opponent?.id ?: return@quietly, action.reason, id)
                content { it.copy(reported = true) }
            }

            OnlineGameAction.Block -> quietly {
                circle.block(current()?.game?.opponent?.id ?: return@quietly)
                content { it.copy(blocked = true) }
            }
        }
    }

    private fun play(id: String, move: Move) {
        val game = current()?.game ?: return
        if (!game.yourTurn || game.finished) return
        send { games.move(id, game.moves.size, move.uci) }
    }

    /** Sends one game action; the board stays still until the server answers with the new game. */
    private fun send(block: suspend () -> OnlineGame) {
        val content = current() ?: return
        if (content.sending) return
        viewModelScope.launch {
            content { it.copy(sending = true, problem = null) }
            try {
                show(block())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: OnlineException) {
                logger.warn(TAG, "Game action failed: ${failure.problem}")
                content { it.copy(problem = failure.problem) }
                // The game moved on without us (or the move was refused): show it as the server has it.
                reload()
            } finally {
                content { it.copy(sending = false) }
            }
        }
    }

    private fun quietly(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: OnlineException) {
                logger.warn(TAG, "Game side action failed: ${failure.problem}")
                content { it.copy(problem = failure.problem) }
            }
        }
    }

    private suspend fun reload() {
        val id = gameId ?: return
        try {
            show(games.game(id), fresh = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: OnlineException) {
            logger.warn(TAG, "Game load failed: ${failure.problem}")
            if (current() == null) {
                _state.value = OnlineGameUiState.Failed(failure.problem)
            } else {
                content { it.copy(problem = failure.problem) }
            }
        }
    }

    /** [fresh]: a reload that worked, which clears an earlier problem. */
    private fun show(game: OnlineGame, fresh: Boolean = false) {
        if (closed) return
        val previous = current()
        // Answers can arrive out of order (a reload started before a move came back): never step back.
        if (previous != null && !game.finished && game.moves.size < previous.game.moves.size) return
        receivedAt = timeSource.markNow()
        val position = Position.fromFen(game.fen)
        val mine = if (game.myColor == OnlineColor.WHITE) Side.WHITE else Side.BLACK
        val board = BoardUiState(
            position = position,
            orientation = mine,
            movableSides = if (game.yourTurn && !game.finished) setOf(mine) else emptySet(),
            lastMove = game.moves.lastOrNull()?.let { Move.parseUci(it.uci) },
        )
        tickWhileRunning(game)
        _state.value = OnlineGameUiState.Content(
            game = game,
            board = board,
            clock = clockOf(game),
            sending = previous?.sending ?: false,
            problem = previous?.problem?.takeUnless { fresh },
            reaction = previous?.reaction,
            reported = previous?.reported ?: false,
            blocked = previous?.blocked ?: false,
        )
    }

    /** Live games redraw their clocks every second while one is running; nothing ticks otherwise. */
    private fun tickWhileRunning(game: OnlineGame) {
        val running = game.clock?.startedAt != null && !game.finished
        if (!running) {
            ticker?.cancel()
            ticker = null
        } else if (ticker?.isActive != true) {
            ticker = viewModelScope.launch {
                while (true) {
                    delay(TICK)
                    content { it.copy(clock = clockOf(it.game)) }
                }
            }
        }
    }

    private fun showReaction(reactionId: String) {
        reactionJob?.cancel()
        content { it.copy(reaction = reactionId) }
        reactionJob = viewModelScope.launch {
            delay(REACTION_SHOWN)
            content { it.copy(reaction = null) }
        }
    }

    private fun clockOf(game: OnlineGame): ClockDisplay? {
        val clock = game.clock ?: return null
        val toMove = if (Position.fromFen(game.fen).sideToMove == Side.WHITE) OnlineColor.WHITE else OnlineColor.BLACK
        val running = toMove.takeIf { !game.finished && clock.startedAt != null }
        return clock.display(running, receivedAt.elapsedNow())
    }

    private fun current(): OnlineGameUiState.Content? = _state.value as? OnlineGameUiState.Content

    private fun content(change: (OnlineGameUiState.Content) -> OnlineGameUiState.Content) {
        current()?.let { _state.value = change(it) }
    }

    private companion object {
        const val TAG = "OnlineGame"
        val TICK = 1.seconds
        val REACTION_SHOWN = 4.seconds
    }
}

/**
 * The clocks [sinceReceived] after the server sent them: the [running] side has spent what passed on the server
 * before it answered (`serverNow - startedAt`) plus what passed here since.
 */
internal fun LiveClock.display(running: OnlineColor?, sinceReceived: Duration): ClockDisplay {
    val spent = startedAt?.let { (serverNow - it) + sinceReceived.inWholeMilliseconds } ?: 0

    fun left(side: OnlineColor, base: Long) = if (side == running) (base - spent).coerceAtLeast(0) else base
    return ClockDisplay(left(OnlineColor.WHITE, whiteMs), left(OnlineColor.BLACK, blackMs), running)
}
