package com.goda87.ajedrez.puzzles.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.LinkCard
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.medals.domain.ObservePracticeUseCase
import com.goda87.ajedrez.medals.domain.PracticeClock
import com.goda87.ajedrez.medals.domain.PracticeStreak
import com.goda87.ajedrez.navigation.MedalsLink
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.puzzles.domain.ObservePuzzleProgressUseCase
import com.goda87.ajedrez.puzzles.domain.PuzzleMode
import com.goda87.ajedrez.puzzles.domain.PuzzleProgress
import com.goda87.ajedrez.puzzles.domain.PuzzleTheme
import com.goda87.ajedrez.puzzles.domain.Today
import com.goda87.ajedrez.puzzles.presentation.resources.Res
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_by_theme
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_daily
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_daily_done
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_daily_todo
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_level
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_medals
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_practice_streak
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_rated
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_rated_detail
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_solved_count
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_streak
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_streak_detail
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_title
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.puzzlesHomeScreen(navigator: Navigator, medalsLink: MedalsLink) {
    entry<PuzzlesRoute> {
        val viewModel: PuzzlesHomeViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        PuzzlesHomeScreen(
            state,
            onOpen = { navigator.navigate(PuzzleRoute.of(it)) },
            onMedals = { navigator.navigate(medalsLink.route()) },
        )
    }
}

/** Always there: the progress is in memory from the start. */
internal data class PuzzlesHomeUiState(
    val rating: Int,
    val solved: Int,
    val bestStreak: Int,
    val dailyDone: Boolean,
    /** Days in a row with practice (puzzles or lessons), rest days allowed. */
    val practiceStreak: Int = 0,
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class PuzzlesHomeViewModel(
    observeProgress: ObservePuzzleProgressUseCase,
    observePractice: ObservePracticeUseCase,
    private val today: Today,
    private val practiceClock: PracticeClock,
) : ViewModel() {
    private val progress = observeProgress()
    private val practice = observePractice()

    val state: StateFlow<PuzzlesHomeUiState> = combine(progress, practice, ::toUiState)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            toUiState(progress.value, practice.value),
        )

    private fun toUiState(progress: PuzzleProgress, days: List<LocalDate>) = PuzzlesHomeUiState(
        rating = progress.rating.rating.roundToInt(),
        solved = progress.solved,
        bestStreak = progress.bestStreak,
        dailyDone = progress.daily?.let { it.solved && it.date == today.date() } == true,
        practiceStreak = PracticeStreak.current(days, practiceClock.today()),
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PuzzlesHomeScreen(
    state: PuzzlesHomeUiState,
    onOpen: (PuzzleMode) -> Unit,
    modifier: Modifier = Modifier,
    onMedals: () -> Unit = {},
) {
    Scaffold(modifier = modifier, topBar = { AppTopBar(title = stringResource(Res.string.puzzles_title)) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(AppTheme.spacing.m),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = HomeLayout.MAX_WIDTH.dp),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
            ) {
                Text(
                    stringResource(Res.string.puzzles_level, state.rating),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.testTag("puzzles_level"),
                )
                Text(
                    stringResource(Res.string.puzzles_solved_count, state.solved),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinkCard(
                    title = stringResource(Res.string.puzzles_medals),
                    subtitle = stringResource(Res.string.puzzles_practice_streak, state.practiceStreak),
                    onClick = onMedals,
                    modifier = Modifier.testTag("puzzles_medals"),
                )
                ModeCard(
                    title = stringResource(Res.string.puzzles_daily),
                    detail = stringResource(
                        if (state.dailyDone) Res.string.puzzles_daily_done else Res.string.puzzles_daily_todo,
                    ),
                    tag = "puzzles_daily",
                    highlighted = !state.dailyDone,
                ) { onOpen(PuzzleMode.Daily) }
                ModeCard(
                    stringResource(Res.string.puzzles_rated),
                    stringResource(Res.string.puzzles_rated_detail),
                    "puzzles_rated",
                ) {
                    onOpen(PuzzleMode.Rated)
                }
                ModeCard(
                    stringResource(Res.string.puzzles_streak),
                    stringResource(Res.string.puzzles_streak_detail, state.bestStreak),
                    "puzzles_streak",
                ) { onOpen(PuzzleMode.Streak) }
                Text(stringResource(Res.string.puzzles_by_theme), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
                    PuzzleTheme.entries.forEach { theme ->
                        AssistChip(
                            onClick = { onOpen(PuzzleMode.Theme(theme)) },
                            label = { Text(theme.label()) },
                            modifier = Modifier.testTag("puzzles_theme_${theme.key}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeCard(title: String, detail: String, tag: String, highlighted: Boolean = false, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag),
        colors = if (highlighted) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(AppTheme.spacing.m), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private object HomeLayout {
    const val MAX_WIDTH = 600
}

@Preview
@Composable
private fun PuzzlesHomeScreenPreview() {
    AppTheme {
        PuzzlesHomeScreen(PuzzlesHomeUiState(rating = 742, solved = 31, bestStreak = 9, dailyDone = false), onOpen = {})
    }
}
