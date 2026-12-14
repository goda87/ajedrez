package com.goda87.ajedrez.coachui

import androidx.compose.runtime.Composable
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.coach.Motif
import com.goda87.ajedrez.coachui.resources.Res
import com.goda87.ajedrez.coachui.resources.coach_motif_allowed_mate
import com.goda87.ajedrez.coachui.resources.coach_motif_bad_trade
import com.goda87.ajedrez.coachui.resources.coach_motif_castled
import com.goda87.ajedrez.coachui.resources.coach_motif_centre
import com.goda87.ajedrez.coachui.resources.coach_motif_developed
import com.goda87.ajedrez.coachui.resources.coach_motif_discovered
import com.goda87.ajedrez.coachui.resources.coach_motif_early_queen
import com.goda87.ajedrez.coachui.resources.coach_motif_fork
import com.goda87.ajedrez.coachui.resources.coach_motif_hanging
import com.goda87.ajedrez.coachui.resources.coach_motif_lost_castling
import com.goda87.ajedrez.coachui.resources.coach_motif_missed_capture
import com.goda87.ajedrez.coachui.resources.coach_motif_missed_mate
import com.goda87.ajedrez.coachui.resources.coach_motif_pin
import com.goda87.ajedrez.coachui.resources.coach_motif_same_piece
import com.goda87.ajedrez.coachui.resources.coach_motif_skewer
import com.goda87.ajedrez.coachui.resources.coach_their_bishop
import com.goda87.ajedrez.coachui.resources.coach_their_king
import com.goda87.ajedrez.coachui.resources.coach_their_knight
import com.goda87.ajedrez.coachui.resources.coach_their_pawn
import com.goda87.ajedrez.coachui.resources.coach_their_queen
import com.goda87.ajedrez.coachui.resources.coach_their_rook
import com.goda87.ajedrez.coachui.resources.coach_your_bishop
import com.goda87.ajedrez.coachui.resources.coach_your_king
import com.goda87.ajedrez.coachui.resources.coach_your_knight
import com.goda87.ajedrez.coachui.resources.coach_your_pawn
import com.goda87.ajedrez.coachui.resources.coach_your_queen
import com.goda87.ajedrez.coachui.resources.coach_your_rook
import org.jetbrains.compose.resources.stringResource

/**
 * One sentence per motif, second person, short (plan 3.2), spoken to whoever made the move. The first letter is
 * capitalised for a speech bubble.
 */
@Composable
public fun motifText(motif: Motif): String = when (motif) {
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
        yourPiece(motif.piece),
        motif.move.to.name,
    )

    is Motif.AllowedMateInOne -> stringResource(
        Res.string.coach_motif_allowed_mate,
        theirPiece(motif.piece),
        motif.move.to.name,
    )

    is Motif.HangingPiece -> stringResource(
        Res.string.coach_motif_hanging,
        theirPiece(motif.attackerType),
        yourPiece(motif.piece.type),
        motif.square.name,
    )

    is Motif.MissedCapture -> stringResource(
        Res.string.coach_motif_missed_capture,
        theirPiece(motif.target.type),
        motif.move.to.name,
    )

    is Motif.BadTrade -> stringResource(
        Res.string.coach_motif_bad_trade,
        yourPiece(motif.gave),
        theirPiece(motif.got),
    )

    else -> error("Not a material motif: $motif")
}

@Composable
private fun tacticText(motif: Motif): String = when (motif) {
    // These start with an exclamation ("¡Horquilla!"), so the piece opens the next sentence: "Tu caballo…".
    is Motif.Fork -> stringResource(Res.string.coach_motif_fork, yourPiece(motif.piece.type).capitalized())

    is Motif.Pin -> stringResource(
        Res.string.coach_motif_pin,
        theirPiece(motif.pinnedType).capitalized(),
        motif.pinned.name,
    )

    is Motif.Skewer -> stringResource(Res.string.coach_motif_skewer, theirPiece(motif.frontType))

    is Motif.DiscoveredAttack -> stringResource(
        Res.string.coach_motif_discovered,
        yourPiece(motif.attackerType),
        theirPiece(motif.targetType),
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

private fun String.capitalized() = replaceFirstChar { it.uppercase() }

/** "tu caballo". */
@Composable
public fun yourPiece(type: PieceType): String = stringResource(
    when (type) {
        PieceType.PAWN -> Res.string.coach_your_pawn
        PieceType.KNIGHT -> Res.string.coach_your_knight
        PieceType.BISHOP -> Res.string.coach_your_bishop
        PieceType.ROOK -> Res.string.coach_your_rook
        PieceType.QUEEN -> Res.string.coach_your_queen
        PieceType.KING -> Res.string.coach_your_king
    },
)

/** "el caballo rival". */
@Composable
public fun theirPiece(type: PieceType): String = stringResource(
    when (type) {
        PieceType.PAWN -> Res.string.coach_their_pawn
        PieceType.KNIGHT -> Res.string.coach_their_knight
        PieceType.BISHOP -> Res.string.coach_their_bishop
        PieceType.ROOK -> Res.string.coach_their_rook
        PieceType.QUEEN -> Res.string.coach_their_queen
        PieceType.KING -> Res.string.coach_their_king
    },
)
