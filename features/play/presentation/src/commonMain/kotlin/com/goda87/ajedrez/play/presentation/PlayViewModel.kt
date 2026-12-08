package com.goda87.ajedrez.play.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.EndGameUseCase
import com.goda87.ajedrez.play.domain.GameEnding
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.PlayMoveUseCase
import com.goda87.ajedrez.play.domain.SetRotateBoardUseCase
import com.goda87.ajedrez.play.domain.StartNewGameUseCase
import com.goda87.ajedrez.play.domain.UndoMoveUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Pass-and-play on one device. Every action is persisted, so the game survives restarts. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class PlayViewModel(
    observeLocalGame: ObserveLocalGameUseCase,
    private val playMove: PlayMoveUseCase,
    private val undoMove: UndoMoveUseCase,
    private val endGame: EndGameUseCase,
    private val startNewGame: StartNewGameUseCase,
    private val setRotateBoard: SetRotateBoardUseCase,
    private val logger: Logger,
) : ViewModel() {
    private val localGame = observeLocalGame()

    val state: StateFlow<PlayUiState> = localGame
        .map { it.toUiState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), localGame.value.toUiState())

    fun onMove(move: Move) = launch("play $move") { playMove(move) }

    fun onUndo() = launch("undo") { undoMove() }

    fun onResign() = launch("resign") { endGame(GameEnding.RESIGNATION) }

    fun onAgreeDraw() = launch("draw") { endGame(GameEnding.DRAW_BY_AGREEMENT) }

    fun onNewGame() = launch("new game") { startNewGame() }

    fun onRotateBoardChange(rotate: Boolean) = launch("rotate") { setRotateBoard(rotate) }

    private fun launch(action: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                // The game state is unchanged; the board simply does not move.
                logger.error(TAG, "Could not $action", error)
            }
        }
    }

    private companion object {
        const val TAG = "PlayViewModel"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
