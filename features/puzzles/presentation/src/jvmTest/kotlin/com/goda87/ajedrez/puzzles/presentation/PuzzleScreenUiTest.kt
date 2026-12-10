package com.goda87.ajedrez.puzzles.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.puzzles.domain.PuzzleAttempt
import com.goda87.ajedrez.puzzles.domain.PuzzleBook
import com.goda87.ajedrez.puzzles.domain.PuzzleMode
import com.goda87.ajedrez.puzzles.domain.PuzzleTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PuzzleScreenUiTest {
    private val fork = PuzzleBook.parse(Puzzles.FORK).puzzles.single()

    @Test
    fun theHomeOpensEachMode() = runComposeUiTest {
        val opened = mutableListOf<PuzzleMode>()
        setContent {
            AppTheme { PuzzlesHomeScreen(PuzzlesHomeUiState(640, 3, 2, dailyDone = false), onOpen = { opened += it }) }
        }
        onNodeWithTag("puzzles_daily").performClick()
        onNodeWithTag("puzzles_rated").performClick()
        onNodeWithTag("puzzles_streak").performClick()
        onNodeWithTag("puzzles_theme_fork").performScrollTo().performClick()
        assertEquals(
            listOf(PuzzleMode.Daily, PuzzleMode.Rated, PuzzleMode.Streak, PuzzleMode.Theme(PuzzleTheme.FORK)),
            opened,
        )
    }

    @Test
    fun whileSolvingThereIsAHintAndOnceSolvedTheNextPuzzle() = runComposeUiTest {
        var state by mutableStateOf<PuzzleUiState>(
            PuzzleModel(
                PuzzleMode.Rated,
                PuzzleAttempt(fork),
                1,
                PuzzleStatus.YOUR_TURN,
                ratingBefore = 600,
            ).toUiState(),
        )
        var hints = 0
        var next = 0
        setContent {
            AppTheme { PuzzleScreen(state, PuzzleActions(onHint = { hints++ }, onNext = { next++ }), onBack = {}) }
        }
        onNodeWithTag("puzzle_hint").performClick()
        onNodeWithTag("puzzle_next").assertDoesNotExist()
        state = PuzzleModel(
            PuzzleMode.Rated,
            PuzzleAttempt(fork, ply = 4),
            4,
            PuzzleStatus.SOLVED,
            ratingBefore = 600,
            ratingAfter = 640,
        ).toUiState()
        onNodeWithTag("puzzle_rating").assertExists()
        onNodeWithTag("puzzle_next").performScrollTo().performClick()
        assertEquals(1 to 1, hints to next)
    }
}
