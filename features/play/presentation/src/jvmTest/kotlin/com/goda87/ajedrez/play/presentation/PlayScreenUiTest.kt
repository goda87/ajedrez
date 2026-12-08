package com.goda87.ajedrez.play.presentation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.play.domain.LocalGame
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PlayScreenUiTest {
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
    fun finishedGameOffersANewGameDirectly() = runComposeUiTest {
        var newGames = 0
        val mated = listOf("f3", "e5", "g4", "Qh4#").fold(Game.new()) { g, m -> g.playSan(m) }
        setContent { AppTheme { PlayScreen(LocalGame(mated).toUiState(), PlayActions(onNewGame = { newGames++ })) } }
        onNodeWithTag("undo").assertIsEnabled()
        onNodeWithTag("new_game").performClick()
        assertEquals(1, newGames)
    }
}
