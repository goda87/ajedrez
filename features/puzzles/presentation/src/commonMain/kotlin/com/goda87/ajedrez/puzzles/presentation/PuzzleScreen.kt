package com.goda87.ajedrez.puzzles.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.ChessBoard
import com.goda87.ajedrez.chessboard.localizedSan
import com.goda87.ajedrez.coachui.CoachAvatar
import com.goda87.ajedrez.coachui.motifText
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.ErrorContent
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.puzzles.domain.PuzzleAttempt
import com.goda87.ajedrez.puzzles.domain.PuzzleBook
import com.goda87.ajedrez.puzzles.domain.PuzzleMode
import com.goda87.ajedrez.puzzles.presentation.resources.Res
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_again
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_correct
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_daily
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_find_black
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_find_white
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_hint
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_level
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_loading_error
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_more
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_next
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_rated
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_rating_change
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_show_solution
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_solution_was
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_solved
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_solved_with_help
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_streak
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_streak_count
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_streak_over
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_was
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_wrong
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.puzzleScreen(navigator: Navigator) {
    entry<PuzzleRoute> { route ->
        val viewModel: PuzzleViewModel = metroViewModel()
        LaunchedEffect(route) { viewModel.open(route.puzzleMode) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        PuzzleScreen(
            state = state,
            actions = PuzzleActions(
                onMove = viewModel::onMove,
                onHint = viewModel::onHint,
                onNext = viewModel::onNext,
                onReload = viewModel::onReload,
            ),
            onBack = navigator::goBack,
        )
    }
}

internal data class PuzzleActions(
    val onMove: (Move) -> Unit = {},
    val onHint: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onReload: () -> Unit = {},
)

@Composable
internal fun PuzzleScreen(
    state: PuzzleUiState,
    actions: PuzzleActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = when ((state as? PuzzleUiState.Solving)?.mode) {
        PuzzleMode.Daily -> stringResource(Res.string.puzzles_daily)
        PuzzleMode.Streak -> stringResource(Res.string.puzzles_streak)
        is PuzzleMode.Theme -> (state as PuzzleUiState.Solving).mode.let { (it as PuzzleMode.Theme).theme.label() }
        else -> stringResource(Res.string.puzzles_rated)
    }
    Scaffold(modifier = modifier, topBar = { AppTopBar(title = title, onBack = onBack) }) { padding ->
        val inner = Modifier.fillMaxSize().padding(padding)
        when (state) {
            PuzzleUiState.Loading -> LoadingContent(inner)

            PuzzleUiState.Unavailable -> ErrorContent(
                inner,
                stringResource(Res.string.puzzles_loading_error),
                actions.onReload,
            )

            is PuzzleUiState.Solving -> SolvingContent(state, actions, inner)
        }
    }
}

@Composable
private fun SolvingContent(state: PuzzleUiState.Solving, actions: PuzzleActions, modifier: Modifier) {
    BoxWithConstraints(modifier.padding(AppTheme.spacing.m)) {
        val spacing = Arrangement.spacedBy(AppTheme.spacing.m)
        if (maxWidth > maxHeight) {
            val boardSide = maxHeight
            Row(horizontalArrangement = spacing) {
                ChessBoard(state.board, onMove = actions.onMove, modifier = Modifier.width(boardSide))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = spacing) {
                    Panel(state, actions)
                }
            }
        } else {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacing) {
                StatusCard(state)
                ChessBoard(state.board, onMove = actions.onMove, modifier = Modifier.fillMaxWidth())
                Buttons(state, actions)
                Details(state)
            }
        }
    }
}

@Composable
private fun ColumnScope.Panel(state: PuzzleUiState.Solving, actions: PuzzleActions) {
    StatusCard(state)
    Buttons(state, actions)
    Details(state)
}

/** The coach says what to do and how it went. */
@Composable
private fun StatusCard(state: PuzzleUiState.Solving) {
    val wrong = state.status == PuzzleStatus.WRONG || state.status == PuzzleStatus.STREAK_OVER
    Card(
        modifier = Modifier.fillMaxWidth().testTag("puzzle_status"),
        colors = when {
            wrong -> CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)

            state.status == PuzzleStatus.SOLVED -> CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            )

            else -> CardDefaults.cardColors()
        },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(AppTheme.spacing.s),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoachAvatar()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                statusLines(state).forEach { line ->
                    Text(line, modifier = Modifier.testTag("puzzle_says"))
                }
            }
        }
    }
}

