package com.goda87.ajedrez.review.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.coach.GameAnalyzer
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.review.domain.AnalyseGameUseCase
import com.goda87.ajedrez.review.domain.AnalysisProgress
import com.goda87.ajedrez.review.domain.solvesMoment
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The review of one game (plan 3.4). The screen calls [open] with the route's game; the engine goes through the
 * game in the background while the person can already step through the moves, and the result is cached.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class ReviewViewModel(
    private val games: ReviewableGames,
    private val analyseGame: AnalyseGameUseCase,
    private val analyzer: GameAnalyzer,
    private val openings: OpeningBookLoader,
    private val logger: Logger,
) : ViewModel() {
    /** `null` until the game is found. */
    private var model: ReviewModel? = null
    private var openedKey: String? = null
    private var retryJob: Job? = null

    private val _state = MutableStateFlow<ReviewUiState>(ReviewUiState.Loading)

    /** Derived right away on every change, so stepping through the moves answers at once. */
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    /** Main thread only: every change of the model goes through here. */
    private fun update(change: (ReviewModel) -> ReviewModel) {
        val current = model ?: return
        val updated = change(current)
        model = updated
        _state.value = updated.toUiState()
    }

    /**
     * Opens the game [gameKey]. Opening the same game again does nothing, unless something failed: then it tries
     * again (the analysis, or reading the game), which is what "Intentarlo otra vez" does.
     */
    fun open(gameKey: String) {
        if (openedKey == gameKey) {
            tryAgain()
            return
        }
        openedKey = gameKey
        load(gameKey)
    }

    private fun tryAgain() {
        val failed = model?.takeIf { it.analysisFailed }
        if (failed != null) {
            update { it.copy(analysisFailed = false, progress = 0f) }
            viewModelScope.launch { analyse(failed.game) }
        } else if (_state.value == ReviewUiState.Error) {
            openedKey?.let(::load)
        }
    }

    private fun load(gameKey: String) {
        _state.value = ReviewUiState.Loading
        viewModelScope.launch {
            val found = logger.runCatchingLogged("find the game") { games.find(gameKey) }
            val game = found.getOrElse {
                _state.value = ReviewUiState.Error
                return@launch
            }
            if (game == null) {
                _state.value = ReviewUiState.NotFound
                return@launch
            }
            model = ReviewModel(game = game, ply = game.game.moves.size)
            update { it }
            launch { nameOpening(game) }
            analyse(game)
        }
    }

    private suspend fun nameOpening(game: ReviewableGame) {
        val opening =
            logger.runCatchingLogged("name the opening") { openings.book().openingOf(game.game) }.getOrNull() ?: return
        update { it.copy(opening = opening) }
    }

    private suspend fun analyse(game: ReviewableGame) {
        logger.runCatchingLogged("analyse the game") {
            analyseGame(game.key, game.game).collect { progress ->
                update { current ->
                    when (progress) {
                        is AnalysisProgress.Running -> current.copy(progress = progress.fraction)
                        is AnalysisProgress.Done -> current.copy(progress = null, analysis = progress.analysis)
                    }
                }
            }
        }.onFailure { update { it.copy(analysisFailed = true) } }
    }

    /** Ignored while retrying a moment: the board belongs to the retry. */
    fun onSelectPly(ply: Int) = update { current ->
        if (current.retry != null) current else current.copy(ply = ply.coerceIn(0, current.game.game.moves.size))
    }

    fun onFirst() = onSelectPly(0)

    fun onPrevious() = model?.let { onSelectPly(it.ply - 1) }

    fun onNext() = model?.let { onSelectPly(it.ply + 1) }

    fun onLast() = model?.let { onSelectPly(it.game.game.moves.size) }

    /** "Reintentar este momento": the board goes back to before move [index], for the person to find better. */
    fun onRetry(index: Int) = update { current -> current.copy(retry = Retry(index), ply = index) }

    fun onRetryMove(move: Move) {
        val retry = model?.retry?.takeIf { it.status == RetryStatus.TRYING || it.status == RetryStatus.WRONG } ?: return
        val position = checkNotNull(model).game.game.positions[retry.index]
        if (!position.isLegal(move)) return
        update { it.copy(retry = retry.copy(status = RetryStatus.CHECKING, tried = move)) }
        retryJob = viewModelScope.launch {
            val verdict = logger.runCatchingLogged("check the retry") { analyzer.classify(position, move) }.getOrNull()
            val status = when {
                verdict == null -> RetryStatus.TRYING
                verdict.solvesMoment -> RetryStatus.SOLVED
                else -> RetryStatus.WRONG
            }
            update { now -> now.copy(retry = now.retry?.copy(status = status)) }
        }
    }

    fun onShowSolution() = update { current -> current.copy(retry = current.retry?.copy(solutionShown = true)) }

    fun onExitRetry() {
        retryJob?.cancel()
        update { current -> current.copy(retry = null, ply = (current.retry?.index ?: (current.ply - 1)) + 1) }
    }
}

/** Runs [block]; a failure is logged and returned, a cancellation goes on. */
private suspend fun <T> Logger.runCatchingLogged(what: String, block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (
    @Suppress("TooGenericExceptionCaught") error: Exception,
) {
    error(TAG, "Could not $what", error)
    Result.failure(error)
}

private const val TAG = "ReviewViewModel"
