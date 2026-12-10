package com.goda87.ajedrez.play.presentation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.play.domain.BotProgress
import com.goda87.ajedrez.play.domain.BotRecord
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.play_bot_beaten
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getPluralString

@OptIn(ExperimentalTestApi::class)
class NewGameScreenUiTest {
    private val state = NewGameUiState(
        bots = listOf("ant" to 150, "owl" to 650, "robot" to 3000).map { (id, elo) -> botUi(id, elo) },
        humanSide = Side.WHITE,
        lastBotId = null,
        playerNames = listOf("Ana", "Leo"),
        players = Players(white = "Ana", black = "Leo"),
    )

    @Test
    fun oneTapStartsAGame() = runComposeUiTest {
        val chosen = mutableListOf<String>()
        var passAndPlay = 0
        var side: Side? = Side.WHITE
        val picked = mutableListOf<Pair<Side, String?>>()
        setContent {
            AppTheme {
                NewGameScreen(
                    state,
                    NewGameActions(
                        onPassAndPlay = { passAndPlay++ },
                        onBotChosen = { id, _ -> chosen += id },
                        onPlayerChange = { s, name -> picked += s to name },
                        onSideChange = { side = it },
                    ),
                )
            }
        }
        onNodeWithTag("black_guest").performClick()
        onNodeWithTag("pass_and_play").performClick()
        onNodeWithTag("start_pass_and_play").performClick()
        onNodeWithTag("side_RANDOM").performClick()
        onNodeWithTag("bot_owl").performClick()
        assertEquals(2, passAndPlay)
        assertEquals(null, side)
        assertEquals(listOf("owl"), chosen)
        assertEquals(listOf<Pair<Side, String?>>(Side.BLACK to null), picked)
    }

    @Test
    fun beatenBotsHaveAStarAndTheNextOneIsMarked() = runComposeUiTest {
        val progress = BotProgress(mapOf("ant" to BotRecord(wins = 3), "owl" to BotRecord(losses = 1)), "owl")
        setContent { AppTheme { NewGameScreen(state.copy(progress = progress), NewGameActions()) } }
        // A clickable card merges its children into one node: look inside it.
        onNodeWithTag("bot_beaten_ant", useUnmergedTree = true).assertExists()
        onNodeWithText(
            runBlocking {
                getPluralString(Res.plurals.play_bot_beaten, 3, 3)
            },
            useUnmergedTree = true,
        ).assertExists()
        onNodeWithTag("bot_next_owl", useUnmergedTree = true).assertExists()
        onNodeWithTag("bot_beaten_owl", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("bot_next_robot", useUnmergedTree = true).assertDoesNotExist()
    }
}