@Composable
private fun statusLines(state: PuzzleUiState.Solving): List<String> {
    val find = stringResource(
        if (state.solver ==
            Side.WHITE
        ) {
            Res.string.puzzles_find_white
        } else {
            Res.string.puzzles_find_black
        },
    )
    val streak = state.streak?.let { stringResource(Res.string.puzzles_streak_count, it) }
    return when (state.status) {
        PuzzleStatus.SETUP, PuzzleStatus.YOUR_TURN -> listOfNotNull(streak, find)

        PuzzleStatus.CORRECT -> listOf(stringResource(Res.string.puzzles_correct))

        PuzzleStatus.WRONG -> listOf(stringResource(Res.string.puzzles_wrong))

        PuzzleStatus.SOLVED -> listOfNotNull(
            stringResource(if (state.clean) Res.string.puzzles_solved else Res.string.puzzles_solved_with_help),
            streak,
        )

        PuzzleStatus.STREAK_OVER -> listOfNotNull(
            stringResource(Res.string.puzzles_streak_over, state.streak ?: 0),
            state.solutionSan?.let { stringResource(Res.string.puzzles_solution_was, localizedSan(it)) },
        )
    }
}

@Composable
private fun Buttons(state: PuzzleUiState.Solving, actions: PuzzleActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        when {
            state.isFinished -> Button(onClick = actions.onNext, modifier = Modifier.testTag("puzzle_next")) {
                Text(
                    stringResource(
                        when {
                            state.mode == PuzzleMode.Daily -> Res.string.puzzles_more
                            state.status == PuzzleStatus.STREAK_OVER -> Res.string.puzzles_again
                            else -> Res.string.puzzles_next
                        },
                    ),
                )
            }

            state.canHint -> OutlinedButton(onClick = actions.onHint, modifier = Modifier.testTag("puzzle_hint")) {
                Text(stringResource(Res.string.puzzles_hint))
            }

            state.canShowSolution -> OutlinedButton(
                onClick = actions.onHint,
                modifier = Modifier.testTag("puzzle_solution"),
            ) {
                Text(stringResource(Res.string.puzzles_show_solution))
            }
        }
    }
}

/** Once finished: the level, the themes and what the key move did. */
@Composable
private fun Details(state: PuzzleUiState.Solving) {
    if (!state.isFinished) {
        if (state.mode != PuzzleMode.Streak) {
            Text(
                stringResource(Res.string.puzzles_level, state.rating),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        state.ratingChange?.let { change ->
            Text(
                stringResource(
                    Res.string.puzzles_rating_change,
                    state.rating,
                    if (change >=
                        0
                    ) {
                        "+$change"
                    } else {
                        "$change"
                    },
                ),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("puzzle_rating"),
            )
        }
        if (state.themes.isNotEmpty()) {
            Text(stringResource(Res.string.puzzles_theme_was, state.themes.map { it.label() }.joinToString(", ")))
        }
        state.motif?.let { Text(motifText(it), style = MaterialTheme.typography.bodyMedium) }
    }
}

@Preview
@Composable
private fun PuzzleScreenPreview() {
    val puzzle = PuzzleBook.parse(
        "AQcMH\t4k3/5p2/p3p1p1/1p1bPN2/5PNP/8/1K6/8 b - - 0 50\te6f5 g4f6 e8e7 f6d5\t429\tfork",
    )
        .puzzles.single()
    val model =
        PuzzleModel(
            PuzzleMode.Rated,
            PuzzleAttempt(puzzle),
            shownPly = 1,
            status = PuzzleStatus.YOUR_TURN,
            ratingBefore = 640,
        )
    AppTheme { PuzzleScreen(model.toUiState(), PuzzleActions(), onBack = {}) }
}

@Preview
@Composable
private fun PuzzleScreenSolvedPreview() {
    val puzzle = PuzzleBook.parse(
        "AQcMH\t4k3/5p2/p3p1p1/1p1bPN2/5PNP/8/1K6/8 b - - 0 50\te6f5 g4f6 e8e7 f6d5\t429\tfork",
    )
        .puzzles.single()
    val solved = PuzzleAttempt(puzzle, ply = 4)
    val model =
        PuzzleModel(
            PuzzleMode.Rated,
            solved,
            shownPly = 4,
            status = PuzzleStatus.SOLVED,
            ratingBefore = 640,
            ratingAfter = 652,
        )
    AppTheme { PuzzleScreen(model.toUiState(), PuzzleActions(), onBack = {}, modifier = Modifier.width(400.dp)) }
}
