package com.goda87.ajedrez.play.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.EndGameUseCase
import com.goda87.ajedrez.play.domain.GameEnding
import com.goda87.ajedrez.play.domain.ListBotsUseCase
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.NewGameChoice
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.PlayBotMoveUseCase
import com.goda87.ajedrez.play.domain.PlayMoveUseCase
import com.goda87.ajedrez.play.domain.RecordBotResultUseCase
import com.goda87.ajedrez.play.domain.SetRotateBoardUseCase
import com.goda87.ajedrez.play.domain.StartNewGameUseCase
import com.goda87.ajedrez.play.domain.UndoMoveUseCase
import com.goda87.ajedrez.play.domain.hasUncountedResult
import com.goda87.ajedrez.play.domain.isBotTurn
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The game on this device, against a person or a bot. Every action is persisted, so the game survives restarts.
 * Whenever it is the bot's turn the bot is asked to move; any change to the game meanwhile (undo, new game)
 * cancels that request. When a game against a bot ends, its result is counted for the active profile.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class PlayViewModel(
    observeLocalGame: ObserveLocalGameUseCase,
    listBots: ListBotsUseCase,
    private val playMove: PlayMoveUseCase,
    private val playBotMove: PlayBotMoveUseCase,
    private val undoMove: UndoMoveUseCase,
    private val endGame: EndGameUseCase,
    private val startNewGame: StartNewGameUseCase,
    private val setRotateBoard: SetRotateBoardUseCase,
    private val recordBotResult: RecordBotResultUseCase,
    private val logger: Logger,
) : ViewModel() {
    private val localGame = observeLocalGame()
    private val bots = listBots()

    val state: StateFlow<PlayUiState> = localGame
        .map { it.toUiState(bots) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), localGame.value.toUiState(bots))

    init {
        viewModelScope.launch {
            localGame.collectLatest { game ->
                when {
                    game.isBotTurn -> attempt("let the bot move") { playBotMove() }
                    game.hasUncountedResult -> attempt("count the result") { recordBotResult() }
                }
            }
        }
    }

    fun onMove(move: Move) = launch("play $move") { playMove(move) }

    fun onUndo() = launch("undo") { undoMove() }

    fun onResign() = launch("resign") { endGame(GameEnding.RESIGNATION) }

    fun onAgreeDraw() = launch("draw") { endGame(GameEnding.DRAW_BY_AGREEMENT) }

    /** Same opponent, same sides: what a child wants after losing to a bot. */
    fun onRematch() = launch("rematch") { startNewGame(localGame.value.rematch()) }

    fun onRotateBoardChange(rotate: Boolean) = launch("rotate") { setRotateBoard(rotate) }

    private fun LocalGame.rematch(): NewGameChoice = when (val opponent = opponent) {
        Opponent.Human -> {
            NewGameChoice.PassAndPlay(players)
        }

        is Opponent.Bot -> {
            NewGameChoice.AgainstBot(
                opponent.botId,
                opponent.humanSide,
                humanName = players.of(opponent.humanSide),
                botName = players.of(opponent.botSide),
            )
        }
    }

    private fun launch(action: String, block: suspend () -> Unit) {
        viewModelScope.launch { attempt(action, block) }
    }

    private suspend fun attempt(action: String, block: suspend () -> Unit) {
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

    private companion object {
        const val TAG = "PlayViewModel"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
