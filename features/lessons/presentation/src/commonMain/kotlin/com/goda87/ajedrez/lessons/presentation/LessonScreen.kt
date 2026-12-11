package com.goda87.ajedrez.lessons.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chessboard.BoardUiState
import com.goda87.ajedrez.chessboard.ChessBoard
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.EmptyContent
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.lessons.presentation.resources.Res
import com.goda87.ajedrez.lessons.presentation.resources.lessons_all_done
import com.goda87.ajedrez.lessons.presentation.resources.lessons_failed
import com.goda87.ajedrez.lessons.presentation.resources.lessons_finished
import com.goda87.ajedrez.lessons.presentation.resources.lessons_next_lesson
import com.goda87.ajedrez.lessons.presentation.resources.lessons_next_step
import com.goda87.ajedrez.lessons.presentation.resources.lessons_not_found
import com.goda87.ajedrez.lessons.presentation.resources.lessons_restart
import com.goda87.ajedrez.lessons.presentation.resources.lessons_step
import com.goda87.ajedrez.lessons.presentation.resources.lessons_title
import com.goda87.ajedrez.lessons.presentation.resources.lessons_try_again
import com.goda87.ajedrez.lessons.presentation.resources.lessons_well_done
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.PopUpTo
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.lessonScreen(navigator: Navigator) {
    entry<LessonRoute> { route ->
        val viewModel: LessonViewModel = metroViewModel()
        LaunchedEffect(route.lessonId) { viewModel.open(route.lessonId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        LessonScreen(
            state = state,
            actions = LessonActions(
                onMove = viewModel::onMove,
                onNextStep = viewModel::onNextStep,
                onRestart = viewModel::onRestartStep,
                onNextLesson = { id -> navigator.navigate(LessonRoute(id), popUpTo = PopUpTo.Current) },
            ),
            onBack = navigator::goBack,
        )
    }
}

internal data class LessonActions(
    val onMove: (Move) -> Unit = {},
    val onNextStep: () -> Unit = {},
    val onRestart: () -> Unit = {},
    val onNextLesson: (String) -> Unit = {},
)

@Composable
internal fun LessonScreen(
    state: LessonUiState,
    actions: LessonActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = (state as? LessonUiState.Playing)?.let { playing ->
        lessonTexts[playing.lessonId]?.let { stringResource(it.title) }
    } ?: stringResource(Res.string.lessons_title)
    Scaffold(modifier = modifier, topBar = { AppTopBar(title = title, onBack = onBack) }) { padding ->
        val inner = Modifier.fillMaxSize().padding(padding)
        when (state) {
            LessonUiState.Loading -> LoadingContent(inner)
            LessonUiState.NotFound -> EmptyContent(inner, stringResource(Res.string.lessons_not_found))
            is LessonUiState.Playing -> PlayingContent(state, actions, inner)
        }
    }
}

@Composable
private fun PlayingContent(state: LessonUiState.Playing, actions: LessonActions, modifier: Modifier) {
    BoxWithConstraints(modifier.padding(AppTheme.spacing.m)) {
        val spacing = Arrangement.spacedBy(AppTheme.spacing.m)
        // Side by side only if the text keeps a readable width next to a full-height board.
        if (maxWidth - maxHeight >= LessonStyle.PANEL_MIN_WIDTH) {
            val boardSide = maxHeight
            Row(horizontalArrangement = spacing) {
                ChessBoard(state.board, onMove = actions.onMove, modifier = Modifier.width(boardSide))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = spacing) {
                    Explanation(state, actions)
                }
            }
        } else {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacing) {
                Explanation(state, actions)
                ChessBoard(state.board, onMove = actions.onMove, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** The step's text, how it went, and what comes next. */
@Composable
private fun Explanation(state: LessonUiState.Playing, actions: LessonActions) {
    val texts = lessonTexts[state.lessonId]
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        Text(
            stringResource(Res.string.lessons_step, state.step + 1, state.steps),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        texts?.steps?.getOrNull(state.step)?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("lesson_text"),
            )
        }
        feedback(state.status)?.let { (text, error) ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (error) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ),
                modifier = Modifier.fillMaxWidth().testTag("lesson_feedback"),
            ) {
                Text(text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(AppTheme.spacing.m))
            }
        }
        state.stars?.let { StarsRow(it, size = LessonStyle.BIG_STAR) }
        Buttons(state, actions)
    }
}

@Composable
private fun feedback(status: LessonStatus): Pair<String, Boolean>? = when (status) {
    LessonStatus.PLAYING -> null
    LessonStatus.WRONG -> stringResource(Res.string.lessons_try_again) to true
    LessonStatus.FAILED -> stringResource(Res.string.lessons_failed) to true
    LessonStatus.STEP_DONE -> stringResource(Res.string.lessons_well_done) to false
    LessonStatus.FINISHED -> stringResource(Res.string.lessons_finished) to false
}

@Composable
private fun Buttons(state: LessonUiState.Playing, actions: LessonActions) {
    when (state.status) {
        LessonStatus.STEP_DONE -> {
            Button(onClick = actions.onNextStep, modifier = Modifier.testTag("lesson_next_step")) {
                Text(stringResource(Res.string.lessons_next_step))
            }
        }

        LessonStatus.FINISHED -> {
            val next = state.nextLessonId
            if (next != null) {
                Button(onClick = { actions.onNextLesson(next) }, modifier = Modifier.testTag("lesson_next_lesson")) {
                    Text(stringResource(Res.string.lessons_next_lesson))
                }
            } else {
                Text(stringResource(Res.string.lessons_all_done), fontWeight = FontWeight.Bold)
            }
        }

        else -> {
            if (state.canRestart) {
                TextButton(onClick = actions.onRestart, modifier = Modifier.testTag("lesson_restart")) {
                    Text(stringResource(Res.string.lessons_restart))
                }
            }
        }
    }
}

private object LessonStyle {
    val BIG_STAR = 40.dp

    /** Below this, the text and its buttons go above the board instead of beside it. */
    val PANEL_MIN_WIDTH = 240.dp
}

@Preview
@Composable
private fun LessonScreenPreview() {
    AppTheme {
        LessonScreen(
            LessonUiState.Playing(
                lessonId = "rook",
                step = 0,
                steps = 2,
                board = BoardUiState(Position.fromFen("7k/8/3p2p1/8/8/8/6p1/K2R4 w - - 0 1")),
                status = LessonStatus.PLAYING,
            ),
            LessonActions(),
            onBack = {},
        )
    }
}
