package com.goda87.ajedrez.play.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.coach.Motif
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coachui.CoachAvatar
import com.goda87.ajedrez.coachui.coachName
import com.goda87.ajedrez.coachui.motifText
import com.goda87.ajedrez.coachui.yourPiece
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.coach_game_over
import com.goda87.ajedrez.play.presentation.resources.coach_hint
import com.goda87.ajedrez.play.presentation.resources.coach_hint_arrow
import com.goda87.ajedrez.play.presentation.resources.coach_hint_piece
import com.goda87.ajedrez.play.presentation.resources.coach_hint_square
import com.goda87.ajedrez.play.presentation.resources.coach_keep
import com.goda87.ajedrez.play.presentation.resources.coach_praise_best
import com.goda87.ajedrez.play.presentation.resources.coach_praise_brilliant
import com.goda87.ajedrez.play.presentation.resources.coach_praise_good
import com.goda87.ajedrez.play.presentation.resources.coach_ready
import com.goda87.ajedrez.play.presentation.resources.coach_reviewing
import com.goda87.ajedrez.play.presentation.resources.coach_sure
import com.goda87.ajedrez.play.presentation.resources.coach_undo
import com.goda87.ajedrez.play.presentation.resources.coach_warning_blunder
import com.goda87.ajedrez.play.presentation.resources.coach_warning_generic
import com.goda87.ajedrez.play.presentation.resources.coach_warning_missed_win
import com.goda87.ajedrez.play.presentation.resources.coach_warning_mistake
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The coach next to a game against a bot (plan 3.3). `null` in [PlayUiState] when it is off. */
internal data class CoachUi(
    val message: CoachMessage = CoachMessage.Ready,
    /** The person may ask for a (further) hint now. */
    val canAskHint: Boolean = false,
    /** Reviewing the person's last move: the bot waits for it. */
    val isReviewing: Boolean = false,
)

internal sealed interface CoachMessage {
    data object Ready : CoachMessage

    /** The game is over: time to look back at it. */
    data object GameOver : CoachMessage

    /** "¿Seguro?": the bot waits until the person takes the move back or keeps it. */
    data class Warning(val classification: MoveClass, val motif: Motif?) : CoachMessage

    data class Praise(val classification: MoveClass, val motif: Motif?) : CoachMessage

    /** [level] 1: which piece; 2: where to; 3: an arrow. */
    data class Hint(val level: Int, val move: Move, val piece: PieceType) : CoachMessage
}

internal data class CoachActions(
    val onHint: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onKeep: () -> Unit = {},
)

/** The coach's avatar and speech bubble. Never covers the board: it sits below it. */
@Composable
internal fun CoachPanel(coach: CoachUi, actions: CoachActions, modifier: Modifier = Modifier) {
    val warning = coach.message is CoachMessage.Warning
    Card(
        modifier = modifier.fillMaxWidth().testTag("coach"),
        colors = if (warning) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(AppTheme.spacing.s),
        ) {
            CoachAvatar()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                Text(coachName(), fontWeight = FontWeight.Bold)
                coachLines(coach).forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("coach_says"))
                }
                CoachButtons(coach, actions)
            }
        }
    }
}

@Composable
private fun CoachButtons(coach: CoachUi, actions: CoachActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        if (coach.message is CoachMessage.Warning) {
            Button(onClick = actions.onUndo, modifier = Modifier.testTag("coach_undo")) {
                Text(stringResource(Res.string.coach_undo))
            }
            OutlinedButton(onClick = actions.onKeep, modifier = Modifier.testTag("coach_keep")) {
                Text(stringResource(Res.string.coach_keep))
            }
        } else if (coach.canAskHint) {
            OutlinedButton(onClick = actions.onHint, modifier = Modifier.testTag("coach_hint")) {
                Text(stringResource(Res.string.coach_hint))
            }
        }
    }
}

@Composable
private fun coachLines(coach: CoachUi): List<String> {
    if (coach.isReviewing) return listOf(stringResource(Res.string.coach_reviewing))
    return coachMessageLines(coach.message)
}

@Composable
private fun coachMessageLines(message: CoachMessage): List<String> = when (message) {
    CoachMessage.Ready -> listOf(stringResource(Res.string.coach_ready))

    CoachMessage.GameOver -> listOf(stringResource(Res.string.coach_game_over))

    is CoachMessage.Warning -> listOfNotNull(
        stringResource(message.classification.warningTitle),
        message.motif?.let { motifText(it) } ?: stringResource(Res.string.coach_warning_generic),
        stringResource(Res.string.coach_sure),
    )

    is CoachMessage.Praise -> listOfNotNull(
        stringResource(message.classification.praiseTitle),
        message.motif?.let { motifText(it) },
    )

    is CoachMessage.Hint -> listOf(
        when (message.level) {
            1 -> stringResource(Res.string.coach_hint_piece, yourPiece(message.piece))
            2 -> stringResource(Res.string.coach_hint_square, yourPiece(message.piece))
            else -> stringResource(Res.string.coach_hint_arrow)
        },
    )
}

private val MoveClass.warningTitle: StringResource
    get() = when (this) {
        MoveClass.MISSED_WIN -> Res.string.coach_warning_missed_win
        MoveClass.BLUNDER -> Res.string.coach_warning_blunder
        else -> Res.string.coach_warning_mistake
    }

private val MoveClass.praiseTitle: StringResource
    get() = when (this) {
        MoveClass.BRILLIANT -> Res.string.coach_praise_brilliant
        MoveClass.BEST -> Res.string.coach_praise_best
        else -> Res.string.coach_praise_good
    }
