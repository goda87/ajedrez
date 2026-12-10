package com.goda87.ajedrez.review.presentation

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.LocalizedSan
import com.goda87.ajedrez.coach.GameAnalysis
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.MoveVerdict
import com.goda87.ajedrez.coachui.resources.Res as CoachRes
import com.goda87.ajedrez.coachui.resources.coach_class_blunder
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.review.domain.Opening
import com.goda87.ajedrez.review.presentation.resources.Res
import com.goda87.ajedrez.review.presentation.resources.review_best_was
import com.goda87.ajedrez.review.presentation.resources.review_move_class
import com.goda87.ajedrez.review.presentation.resources.review_opening
import com.goda87.ajedrez.review.presentation.resources.review_retry_show
import com.goda87.ajedrez.review.presentation.resources.review_retry_wrong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString

@OptIn(ExperimentalTestApi::class)
class ReviewScreenUiTest {
    /** 1. e4 e5 2. Qh5 Nc6 3. Qxe5+?? Nxe5. */
    private val game = listOf("e4", "e5", "Qh5", "Nc6", "Qxe5+", "Nxe5").fold(Game.new()) { g, m -> g.playSan(m) }
    private val nc3 = game.positions[4].parseSan("Nc3")
    private val analysis = GameAnalysis(
        Side.WHITE,
        game.moves.mapIndexed { i, move ->
            if (i == 4) {
                MoveVerdict(move, MoveClass.BLUNDER, nc3, 55.0, 5.0)
            } else {
                MoveVerdict(move, MoveClass.BEST, move, 50.0, 50.0)
            }
        },
    )
    private val model = ReviewModel(
        game = ReviewableGame("k", game, Players(white = "Ana", black = "Hormi", whiteProfile = "ana")),
        opening = Opening("C20", "King's Pawn Game"),
        progress = null,
        analysis = analysis,
        ply = 5,
    )

    private fun androidx.compose.ui.test.ComposeUiTest.onAllNodesWithTagTexts(tag: String) =
        onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].joinToString() }

    @Test
    fun explainsTheBlunderAndOffersToRetryIt() = runComposeUiTest {
        var retried: Int? = null
        setContent {
            AppTheme { ReviewScreen(model.toUiState(), ReviewActions(onRetry = { retried = it }), onBack = {}) }
        }
        val expected = runBlocking {
            listOf(
                getString(
                    Res.string.review_move_class,
                    "3. ${LocalizedSan.of("Qxe5+")}",
                    getString(CoachRes.string.coach_class_blunder),
                ),
                getString(Res.string.review_best_was, LocalizedSan.of("Nc3")),
            )
        }
        val said = onAllNodesWithTagTexts("review_says")
        assertEquals(expected.first(), said.first())
        assertEquals(expected.last(), said.last())
        onNodeWithText(runBlocking { getString(Res.string.review_opening, "King's Pawn Game") }).assertExists()
        onNodeWithTag("review_accuracy_white").assertExists()
        onNodeWithTag("eval_graph").assertExists()
        onNodeWithTag("retry_4").performScrollTo().performClick()
        assertEquals(4, retried)
    }

    @Test
    fun aWrongRetryOffersTheSolutionAndFreezesTheMoveList() = runComposeUiTest {
        val state = model.copy(retry = Retry(4, RetryStatus.WRONG, tried = game.moves[4]), ply = 4).toUiState()
        var shown = 0
        var selected = 0
        setContent {
            AppTheme {
                ReviewScreen(
                    state,
                    ReviewActions(onShowSolution = {
                        shown++
                    }, onSelectPly = { selected++ }),
                    onBack = {},
                )
            }
        }
        assertEquals(
            listOf(
                runBlocking {
                    getString(Res.string.review_retry_wrong, LocalizedSan.of("Qxe5+"))
                },
            ),
            onAllNodesWithTagTexts("review_says"),
        )
        onNodeWithText(runBlocking { getString(Res.string.review_retry_show) }).performClick()
        assertEquals(1, shown)
        onNodeWithTag("review_next").assertIsNotEnabled()
        onNodeWithTag("move_0").performScrollTo().performClick()
        assertEquals(0, selected)
    }

    @Test
    fun theGamesListOpensAGame() = runComposeUiTest {
        var opened: String? = null
        setContent {
            AppTheme {
                GamesScreen(
                    GamesUiState.Content(
                        listOf(GameItemUi("abc", "Ana", null, GameResult.Checkmate(Side.WHITE), 9, isLast = true)),
                    ),
                    onOpen = { opened = it },
                    onRetry = {},
                    onBack = {},
                )
            }
        }
        onNodeWithTag("game_abc").performClick()
        assertEquals("abc", opened)
    }
}
