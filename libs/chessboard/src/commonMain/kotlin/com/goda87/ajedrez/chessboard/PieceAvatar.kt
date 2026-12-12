package com.goda87.ajedrez.chessboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.chess.Piece
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Side

/**
 * A player's picture from the closed avatar catalogue (docs/SAFETY_PRIVACY.md: no photos): a white piece on a
 * coloured circle. [avatarId] is `<piece>-<color>` (`knight-red`), as local profiles and the server store it; an
 * id this app does not know shows a grey pawn.
 */
@Composable
public fun PieceAvatar(avatarId: String, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val (piece, color) = AvatarCatalog.parse(avatarId)
    Box(modifier.size(size).background(color, CircleShape), contentAlignment = Alignment.Center) {
        PieceImage(
            piece = Piece(Side.WHITE, piece),
            modifier = Modifier.size(size * AvatarStyle.PIECE_RATIO),
            decorative = true,
        )
    }
}

/** The catalogue's pieces and colours, by the names avatar ids use. */
public object AvatarCatalog {
    public val PIECES: List<String> = listOf("knight", "rook", "bishop", "queen", "king", "pawn")
    public val COLORS: List<String> = listOf("red", "orange", "yellow", "green", "blue", "purple")

    public fun id(piece: String, color: String): String = "$piece-$color"

    public fun color(name: String): Color = COLOR_VALUES[name] ?: UNKNOWN

    private val COLOR_VALUES = mapOf(
        "red" to Color(0xFFE53935),
        "orange" to Color(0xFFFB8C00),
        "yellow" to Color(0xFFFDD835),
        "green" to Color(0xFF43A047),
        "blue" to Color(0xFF1E88E5),
        "purple" to Color(0xFF8E24AA),
    )
    private val UNKNOWN = Color(0xFF9E9E9E)

    internal fun parse(avatarId: String): Pair<PieceType, Color> {
        val (piece, color) = avatarId.split('-').let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
        val type = when (piece) {
            "knight" -> PieceType.KNIGHT
            "rook" -> PieceType.ROOK
            "bishop" -> PieceType.BISHOP
            "queen" -> PieceType.QUEEN
            "king" -> PieceType.KING
            else -> PieceType.PAWN
        }
        return type to color(color)
    }
}

private object AvatarStyle {
    const val PIECE_RATIO = 0.72f
}
