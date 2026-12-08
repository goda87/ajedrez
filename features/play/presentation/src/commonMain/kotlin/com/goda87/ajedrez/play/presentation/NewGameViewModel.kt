package com.goda87.ajedrez.play.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.ListBotsUseCase
import com.goda87.ajedrez.play.domain.NewGameChoice
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.StartNewGameUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class NewGameUiState(
    val bots: List<BotUi>,
    /** `null` = random. */
    val humanSide: Side?,
    /** The bot of the current game, highlighted so "play again" is one tap away. */
    val lastBotId: String?,
)

internal sealed interface NewGameEvent {
    data object Started : NewGameEvent
}

/** "Nueva partida": two players on this device, or one of the bots. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class NewGameViewModel(
    listBots: ListBotsUseCase,
    observeLocalGame: ObserveLocalGameUseCase,
    private val startNewGame: StartNewGameUseCase,
    private val logger: Logger,
) : ViewModel() {
    private val currentBot = observeLocalGame().value.opponent as? Opponent.Bot

    private val _state = MutableStateFlow(
        NewGameUiState(
            bots = listBots().map { botUi(it.id, it.approxElo) },
            humanSide = currentBot?.humanSide ?: Side.WHITE,
            lastBotId = currentBot?.botId,
        ),
    )
    val state: StateFlow<NewGameUiState> = _state.asStateFlow()

    private val _events = Channel<NewGameEvent>(Channel.BUFFERED)
    val events: Flow<NewGameEvent> = _events.receiveAsFlow()

    fun onSideChange(side: Side?) = _state.update { it.copy(humanSide = side) }

    fun onPassAndPlay() = start(NewGameChoice.PassAndPlay)

    fun onBotChosen(botId: String) = start(NewGameChoice.AgainstBot(botId, _state.value.humanSide))

    private fun start(choice: NewGameChoice) {
        viewModelScope.launch {
            try {
                startNewGame(choice)
                _events.send(NewGameEvent.Started)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                // Nothing changed: the person stays on this screen and can try again.
                logger.error(TAG, "Could not start $choice", error)
            }
        }
    }

    private companion object {
        const val TAG = "NewGameViewModel"
    }
}
