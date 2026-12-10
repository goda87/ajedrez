package com.goda87.ajedrez.review.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.ChessBoard
import com.goda87.ajedrez.chessboard.localizedSan
import com.goda87.ajedrez.coach.GameAnalysis
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.MoveVerdict
import com.goda87.ajedrez.coachui.CoachAvatar
import com.goda87.ajedrez.coachui.MoveClassBadge
import com.goda87.ajedrez.coachui.coachName
import com.goda87.ajedrez.coachui.label
import com.goda87.ajedrez.coachui.motifText
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.EmptyContent
import com.goda87.ajedrez.designsystem.component.ErrorContent
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.review.domain.Opening
import com.goda87.ajedrez.review.presentation.resources.Res
import com.goda87.ajedrez.review.presentation.resources.review_accuracy
import com.goda87.ajedrez.review.presentation.resources.review_analysing
import com.goda87.ajedrez.review.presentation.resources.review_analysis_failed
import com.goda87.ajedrez.review.presentation.resources.review_analysis_retry
import com.goda87.ajedrez.review.presentation.resources.review_best_was
import com.goda87.ajedrez.review.presentation.resources.review_blacks
import com.goda87.ajedrez.review.presentation.resources.review_error
import com.goda87.ajedrez.review.presentation.resources.review_first
import com.goda87.ajedrez.review.presentation.resources.review_key_moments
import com.goda87.ajedrez.review.presentation.resources.review_last
import com.goda87.ajedrez.review.presentation.resources.review_move_class
import com.goda87.ajedrez.review.presentation.resources.review_next
import com.goda87.ajedrez.review.presentation.resources.review_no_key_moments
import com.goda87.ajedrez.review.presentation.resources.review_not_found
import com.goda87.ajedrez.review.presentation.resources.review_opening
import com.goda87.ajedrez.review.presentation.resources.review_players
import com.goda87.ajedrez.review.presentation.resources.review_previous
import com.goda87.ajedrez.review.presentation.resources.review_retry
import com.goda87.ajedrez.review.presentation.resources.review_retry_back
import com.goda87.ajedrez.review.presentation.resources.review_retry_checking
import com.goda87.ajedrez.review.presentation.resources.review_retry_prompt
import com.goda87.ajedrez.review.presentation.resources.review_retry_show
import com.goda87.ajedrez.review.presentation.resources.review_retry_solved
import com.goda87.ajedrez.review.presentation.resources.review_retry_wrong
import com.goda87.ajedrez.review.presentation.resources.review_start
import com.goda87.ajedrez.review.presentation.resources.review_title
import com.goda87.ajedrez.review.presentation.resources.review_whites
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.reviewScreen(navigator: Navigator) {
    entry<ReviewRoute> { route ->
        val viewModel: ReviewViewModel = metroViewModel()
        LaunchedEffect(route.gameKey) { viewModel.open(route.gameKey) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        ReviewScreen(
            state = state,
            actions = ReviewActions(
                onSelectPly = viewModel::onSelectPly,
                onFirst = viewModel::onFirst,
                onPrevious = { viewModel.onPrevious() },
                onNext = { viewModel.onNext() },
                onLast = { viewModel.onLast() },
                onRetry = viewModel::onRetry,
                onRetryMove = viewModel::onRetryMove,
                onShowSolution = viewModel::onShowSolution,
                onExitRetry = viewModel::onExitRetry,
                onReload = viewModel::onReload,
                onRetryAnalysis = viewModel::onRetryAnalysis,
            ),
            onBack = navigator::goBack,
        )
    }
}

internal data class ReviewActions(
    val onSelectPly: (Int) -> Unit = {},
    val onFirst: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onLast: () -> Unit = {},
    val onRetry: (Int) -> Unit = {},
    val onRetryMove: (Move) -> Unit = {},
    val onShowSolution: () -> Unit = {},
    val onExitRetry: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onRetryAnalysis: () -> Unit = {},
)

@Composable
internal fun ReviewScreen(
    state: ReviewUiState,
    actions: ReviewActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.review_title), onBack = onBack) },
    ) { padding ->
        val inner = Modifier.fillMaxSize().padding(padding)
        when (state) {
            ReviewUiState.Loading -> LoadingContent(inner)
            ReviewUiState.NotFound -> EmptyContent(inner, stringResource(Res.string.review_not_found))
            ReviewUiState.Error -> ErrorContent(inner, stringResource(Res.string.review_error), actions.onReload)
            is ReviewUiState.Ready -> ReadyContent(state, actions, inner)
        }
    }
}

