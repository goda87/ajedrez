package com.goda87.ajedrez.play.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.coach.Coach
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.EndGameUseCase
import com.goda87.ajedrez.play.domain.GameEnding
import com.goda87.ajedrez.play.domain.ListBotsUseCase
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.NewGameChoice
import com.goda87.ajedrez.play.domain.ObserveCoachSettingsUseCase
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.PlayBotMoveUseCase
import com.goda87.ajedrez.play.domain.PlayMoveUseCase
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.domain.RecordBotResultUseCase
import com.goda87.ajedrez.play.domain.ResolveCoachedSidesUseCase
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The game on this device, against a person or a bot. Every action is persisted, so the game survives restarts.
 * Whenever it is the bot's turn the bot is asked to move; any change to the game meanwhile (undo, new game)
 * cancels that request. When a game against a bot ends, its result is counted for the active profile.
 *
 * With the coach on, a coached player's move is reviewed before the game goes on (the bot answers, or the other
 * player moves): a bad enough move stops the game with a warning until the mover takes it back or keeps it. Against
 * a bot the person is coached with the active player's settings; in a two-player game, each player with a profile
 * with their own. See [CoachTurns].
 */
@OptIn(ExperimentalCoroutinesApi::class)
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
    observeCoachSettings: ObserveCoachSettingsUseCase,
    private val resolveCoachedSides: ResolveCoachedSidesUseCase,
    coach: Coach,
    private val logger: Logger,
) : ViewModel() {
    private val localGame = observeLocalGame()
    private val bots = listBots()
    private val coachTurns = CoachTurns(coach)

    /**
     * The coached sides, for the players they were resolved for: only who plays, and the active player's settings,
     * change them. `null` until the first resolution.
     */
    private val coachedSides: StateFlow<CoachedSides?> =
        combine(localGame.map { it.whoPlays }.distinctUntilChanged(), observeCoachSettings(), ::Pair)
            .mapLatest { (who, active) ->
                val sides = attemptOr(emptyMap(), "find the coached sides") {
                    resolveCoachedSides(LocalGame(opponent = who.first, players = who.second), active)
                }
                CoachedSides(who, sides)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val state: StateFlow<PlayUiState> = combine(localGame, coachedSides, coachTurns.state) { game, coached, coach ->
        game.toUiState(bots).withCoach(game, coached.sidesFor(game), coach)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        localGame.value.toUiState(bots),
    )

    init {
        viewModelScope.launch {
            combine(localGame, coachedSides, ::Pair).collectLatest { (game, coached) ->
                cancelKeepMoveUnlessItGoesOn(game.game)
                coachTurns.onGameChanged(game.game)
                // Wait for the coached sides of these players: the bot must not answer before the coach looked.
                if (coached?.who != game.whoPlays) return@collectLatest
                val sides = coached.sides
                when {
                    game.isBotTurn -> {
                        val botMayMove = attemptOr(true, "review the move") { coachTurns.reviewLastMove(game, sides) }
                        if (botMayMove) attempt("let the bot move") { playBotMove() }
                    }

                    game.hasUncountedResult -> {
                        attempt("count the result") { recordBotResult() }
                    }

                    game.opponent == Opponent.Human -> {
                        attempt("review the move") { coachTurns.reviewLastMove(game, sides) }
                    }
                }
            }
        }
    }

    private var keepMoveJob: Job? = null

    /** The game [keepMoveJob] answers. */
    private var keepMoveFor: Game? = null
    private var hintJob: Job? = null

    /** The mover keeps the move the coach warned about: the game goes on (against a bot, it answers now). */
    fun onKeepMove() {
        coachTurns.dismissWarning()
        // A double tap must not start a second search for the same answer.
        if (keepMoveJob?.isActive == true) return
        keepMoveFor = localGame.value.game
        keepMoveJob = viewModelScope.launch { attempt("let the bot move") { playBotMove() } }
    }

    /**
     * Undo, a new game, a rematch or another player: the bot's answer is no longer wanted, and a search still
     * running would hold the engine and swallow the next "Mantener jugada". Its own move only takes the game on.
     */
    private fun cancelKeepMoveUnlessItGoesOn(game: Game) {
        val keptFor = keepMoveFor ?: return
        val goesOn = game.initialPosition == keptFor.initialPosition &&
            game.moves.size > keptFor.moves.size &&
            game.moves.subList(0, keptFor.moves.size) == keptFor.moves
        if (!goesOn && game != keptFor) {
            keepMoveJob?.cancel()
            keepMoveFor = null
        }
    }

    /** The next, more precise hint for the person's move. Only the latest request counts. */
    fun onHint() {
        hintJob?.cancel()
        hintJob = viewModelScope.launch {
            attempt("hint") {
                val game = localGame.value
                coachTurns.nextHint(game, coachedSides.value.sidesFor(game))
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
                humanProfile = players.profileOf(opponent.humanSide),
            )
        }
    }

    private fun launch(action: String, block: suspend () -> Unit) {
        viewModelScope.launch { attempt(action, block) }
    }

    private suspend fun attempt(action: String, block: suspend () -> Unit) = attemptOr(Unit, action, block)

    /** Runs [block]; on failure logs it and returns [fallback]. The game state is unchanged: nothing moves. */
    private suspend fun <T> attemptOr(fallback: T, action: String, block: suspend () -> T): T = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (
        @Suppress("TooGenericExceptionCaught") error: Exception,
    ) {
        logger.error(TAG, "Could not $action", error)
        fallback
    }

    private companion object {
        const val TAG = "PlayViewModel"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

private val LocalGame.whoPlays: Pair<Opponent, Players> get() = opponent to players

/** The coached sides of the players [who]. */
private data class CoachedSides(val who: Pair<Opponent, Players>, val sides: Map<Side, CoachSettings>)

/** No coach until the sides of [game]'s players are known. */
private fun CoachedSides?.sidesFor(game: LocalGame): Map<Side, CoachSettings> =
    this?.takeIf { it.who == game.whoPlays }?.sides.orEmpty()
