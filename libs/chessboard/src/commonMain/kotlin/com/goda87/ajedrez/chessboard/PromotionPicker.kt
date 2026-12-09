package com.goda87.ajedrez.chessboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.chess.Piece
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import com.goda87.ajedrez.chessboard.resources.Res
import com.goda87.ajedrez.chessboard.resources.board_promotion_cancel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val Scrim = Color(0x99000000)
private val ChoiceBackground = Color(0xFFF5F5F5)

/**
 * A column of promotion choices over the target file, growing from the promotion square towards the centre.
 * Tapping outside cancels. Choices are tagged `promotion_<TYPE>` for tests.
 */
@Composable
internal fun PromotionPicker(
    side: Side,
    target: Square,
    geometry: BoardGeometry,
    squareSize: Dp,
    onPick: (PieceType) -> Unit,
    onCancel: () -> Unit,
) {
    val cancelLabel = stringResource(Res.string.board_promotion_cancel)
    Box(
        Modifier
            .fillMaxSize()
            .background(Scrim)
            .semantics { contentDescription = cancelLabel }
            .clickable(onClick = onCancel),
    ) {
        val fromTop = geometry.row(target) == 0
        val choices = if (fromTop) PieceType.PROMOTIONS else PieceType.PROMOTIONS.reversed()
        val firstRow = if (fromTop) 0 else BoardLayout.LAST - (choices.size - 1)
        Column(
            Modifier.offset {
                Offset(geometry.column(target) * geometry.squareSize, firstRow * geometry.squareSize).round()
            },
        ) {
            choices.forEach { type ->
                val piece = Piece(side, type)
                val label = stringResource(piece.label)
                Box(
                    Modifier
                        .size(squareSize)
                        .padding(2.dp)
                        .background(ChoiceBackground, CircleShape)
                        .testTag("promotion_${type.name}")
                        .semantics { contentDescription = label }
                        .clickable { onPick(type) },
                ) {
                    Image(painterResource(piece.drawable), contentDescription = null, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}