@Composable
private fun ReadyContent(state: ReviewUiState.Ready, actions: ReviewActions, modifier: Modifier) {
    val onBoardMove: (Move) -> Unit = if (state.retry != null) actions.onRetryMove else { _ -> }
    BoxWithConstraints(modifier.padding(AppTheme.spacing.m)) {
        val spacing = Arrangement.spacedBy(AppTheme.spacing.m)
        if (maxWidth > maxHeight) {
            // The board column is as wide as the board: the arrows below must not stretch it over the panel.
            val boardSide = minOf(maxHeight - ReviewLayout.NAVIGATION_HEIGHT, maxWidth * ReviewLayout.BOARD_SHARE)
            Row(horizontalArrangement = spacing) {
                Column(Modifier.width(boardSide), verticalArrangement = spacing) {
                    ChessBoard(state.board, onMove = onBoardMove, modifier = Modifier.fillMaxWidth())
                    MoveNavigation(state, actions)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = spacing) {
                    ReviewPanel(state, actions)
                }
            }
        } else {
            val scroll = rememberScrollState()
            var headerHeight by remember { mutableIntStateOf(0) }
            // A retry starts further down, at a key moment: bring the board, and the coach below it, into view.
            val retrying = state.retry?.moment?.index
            val gap = with(LocalDensity.current) { AppTheme.spacing.m.roundToPx() }
            LaunchedEffect(retrying) { if (retrying != null) scroll.animateScrollTo(headerHeight + gap) }
            Column(Modifier.verticalScroll(scroll), verticalArrangement = spacing) {
                Header(state, Modifier.onSizeChanged { headerHeight = it.height })
                // While retrying, the coach's question goes above the board, so both fit on a phone.
                if (retrying != null) CoachCard(state, actions, compact = true)
                ChessBoard(state.board, onMove = onBoardMove, modifier = Modifier.fillMaxWidth())
                MoveNavigation(state, actions)
                ReviewPanel(state, actions, withHeader = false, withCoach = retrying == null)
            }
        }
    }
}

@Composable
private fun ColumnScope.ReviewPanel(
    state: ReviewUiState.Ready,
    actions: ReviewActions,
    withHeader: Boolean = true,
    withCoach: Boolean = true,
) {
    if (withHeader) Header(state)
    if (withCoach) CoachCard(state, actions)
    state.progress?.let { progress ->
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().testTag("review_progress"))
    }
    EvalGraph(state.evals, state.ply, state.moments, actions.onSelectPly)
    if (state.analysisFailed) {
        OutlinedButton(onClick = actions.onRetryAnalysis, modifier = Modifier.testTag("review_retry_analysis")) {
            Text(stringResource(Res.string.review_analysis_retry))
        }
    }
    if (state.retry == null && state.progress == null &&
        !state.analysisFailed
    ) {
        KeyMoments(state.moments, actions.onRetry)
    }
    MoveList(state.moves, onSelect = { index -> actions.onSelectPly(index + 1) }, enabled = state.retry == null)
}

