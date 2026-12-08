package com.goda87.ajedrez.play.presentation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.designsystem.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class NewGameScreenUiTest {
    private val state = NewGameUiState(
        bots = listOf("ant" to 150, "owl" to 650, "robot" to 3000).map { (id, elo) -> botUi(id, elo) },
        humanSide = Side.WHITE,
        lastBotId = null,
    )

    @Test
    fun oneTapStartsAGame() = runComposeUiTest {
        val chosen = mutableListOf<String>()
        var passAndPlay = 0
        var side: Side? = Side.WHITE
        setContent {
            AppTheme {
                NewGameScreen(
                    state,
                    NewGameActions(
                        onPassAndPlay = { passAndPlay++ },
                        onBotChosen = { chosen += it },
                        onSideChange = { side = it },
                    ),
                )
            }
        }
        onNodeWithTag("pass_and_play").performClick()
        onNodeWithTag("side_RANDOM").performClick()
        onNodeWithTag("bot_owl").performClick()
        assertEquals(1, passAndPlay)
        assertEquals(null, side)
        assertEquals(listOf("owl"), chosen)
    }
}
