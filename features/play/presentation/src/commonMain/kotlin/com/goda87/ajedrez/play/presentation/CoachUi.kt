package com.goda87.ajedrez.play.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.coach.Motif
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.coach_hint
import com.goda87.ajedrez.play.presentation.resources.coach_hint_arrow
import com.goda87.ajedrez.play.presentation.resources.coach_hint_piece
import com.goda87.ajedrez.play.presentation.resources.coach_hint_square
import com.goda87.ajedrez.play.presentation.resources.coach_keep
import com.goda87.ajedrez.play.presentation.resources.coach_motif_allowed_mate
import com.goda87.ajedrez.play.presentation.resources.coach_motif_bad_trade
import com.goda87.ajedrez.play.presentation.resources.coach_motif_castled
import com.goda87.ajedrez.play.presentation.resources.coach_motif_centre
import com.goda87.ajedrez.play.presentation.resources.coach_motif_developed
import com.goda87.ajedrez.play.presentation.resources.coach_motif_discovered
import com.goda87.ajedrez.play.presentation.resources.coach_motif_early_queen
import com.goda87.ajedrez.play.presentation.resources.coach_motif_fork
import com.goda87.ajedrez.play.presentation.resources.coach_motif_hanging
import com.goda87.ajedrez.play.presentation.resources.coach_motif_lost_castling
import com.goda87.ajedrez.play.presentation.resources.coach_motif_missed_capture
import com.goda87.ajedrez.play.presentation.resources.coach_motif_missed_mate
import com.goda87.ajedrez.play.presentation.resources.coach_motif_pin
import com.goda87.ajedrez.play.presentation.resources.coach_motif_same_piece
import com.goda87.ajedrez.play.presentation.resources.coach_motif_skewer
import com.goda87.ajedrez.play.presentation.resources.coach_name
import com.goda87.ajedrez.play.presentation.resources.coach_praise_best
import com.goda87.ajedrez.play.presentation.resources.coach_praise_brilliant
import com.goda87.ajedrez.play.presentation.resources.coach_praise_good
import com.goda87.ajedrez.play.presentation.resources.coach_ready
import com.goda87.ajedrez.play.presentation.resources.coach_reviewing
import com.goda87.ajedrez.play.presentation.resources.coach_sure
import com.goda87.ajedrez.play.presentation.resources.coach_their_bishop
import com.goda87.ajedrez.play.presentation.resources.coach_their_king
import com.goda87.ajedrez.play.presentation.resources.coach_their_knight
import com.goda87.ajedrez.play.presentation.resources.coach_their_pawn
import com.goda87.ajedrez.play.presentation.resources.coach_their_queen
import com.goda87.ajedrez.play.presentation.resources.coach_their_rook
import com.goda87.ajedrez.play.presentation.resources.coach_undo
import com.goda87.ajedrez.play.presentation.resources.coach_warning_blunder
import com.goda87.ajedrez.play.presentation.resources.coach_warning_generic
import com.goda87.ajedrez.play.presentation.resources.coach_warning_missed_win
import com.goda87.ajedrez.play.presentation.resources.coach_warning_mistake
import com.goda87.ajedrez.play.presentation.resources.coach_your_bishop
import com.goda87.ajedrez.play.presentation.resources.coach_your_king
import com.goda87.ajedrez.play.presentation.resources.coach_your_knight
import com.goda87.ajedrez.play.presentation.resources.coach_your_pawn
import com.goda87.ajedrez.play.presentation.resources.coach_your_queen
import com.goda87.ajedrez.play.presentation.resources.coach_your_rook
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
                Text(stringResource(Res.string.coach_name), fontWeight = FontWeight.Bold)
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

/** Placeholder art, like the bots': a pawn-coloured circle with an initial, until the owner picks a picture. */
@Composable
private fun CoachAvatar() {
    Box(
        Modifier.size(CoachAvatarStyle.SIZE.dp).background(Color(CoachAvatarStyle.COLOR), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(Res.string.coach_name).take(1),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
        )
    }
}

private object CoachAvatarStyle {
    const val SIZE = 36
    const val COLOR = 0xFF26A69A
}

