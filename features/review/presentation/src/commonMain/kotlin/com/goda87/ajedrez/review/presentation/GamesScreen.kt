package com.goda87.ajedrez.review.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.EmptyContent
import com.goda87.ajedrez.designsystem.component.ErrorContent
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.review.presentation.resources.Res
import com.goda87.ajedrez.review.presentation.resources.review_black
import com.goda87.ajedrez.review.presentation.resources.review_games_empty
import com.goda87.ajedrez.review.presentation.resources.review_games_last
import com.goda87.ajedrez.review.presentation.resources.review_games_title
import com.goda87.ajedrez.review.presentation.resources.review_move_count
import com.goda87.ajedrez.review.presentation.resources.review_players
import com.goda87.ajedrez.review.presentation.resources.review_result_black
import com.goda87.ajedrez.review.presentation.resources.review_result_draw
import com.goda87.ajedrez.review.presentation.resources.review_result_unfinished
import com.goda87.ajedrez.review.presentation.resources.review_result_white
import com.goda87.ajedrez.review.presentation.resources.review_white
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.gamesScreen(navigator: Navigator) {
    entry<GamesRoute> {
        val viewModel: GamesViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        GamesScreen(
            state = state,
            onOpen = { navigator.navigate(ReviewRoute(it)) },
            onRetry = viewModel::load,
            onBack = navigator::goBack,
        )
    }
}

internal sealed interface GamesUiState {
    data object Loading : GamesUiState

    data object Empty : GamesUiState

    data object Error : GamesUiState

    data class Content(val games: List<GameItemUi>) : GamesUiState
}

/** [white]/[black]: the names, `null` for a guest. */
internal data class GameItemUi(
    /** The game's `ReviewableGame.id`, which opens its review. */
    val key: String,
    val white: String?,
    val black: String?,
    val result: GameResult?,
    val moves: Int,
    val isLast: Boolean,
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class GamesViewModel(
    private val games: ReviewableGames,
    private val logger: Logger,
) : ViewModel() {
    private val _state = MutableStateFlow<GamesUiState>(GamesUiState.Loading)
    val state: StateFlow<GamesUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.value = GamesUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                val items = games.all().map { game ->
                    GameItemUi(
                        key = game.id,
                        white = game.players.white,
                        black = game.players.black,
                        result = game.game.result,
                        moves = game.game.moves.size,
                        isLast = game.isCurrent,
                    )
                }
                if (items.isEmpty()) GamesUiState.Empty else GamesUiState.Content(items)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                logger.error(TAG, "Could not list the games", error)
                GamesUiState.Error
            }
        }
    }

    private companion object {
        const val TAG = "GamesViewModel"
    }
}

@Composable
internal fun GamesScreen(
    state: GamesUiState,
    onOpen: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.review_games_title), onBack = onBack) },
    ) { padding ->
        val inner = Modifier.fillMaxSize().padding(padding)
        when (state) {
            GamesUiState.Loading -> LoadingContent(inner)

            GamesUiState.Empty -> EmptyContent(inner, stringResource(Res.string.review_games_empty))

            GamesUiState.Error -> ErrorContent(inner, onRetry = onRetry)

            is GamesUiState.Content -> LazyColumn(
                modifier = inner.testTag("games"),
                contentPadding = PaddingValues(AppTheme.spacing.m),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
            ) {
                items(state.games, key = { it.key }) { game -> GameCard(game, onClick = { onOpen(game.key) }) }
            }
        }
    }
}

@Composable
private fun GameCard(game: GameItemUi, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("game_${game.key}")) {
        Column(Modifier.padding(AppTheme.spacing.m), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            if (game.isLast) {
                Text(
                    stringResource(Res.string.review_games_last),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                stringResource(
                    Res.string.review_players,
                    sideName(Side.WHITE, game.white),
                    sideName(Side.BLACK, game.black),
                ),
                fontWeight = FontWeight.Bold,
            )
            Text(
                resultText(game.result) + " · " +
                    pluralStringResource(Res.plurals.review_move_count, game.moves, game.moves),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The player's name, or the colour for a guest. */
@Composable
internal fun sideName(side: Side, name: String?): String =
    name ?: stringResource(if (side == Side.WHITE) Res.string.review_white else Res.string.review_black)

@Composable
internal fun resultText(result: GameResult?): String = stringResource(
    when (result?.winner) {
        Side.WHITE -> Res.string.review_result_white
        Side.BLACK -> Res.string.review_result_black
        null -> if (result == null) Res.string.review_result_unfinished else Res.string.review_result_draw
    },
)

@Preview
@Composable
private fun GamesScreenPreview() {
    AppTheme {
        GamesScreen(
            state = GamesUiState.Content(
                listOf(
                    GameItemUi("a", "Ana", "Hormi", GameResult.Checkmate(Side.WHITE), 23, isLast = true),
                    GameItemUi("b", null, null, GameResult.Agreement, 40, isLast = false),
                ),
            ),
            onOpen = {},
            onRetry = {},
            onBack = {},
        )
    }
}
