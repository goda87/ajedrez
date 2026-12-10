package com.goda87.ajedrez.play.presentation

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.play.domain.BotInfo
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.domain.contentKey
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.bot_owl_check
import com.goda87.ajedrez.play.presentation.resources.bot_owl_name
import com.goda87.ajedrez.play.presentation.resources.bot_owl_won
import com.goda87.ajedrez.play.presentation.resources.play_bot_in_check
import com.goda87.ajedrez.play.presentation.resources.play_bot_thinking
import com.goda87.ajedrez.play.presentation.resources.play_offer_draw
import com.goda87.ajedrez.play.presentation.resources.play_turn_named
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/** Expected texts come from the same resources, so the tests pass in any locale. */
private fun text(resource: StringResource): String = runBlocking { getString(resource) }

@OptIn(ExperimentalTestApi::class)
class PlayScreenUiTest {
    private val foolsMate = listOf("f3", "e5", "g4", "Qh4#").fold(Game.new()) { g, m -> g.playSan(m) }

    @Test
    fun boardMovesReachTheActions() = runComposeUiTest {
        val moves = mutableListOf<Move>()
        setContent { AppTheme { PlayScreen(LocalGame().toUiState(), PlayActions(onMove = { moves += it })) } }
        onNodeWithTag("undo").assertIsNotEnabled()
        onNodeWithTag("square_e2").performClick()
        onNodeWithTag("square_e4").performClick()
        assertEquals(listOf(Move.parseUci("e2e4")), moves)
    }

    @Test
    fun passAndPlayNamesWhoMovesAndShowsTheTopBarActions() = runComposeUiTest {
        val local = LocalGame(Game.new().playSan("e4"), players = Players(white = "Ana", black = "Leo"))
        setContent {
            AppTheme {
                PlayScreen(local.toUiState(), PlayActions(), topBarActions = {
                    Text("switch", Modifier.testTag("action"))
                })
            }
        }
        onNodeWithTag("status").assertTextEquals(runBlocking { getString(Res.string.play_turn_named, "Leo") })
        onNodeWithTag("action").assertExists()
    }

    @Test
    fun finishedGameOffersRematchAndNewGame() = runComposeUiTest {
        var newGames = 0
        var rematches = 0
        setContent {
            AppTheme {
                PlayScreen(
                    LocalGame(foolsMate).toUiState(),
                    PlayActions(onNewGame = { newGames++ }, onRematch = { rematches++ }),
                )
            }
        }
        onNodeWithTag("undo").assertIsEnabled()
        onNodeWithTag("new_game").performClick()
        onNodeWithTag("rematch").performClick()
        assertEquals(1, newGames)
        assertEquals(1, rematches)
    }

    @Test
    fun botThatWonSaysSoAndThePersonCannotMove() = runComposeUiTest {
        val moves = mutableListOf<Move>()
        val local = LocalGame(foolsMate, opponent = Opponent.Bot("owl", Side.BLACK))
        setContent {
            AppTheme { PlayScreen(local.toUiState(listOf(BotInfo("owl", 650))), PlayActions(onMove = { moves += it })) }
        }
        onNodeWithTag("bot_says").assertTextEquals(text(Res.string.bot_owl_won))
        onNodeWithTag("square_a2").performClick()
        onNodeWithTag("square_a3").performClick()
        assertEquals(emptyList(), moves)
    }

    @Test
    fun thinkingBotLocksUndoAndHidesDraw() = runComposeUiTest {
        val local = LocalGame(Game.new().playSan("e4"), opponent = Opponent.Bot("owl", Side.BLACK))
        setContent { AppTheme { PlayScreen(local.toUiState(), PlayActions()) } }
        val name = text(Res.string.bot_owl_name)
        onNodeWithTag("bot_says").assertTextEquals(runBlocking { getString(Res.string.play_bot_thinking, name) })
        onNodeWithTag("undo").assertIsNotEnabled()
        onNodeWithText(text(Res.string.play_offer_draw)).assertDoesNotExist()
    }

    @Test
    fun theBotReactsToChecksInItsOwnVoice() = runComposeUiTest {
        // 1. e4 f5 2. Qh5+: the person (white) gives check, then the bot (black) is to move.
        val checked = listOf("e4", "f5", "Qh5+").fold(Game.new()) { g, m -> g.playSan(m) }
        var local by mutableStateOf(LocalGame(checked, opponent = Opponent.Bot("owl", Side.BLACK)))
        setContent { AppTheme { PlayScreen(local.toUiState(), PlayActions()) } }
        onNodeWithTag("bot_says").assertTextEquals(text(Res.string.play_bot_in_check))

        // Now the bot (black) gives check: 1. f3 e5 2. a3 Qh4+.
        val botChecks = listOf("f3", "e5", "a3", "Qh4+").fold(Game.new()) { g, m -> g.playSan(m) }
        local = LocalGame(botChecks, opponent = Opponent.Bot("owl", Side.BLACK))
        onNodeWithTag("bot_says").assertTextEquals(text(Res.string.bot_owl_check))
    }

    @Test
    fun aFinishedGameCanBeReviewedAndTheGamesAreAlwaysAtHand() = runComposeUiTest {
        var local by mutableStateOf(LocalGame())
        val reviewed = mutableListOf<String>()
        var listed = 0
        setContent {
            AppTheme {
                PlayScreen(
                    local.toUiState(),
                    PlayActions(onReview = { reviewed += it }, onMyGames = { listed++ }),
                )
            }
        }
        onNodeWithTag("review_game").assertDoesNotExist()
        onNodeWithTag("my_games").performClick()
        assertEquals(1, listed)

        val mate = listOf("f3", "e5", "g4", "Qh4#").fold(Game.new()) { g, m -> g.playSan(m) }
        local = LocalGame(mate)
        onNodeWithTag("review_game").performClick()
        assertEquals(listOf(mate.contentKey), reviewed)
    }
}