@Composable
private fun coachLines(coach: CoachUi): List<String> {
    if (coach.isReviewing) return listOf(stringResource(Res.string.coach_reviewing))
    return coachMessageLines(coach.message)
}

@Composable
private fun coachMessageLines(message: CoachMessage): List<String> = when (message) {
    CoachMessage.Ready -> listOf(stringResource(Res.string.coach_ready))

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
            1 -> stringResource(Res.string.coach_hint_piece, yours(message.piece))
            2 -> stringResource(Res.string.coach_hint_square, yours(message.piece))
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

/** One sentence per motif, second person, short (plan 3.2). The first letter is capitalised for the bubble. */
@Composable
internal fun motifText(motif: Motif): String = when (motif) {
    is Motif.MissedMateInOne, is Motif.AllowedMateInOne, is Motif.HangingPiece, is Motif.MissedCapture,
    is Motif.BadTrade,
    -> materialText(motif)

    is Motif.Fork, is Motif.Pin, is Motif.Skewer, is Motif.DiscoveredAttack -> tacticText(motif)

    else -> openingText(motif)
}.replaceFirstChar { it.uppercase() }

@Composable
private fun materialText(motif: Motif): String = when (motif) {
    is Motif.MissedMateInOne -> stringResource(
        Res.string.coach_motif_missed_mate,
        yours(motif.piece),
        motif.move.to.name,
    )

    is Motif.AllowedMateInOne -> stringResource(
        Res.string.coach_motif_allowed_mate,
        theirs(motif.piece),
        motif.move.to.name,
    )

    is Motif.HangingPiece -> stringResource(
        Res.string.coach_motif_hanging,
        theirs(motif.attackerType),
        yours(motif.piece.type),
        motif.square.name,
    )

    is Motif.MissedCapture -> stringResource(
        Res.string.coach_motif_missed_capture,
        theirs(motif.target.type),
        motif.move.to.name,
    )

    is Motif.BadTrade -> stringResource(Res.string.coach_motif_bad_trade, yours(motif.gave), theirs(motif.got))

    else -> error("Not a material motif: $motif")
}

@Composable
private fun tacticText(motif: Motif): String = when (motif) {
    is Motif.Fork -> stringResource(Res.string.coach_motif_fork, yours(motif.piece.type))

    is Motif.Pin -> stringResource(Res.string.coach_motif_pin, theirs(motif.pinnedType), motif.pinned.name)

    is Motif.Skewer -> stringResource(Res.string.coach_motif_skewer, theirs(motif.frontType))

    is Motif.DiscoveredAttack -> stringResource(
        Res.string.coach_motif_discovered,
        yours(motif.attackerType),
        theirs(motif.targetType),
    )

    else -> error("Not a tactic: $motif")
}

@Composable
private fun openingText(motif: Motif): String = stringResource(
    when (motif) {
        Motif.EarlyQueen -> Res.string.coach_motif_early_queen
        is Motif.SamePieceTwice -> Res.string.coach_motif_same_piece
        Motif.LostCastling -> Res.string.coach_motif_lost_castling
        is Motif.Developed -> Res.string.coach_motif_developed
        is Motif.CentrePawn -> Res.string.coach_motif_centre
        Motif.Castled -> Res.string.coach_motif_castled
        else -> error("Not an opening principle: $motif")
    },
)

@Composable
private fun yours(type: PieceType): String = stringResource(
    when (type) {
        PieceType.PAWN -> Res.string.coach_your_pawn
        PieceType.KNIGHT -> Res.string.coach_your_knight
        PieceType.BISHOP -> Res.string.coach_your_bishop
        PieceType.ROOK -> Res.string.coach_your_rook
        PieceType.QUEEN -> Res.string.coach_your_queen
        PieceType.KING -> Res.string.coach_your_king
    },
)

@Composable
private fun theirs(type: PieceType): String = stringResource(
    when (type) {
        PieceType.PAWN -> Res.string.coach_their_pawn
        PieceType.KNIGHT -> Res.string.coach_their_knight
        PieceType.BISHOP -> Res.string.coach_their_bishop
        PieceType.ROOK -> Res.string.coach_their_rook
        PieceType.QUEEN -> Res.string.coach_their_queen
        PieceType.KING -> Res.string.coach_their_king
    },
)
