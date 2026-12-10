package com.goda87.ajedrez.play.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.coach.Motifs
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.MoveContext
import com.goda87.ajedrez.coachui.resources.Res as CoachRes
import com.goda87.ajedrez.coachui.resources.coach_motif_hanging
import com.goda87.ajedrez.coachui.resources.coach_their_knight
import com.goda87.ajedrez.coachui.resources.coach_your_queen
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.CoachWarnings
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.coach_sure
import com.goda87.ajedrez.play.presentation.resources.coach_warning_blunder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString

@OptIn(ExperimentalTestApi::class)
class CoachUiTest {
    @Test
    fun aWarningExplainsTheMotifAndOffersUndoOrKeep() = runComposeUiTest {
        val game = listOf("e4", "e5", "Qh5", "Nc6", "Qxe5+").fold(Game.new()) { g, m -> g.playSan(m) }
        val local = LocalGame(game, opponent = Opponent.Bot("owl", Side.BLACK))
        val hanging = Motifs.detect(MoveContext(game.positions[4], game.moves[4])).first { !it.isGood }
        val coach = CoachState(message = CoachMessage.Warning(MoveClass.BLUNDER, hanging), messageGame = game)
        var undone = 0
        var kept = 0
        setContent {
            AppTheme {
                PlayScreen(
                    local.toUiState().withCoach(local, mapOf(Side.WHITE to CoachSettings.forChild), coach),
                    PlayActions(coach = CoachActions(onUndo = { undone++ }, onKeep = { kept++ })),
                )
            }
        }
        val texts = onAllNodesWithTag("coach_says", useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].joinToString() }
        val expected = runBlocking {
            val sentence = getString(
                CoachRes.string.coach_motif_hanging,
                getString(CoachRes.string.coach_their_knight),
                getString(CoachRes.string.coach_your_queen),
                "e5",
            )
            listOf(
                getString(Res.string.coach_warning_blunder),
                sentence.replaceFirstChar {
                    it.uppercase()
                },
                getString(Res.string.coach_sure),
            )
        }
        assertEquals(expected, texts)
        onNodeWithTag("coach_hint").assertDoesNotExist()
        onNodeWithTag("coach_undo").performClick()
        onNodeWithTag("coach_keep").performClick()
        assertEquals(1 to 1, undone to kept)
    }

    @Test
    fun theSettingsScreenChangesThePlayersCoach() = runComposeUiTest {
        var settings by mutableStateOf(CoachSettings.forChild)
        setContent {
            AppTheme {
                CoachSettingsScreen(settings, onChange = { change ->
                    settings = change(settings)
                }, onBack = {})
            }
        }
        onNodeWithTag("coach_enabled").assertIsOn()
        onNodeWithTag("coach_warnings_always").performClick()
        onNodeWithTag("coach_threats").assertIsOff().performClick()
        assertEquals(CoachSettings(enabled = true, warnings = CoachWarnings.ALWAYS, showThreats = true), settings)

        onNodeWithTag("coach_enabled").performClick()
        onNodeWithTag("coach_threats").assertDoesNotExist()
        assertEquals(false, settings.enabled)
    }
}
