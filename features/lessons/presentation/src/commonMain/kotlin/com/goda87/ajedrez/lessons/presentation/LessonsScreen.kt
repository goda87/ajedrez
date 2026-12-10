package com.goda87.ajedrez.lessons.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.LinkCard
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.lessons.domain.LessonCatalog
import com.goda87.ajedrez.lessons.domain.LessonProgress
import com.goda87.ajedrez.lessons.domain.ObserveLessonProgressUseCase
import com.goda87.ajedrez.lessons.domain.Stars
import com.goda87.ajedrez.lessons.presentation.resources.Res
import com.goda87.ajedrez.lessons.presentation.resources.lessons_intro
import com.goda87.ajedrez.lessons.presentation.resources.lessons_medals
import com.goda87.ajedrez.lessons.presentation.resources.lessons_practice_streak
import com.goda87.ajedrez.lessons.presentation.resources.lessons_stars
import com.goda87.ajedrez.lessons.presentation.resources.lessons_title
import com.goda87.ajedrez.medals.domain.ObservePracticeUseCase
import com.goda87.ajedrez.medals.domain.PracticeClock
import com.goda87.ajedrez.medals.domain.PracticeStreak
import com.goda87.ajedrez.navigation.MedalsLink
import com.goda87.ajedrez.navigation.Navigator
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.lessonsScreen(navigator: Navigator, medalsLink: MedalsLink) {
    entry<LessonsRoute> {
        val viewModel: LessonsViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        LessonsScreen(
            state.lessons,
            onOpen = { navigator.navigate(LessonRoute(it)) },
            practiceStreak = state.practiceStreak,
            onMedals = { navigator.navigate(medalsLink.route()) },
        )
    }
}

/** A lesson in the list, with the stars won (0 = not finished yet). */
internal data class LessonItemUi(val id: String, val stars: Int)

internal data class LessonsUiState(val lessons: List<LessonItemUi>, val practiceStreak: Int)

internal fun LessonProgress.items(): List<LessonItemUi> =
    LessonCatalog.lessons.map { LessonItemUi(it.id, stars[it.id] ?: 0) }

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class LessonsViewModel(
    observeProgress: ObserveLessonProgressUseCase,
    observePractice: ObservePracticeUseCase,
    private val clock: PracticeClock,
) : ViewModel() {
    private val progress = observeProgress()
    private val practice = observePractice()

    val state: StateFlow<LessonsUiState> = combine(progress, practice, ::toUiState)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            toUiState(progress.value, practice.value),
        )

    private fun toUiState(progress: LessonProgress, days: List<LocalDate>) =
        LessonsUiState(progress.items(), PracticeStreak.current(days, clock.today()))

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

@Composable
internal fun LessonsScreen(
    lessons: List<LessonItemUi>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    practiceStreak: Int = 0,
    onMedals: () -> Unit = {},
) {
    Scaffold(modifier = modifier, topBar = { AppTopBar(title = stringResource(Res.string.lessons_title)) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(AppTheme.spacing.m),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        ) {
            item {
                Text(stringResource(Res.string.lessons_intro), modifier = Modifier.padding(bottom = AppTheme.spacing.s))
            }
            item {
                LinkCard(
                    title = stringResource(Res.string.lessons_medals),
                    subtitle = stringResource(Res.string.lessons_practice_streak, practiceStreak),
                    onClick = onMedals,
                    modifier = Modifier.testTag("lessons_medals"),
                )
            }
            items(lessons, key = { it.id }) { lesson ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(lesson.id) }.testTag("lesson_${lesson.id}")) {
                    Row(
                        Modifier.fillMaxWidth().padding(AppTheme.spacing.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            lessonTexts[lesson.id]?.let { stringResource(it.title) } ?: lesson.id,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        StarsRow(lesson.stars)
                    }
                }
            }
        }
    }
}

/** [won] gold stars out of three, the rest grey; read out as "2 de 3 estrellas". */
@Composable
internal fun StarsRow(won: Int, size: Dp = 24.dp) {
    val description = stringResource(Res.string.lessons_stars, won)
    Row(Modifier.semantics { contentDescription = description }) {
        repeat(Stars.MAX) { index ->
            Icon(
                Icons.Filled.Star,
                contentDescription = null,
                tint = if (index < won) Color(StarColors.WON) else Color(StarColors.EMPTY),
                modifier = Modifier.size(size),
            )
        }
    }
}

private object StarColors {
    const val WON = 0xFFFFB300
    const val EMPTY = 0x33888888
}

@Preview
@Composable
private fun LessonsScreenPreview() {
    AppTheme { LessonsScreen(LessonProgress(mapOf("rook" to 3, "bishop" to 1)).items(), onOpen = {}) }
}
