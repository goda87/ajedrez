package com.goda87.ajedrez.chessboard

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.goda87.ajedrez.chess.Piece
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** One piece in the board's art set, outside a board (avatars, captured pieces, pickers). */
@Composable
public fun PieceImage(piece: Piece, modifier: Modifier = Modifier, decorative: Boolean = false) {
    Image(
        painter = painterResource(piece.drawable),
        contentDescription = if (decorative) null else stringResource(piece.label),
        modifier = modifier,
    )
}