@Composable
private fun Header(state: ReviewUiState.Ready, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        Text(
            stringResource(
                Res.string.review_players,
                sideName(Side.WHITE, state.white),
                sideName(Side.BLACK, state.black),
            ),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(resultText(state.result), color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.opening?.let {
            Text(
                stringResource(Res.string.review_opening, it.name),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("review_opening"),
            )
        }
        state.whiteAccuracy?.let { accuracy ->
            Text(
                stringResource(Res.string.review_accuracy, sideName(Side.WHITE, state.white), accuracy),
                modifier = Modifier.testTag("review_accuracy_white"),
            )
        }
        state.blackAccuracy?.let { accuracy ->
            Text(
                stringResource(Res.string.review_accuracy, sideName(Side.BLACK, state.black), accuracy),
                modifier = Modifier.testTag("review_accuracy_black"),
            )
        }
    }
}

@Composable
private fun MoveNavigation(state: ReviewUiState.Ready, actions: ReviewActions) {
    val enabled = state.retry == null
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        val back = enabled && state.ply > 0
        val forward = enabled && state.ply < state.plies
        NavButton(Icons.AutoMirrored.Filled.ArrowBack, Res.string.review_first, "review_first", back, actions.onFirst)
        NavButton(
            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            Res.string.review_previous,
            "review_previous",
            back,
            actions.onPrevious,
        )
        NavButton(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            Res.string.review_next,
            "review_next",
            forward,
            actions.onNext,
        )
        NavButton(
            Icons.AutoMirrored.Filled.ArrowForward,
            Res.string.review_last,
            "review_last",
            forward,
            actions.onLast,
        )
    }
}

@Composable
private fun NavButton(icon: ImageVector, label: StringResource, tag: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.testTag(tag)) {
        Icon(icon, contentDescription = stringResource(label))
    }
}

/** The coach talks about the move on the board, or guides the retry. */
@Composable
private fun CoachCard(state: ReviewUiState.Ready, actions: ReviewActions, compact: Boolean = false) {
    Card(Modifier.fillMaxWidth().testTag("review_coach")) {
        Row(
            Modifier.fillMaxWidth().padding(AppTheme.spacing.s),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoachAvatar()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                // Compact above the board on a phone: the avatar says who is talking.
                if (!compact) Text(coachName(), fontWeight = FontWeight.Bold)
                val retry = state.retry
                val lines = when {
                    retry != null -> retryLines(retry)
                    state.analysisFailed -> listOf(stringResource(Res.string.review_analysis_failed))
                    state.progress != null -> listOf(stringResource(Res.string.review_analysing))
                    else -> moveLines(state.selected)
                }
                lines.forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("review_says"))
                }
                if (retry != null && retry.status == RetryStatus.WRONG && !retry.solutionShown) {
                    TextButton(onClick = actions.onShowSolution, modifier = Modifier.testTag("review_retry_show")) {
                        Text(stringResource(Res.string.review_retry_show))
                    }
                }
            }
            // A close button rather than a text one: the card stays short enough to fit above the board.
            if (state.retry != null) {
                IconButton(onClick = actions.onExitRetry, modifier = Modifier.testTag("review_retry_back")) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.review_retry_back))
                }
            }
        }
    }
}

@Composable
private fun moveLines(selected: SelectedMoveUi?): List<String> {
    if (selected == null) return listOf(stringResource(Res.string.review_start))
    val move = "${selected.number} ${localizedSan(selected.san)}"
    return listOfNotNull(
        selected.classification?.let { stringResource(Res.string.review_move_class, move, it.label()) } ?: move,
        selected.motif?.let { motifText(it) },
        selected.bestSan?.let { stringResource(Res.string.review_best_was, localizedSan(it)) },
    )
}

@Composable
private fun retryLines(retry: RetryUi): List<String> {
    val sideToMove = stringResource(
        if (retry.moment.mover == Side.WHITE) Res.string.review_whites else Res.string.review_blacks,
    )
    val played = "${retry.moment.number} ${localizedSan(retry.moment.san)}"
    return when (retry.status) {
        RetryStatus.TRYING -> listOf(stringResource(Res.string.review_retry_prompt, sideToMove, played))

        RetryStatus.CHECKING -> listOf(stringResource(Res.string.review_retry_checking))

        RetryStatus.SOLVED -> listOf(
            stringResource(Res.string.review_retry_solved, localizedSan(retry.triedSan.orEmpty())),
        )

        RetryStatus.WRONG -> listOfNotNull(
            stringResource(Res.string.review_retry_wrong, localizedSan(retry.triedSan.orEmpty())),
            retry.solutionSan?.let { stringResource(Res.string.review_best_was, localizedSan(it)) },
        )
    }
}

