package com.goda87.ajedrez.medals.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.lessons.domain.LessonCatalog
import com.goda87.ajedrez.lessons.domain.LessonProgress
import com.goda87.ajedrez.lessons.domain.ObserveLessonProgressUseCase
import com.goda87.ajedrez.lessons.domain.Stars
import com.goda87.ajedrez.medals.domain.Medal
import com.goda87.ajedrez.medals.domain.MedalFacts
import com.goda87.ajedrez.medals.domain.ObservePracticeStreakUseCase
import com.goda87.ajedrez.medals.domain.ObservePracticeUseCase
import com.goda87.ajedrez.medals.domain.PracticeStreak
import com.goda87.ajedrez.medals.presentation.resources.Res
import com.goda87.ajedrez.medals.presentation.resources.medals_count
import com.goda87.ajedrez.medals.presentation.resources.medals_rest_days
import com.goda87.ajedrez.medals.presentation.resources.medals_streak
import com.goda87.ajedrez.medals.presentation.resources.medals_streak_best
import com.goda87.ajedrez.medals.presentation.resources.medals_title
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.puzzles.domain.ObservePuzzleProgressUseCase
import com.goda87.ajedrez.puzzles.domain.PuzzleProgress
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

internal fun EntryProviderScope<NavKey>.medalsScreen(navigator: Navigator) {
    entry<MedalsRoute> {
        val viewModel: MedalsViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        MedalsScreen(state, onBack = navigator::goBack)
    }
}

internal data class MedalsUiState(val streak: Int, val bestStreak: Int, val earned: Set<Medal>)

/** The facts medals are decided on, from the player's puzzles, lessons and practice days. */
internal fun medalFacts(puzzles: PuzzleProgress, lessons: LessonProgress, days: List<LocalDate>): MedalFacts {
    // Only lessons the app has now: stars of a lesson that was renamed or removed do not count.
    val stars = LessonCatalog.lessons.mapNotNull { lessons.stars[it.id] }
    return MedalFacts(
        lessonsFinished = stars.size,
        lessonsTotal = LessonCatalog.lessons.size,
        perfectLessons = stars.count { it == Stars.MAX },
        puzzlesSolved = puzzles.solved,
        bestPuzzleStreak = puzzles.bestStreak,
        puzzleRating = puzzles.peakRating.roundToInt(),
        bestPracticeStreak = PracticeStreak.best(days),
    )
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class MedalsViewModel(
    observePuzzles: ObservePuzzleProgressUseCase,
    observeLessons: ObserveLessonProgressUseCase,
    observePractice: ObservePracticeUseCase,
    observeStreak: ObservePracticeStreakUseCase,
) : ViewModel() {
    private val puzzles = observePuzzles()
    private val lessons = observeLessons()
    private val practice = observePractice()

    val state: StateFlow<MedalsUiState> = combine(puzzles, lessons, practice, observeStreak(), ::toUiState)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            toUiState(puzzles.value, lessons.value, practice.value, observeStreak.now()),
        )

    private fun toUiState(puzzles: PuzzleProgress, lessons: LessonProgress, days: List<LocalDate>, streak: Int) =
        MedalsUiState(
            streak = streak,
            bestStreak = PracticeStreak.best(days),
            earned = Medal.earnedWith(medalFacts(puzzles, lessons, days)),
        )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

@Composable
internal fun MedalsScreen(state: MedalsUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.medals_title), onBack = onBack) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(AppTheme.spacing.m),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                    Text(
                        stringResource(Res.string.medals_streak, state.streak),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.testTag("medals_streak"),
                    )
                    Text(stringResource(Res.string.medals_streak_best, state.bestStreak))
                    Text(
                        stringResource(Res.string.medals_rest_days),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(Res.string.medals_count, state.earned.size, Medal.entries.size),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = AppTheme.spacing.s),
                    )
                }
            }
            items(Medal.entries, key = { it.name }) { medal -> MedalCard(medal, earned = medal in state.earned) }
        }
    }
}

@Composable
private fun MedalCard(medal: Medal, earned: Boolean) {
    val (title, how) = medal.texts
    Card(Modifier.fillMaxWidth().testTag("medal_${medal.name}")) {
        Row(
            Modifier.fillMaxWidth().padding(AppTheme.spacing.m),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(MedalStyle.SIZE.dp)
                    .background(if (earned) Color(MedalStyle.GOLD) else Color(MedalStyle.LOCKED), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Star, contentDescription = null, tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), fontWeight = FontWeight.Bold)
                Text(
                    stringResource(how),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private object MedalStyle {
    const val SIZE = 44
    const val GOLD = 0xFFFFB300
    const val LOCKED = 0x55888888
}

@Preview
@Composable
private fun MedalsScreenPreview() {
    AppTheme {
        MedalsScreen(MedalsUiState(4, 9, setOf(Medal.FIRST_LESSON, Medal.PUZZLES_10, Medal.DAYS_3)), onBack = {})
    }
}
