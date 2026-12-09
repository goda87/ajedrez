package com.goda87.ajedrez.play.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.BotProgress
import com.goda87.ajedrez.play.domain.ListBotsUseCase
import com.goda87.ajedrez.play.domain.NewGameChoice
import com.goda87.ajedrez.play.domain.ObserveBotProgressUseCase
import com.goda87.ajedrez.play.domain.ObserveCoachSettingsUseCase
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.domain.StartNewGameUseCase
import com.goda87.ajedrez.play.domain.UpdateCoachSettingsUseCase
import com.goda87.ajedrez.profiles.domain.ObserveActiveProfileUseCase
import com.goda87.ajedrez.profiles.domain.ObserveProfilesUseCase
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class NewGameUiState(
    val bots: List<BotUi>,
    /** `null` = random. */
    val humanSide: Side?,
    /** The bot of the current game, highlighted so "play again" is one tap away. */
    val lastBotId: String?,
    /** The profiles' nicknames, to pick who plays each side of a two-player game. */
    val playerNames: List<String> = emptyList(),
    /** Two-player game; `null` = a guest without a profile. */
    val players: Players = Players(),
    /** The active player's results against each bot, and the bot to try next. */
    val progress: BotProgress = BotProgress(),
    /** The active player's coach, for games against the bots. */
    val coachEnabled: Boolean = false,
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
    observeProfiles: ObserveProfilesUseCase,
    observeActiveProfile: ObserveActiveProfileUseCase,
    observeBotProgress: ObserveBotProgressUseCase,
    observeCoachSettings: ObserveCoachSettingsUseCase,
    private val updateCoachSettings: UpdateCoachSettingsUseCase,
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

    private var activeName: String? = null
    private var activeProfile: String? = null

    /** Nicknames are unique among profiles (`NicknameProblem.TAKEN`), so the UI can pick players by name. */
    private var profileIdsByName: Map<String, String> = emptyMap()

    init {
        viewModelScope.launch {
            combine(observeProfiles(), observeActiveProfile()) { profiles, active -> profiles to active }
                .collect { (profiles, active) ->
                    activeName = active?.nickname
                    activeProfile = active?.id?.value
                    profileIdsByName = profiles.associate { it.nickname to it.id.value }
                    val names = profiles.map { it.nickname }
                    _state.update { state ->
                        // Default: the active player has white, the next one black.
                        val players = state.players.takeIf { it != Players() && it.isAmong(names) }
                            ?: Players(white = activeName, black = names.firstOrNull { it != activeName })
                        state.copy(playerNames = names, players = players)
                    }
                }
        }
        viewModelScope.launch {
            observeBotProgress().collect { progress -> _state.update { it.copy(progress = progress) } }
        }
        viewModelScope.launch {
            observeCoachSettings().collect { coach -> _state.update { it.copy(coachEnabled = coach.enabled) } }
        }
    }

    fun onCoachChange(enabled: Boolean) {
        viewModelScope.launch {
            try {
                updateCoachSettings { it.copy(enabled = enabled) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                // The switch stays as it was: it follows the stored settings.
                logger.error(TAG, "Could not change the coach", error)
            }
        }
    }

    fun onSideChange(side: Side?) = _state.update { it.copy(humanSide = side) }

    /** Picking for one side the player the other side has swaps them, so nobody plays against themselves. */
    fun onPlayerChange(side: Side, name: String?) = _state.update { state ->
        val current = state.players
        val other = current.of(side.opposite)
        val otherNow = if (name != null && name == other) current.of(side) else other
        val players = if (side == Side.WHITE) Players(name, otherNow) else Players(otherNow, name)
        state.copy(players = players)
    }

    /** Each player with a profile gets the game in their archive; guests (one or both sides) have none. */
    fun onPassAndPlay() {
        val players = _state.value.players
        start(
            NewGameChoice.PassAndPlay(
                players.copy(
                    whiteProfile = players.white?.let(profileIdsByName::get),
                    blackProfile = players.black?.let(profileIdsByName::get),
                ),
            ),
        )
    }

    /** [botName] as shown on screen, to name the bot's side. */
    fun onBotChosen(botId: String, botName: String) = start(
        NewGameChoice.AgainstBot(
            botId,
            _state.value.humanSide,
            humanName = activeName,
            botName = botName,
            humanProfile = activeProfile,
        ),
    )

    private fun Players.isAmong(names: List<String>) = listOfNotNull(white, black).all { it in names }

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