@Composable
private fun KeyMoments(moments: List<KeyMomentUi>, onRetry: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        Text(stringResource(Res.string.review_key_moments), style = MaterialTheme.typography.titleMedium)
        if (moments.isEmpty()) Text(stringResource(Res.string.review_no_key_moments))
        moments.forEach { moment ->
            Card(Modifier.fillMaxWidth().testTag("moment_${moment.index}")) {
                Column(
                    Modifier.padding(AppTheme.spacing.s),
                    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MoveClassBadge(moment.classification)
                        Text(
                            stringResource(
                                Res.string.review_move_class,
                                "${moment.number} ${localizedSan(moment.san)}",
                                moment.classification.label(),
                            ),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    moment.motif?.let { Text(motifText(it), style = MaterialTheme.typography.bodyMedium) }
                    Button(onClick = { onRetry(moment.index) }, modifier = Modifier.testTag("retry_${moment.index}")) {
                        Text(stringResource(Res.string.review_retry))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveList(moves: List<ReviewMoveUi>, onSelect: (Int) -> Unit, enabled: Boolean) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        moves.forEachIndexed { index, move ->
            // The number is part of the item, so a line never ends with a lone "15.".
            Row(
                Modifier
                    .clickable(enabled = enabled) { onSelect(index) }
                    .testTag("move_$index")
                    .padding(horizontal = AppTheme.spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                move.number?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Text(
                    localizedSan(move.san),
                    fontWeight = if (move.isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (move.isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                move.classification?.takeIf { it.isWorthABadge }?.let { MoveClassBadge(it, size = ReviewLayout.BADGE) }
            }
        }
    }
}

/** Good and excellent moves are the norm: only the notable ones get a badge in the list. */
private val MoveClass.isWorthABadge: Boolean get() = this != MoveClass.GOOD && this != MoveClass.EXCELLENT

private object ReviewLayout {
    val NAVIGATION_HEIGHT = 64.dp
    const val BOARD_SHARE = 0.6f
    val BADGE = 14.dp
}

@Preview
@Composable
private fun ReviewScreenPreview() {
    val game = listOf("e4", "e5", "Bc4", "Nc6", "Qh5", "Nf6", "Qxf7#").fold(Game.new()) { g, san -> g.playSan(san) }
    val classes = listOf(
        MoveClass.BEST,
        MoveClass.GOOD,
        MoveClass.EXCELLENT,
        MoveClass.GOOD,
        MoveClass.INACCURACY,
        MoveClass.BLUNDER,
        MoveClass.BEST,
    )
    val wins = listOf(52.0, 48.0, 51.0, 47.0, 50.0, 45.0, 100.0)
    val analysis = GameAnalysis(
        Side.WHITE,
        game.moves.mapIndexed { i, move ->
            MoveVerdict(move, classes[i], game.moves[i], wins[i], if (i == 5) 0.0 else wins[i])
        },
    )
    val model = ReviewModel(
        game = ReviewableGame("k", game, Players(white = "Ana", black = "Hormi", whiteProfile = "ana")),
        opening = Opening("C23", "Bishop's Opening"),
        progress = null,
        analysis = analysis,
        ply = 6,
    )
    AppTheme { ReviewScreen(model.toUiState(), ReviewActions(), onBack = {}) }
}

@Preview
@Composable
private fun ReviewScreenAnalysingPreview() {
    val game = listOf("d4", "d5", "c4").fold(Game.new()) { g, san -> g.playSan(san) }
    val model = ReviewModel(ReviewableGame("k", game, Players(), isCurrent = true), progress = 0.4f, ply = 3)
    AppTheme { ReviewScreen(model.toUiState().copy(result = GameResult.Agreement), ReviewActions(), onBack = {}) }
}
