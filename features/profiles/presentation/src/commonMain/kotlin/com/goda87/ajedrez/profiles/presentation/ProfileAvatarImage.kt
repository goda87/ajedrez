package com.goda87.ajedrez.profiles.presentation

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
import com.goda87.ajedrez.chessboard.PieceImage
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.presentation.resources.Res
import com.goda87.ajedrez.profiles.presentation.resources.profiles_color_blue
import com.goda87.ajedrez.profiles.presentation.resources.profiles_color_green
import com.goda87.ajedrez.profiles.presentation.resources.profiles_color_orange
import com.goda87.ajedrez.profiles.presentation.resources.profiles_color_purple
import com.goda87.ajedrez.profiles.presentation.resources.profiles_color_red
import com.goda87.ajedrez.profiles.presentation.resources.profiles_color_yellow
import com.goda87.ajedrez.profiles.presentation.resources.profiles_piece_bishop
import com.goda87.ajedrez.profiles.presentation.resources.profiles_piece_king
import com.goda87.ajedrez.profiles.presentation.resources.profiles_piece_knight
import com.goda87.ajedrez.profiles.presentation.resources.profiles_piece_pawn
import com.goda87.ajedrez.profiles.presentation.resources.profiles_piece_queen
import com.goda87.ajedrez.profiles.presentation.resources.profiles_piece_rook
import org.jetbrains.compose.resources.StringResource

/** A profile's picture: a white piece from the board's art set on a coloured circle. */
@Composable
internal fun ProfileAvatarImage(
    avatar: ProfileAvatar,
    color: ProfileColor,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    Box(modifier.size(size).background(color.ui, CircleShape), contentAlignment = Alignment.Center) {
        PieceImage(
            piece = Piece(Side.WHITE, avatar.pieceType),
            modifier = Modifier.size(size * AvatarStyle.PIECE_RATIO),
            decorative = true,
        )
    }
}

private object AvatarStyle {
    const val PIECE_RATIO = 0.72f
}

internal val ProfileColor.ui: Color
    get() = Color(
        when (this) {
            ProfileColor.RED -> 0xFFE53935
            ProfileColor.ORANGE -> 0xFFFB8C00
            ProfileColor.YELLOW -> 0xFFFDD835
            ProfileColor.GREEN -> 0xFF43A047
            ProfileColor.BLUE -> 0xFF1E88E5
            ProfileColor.PURPLE -> 0xFF8E24AA
        },
    )

private val ProfileAvatar.pieceType: PieceType
    get() = when (this) {
        ProfileAvatar.KNIGHT -> PieceType.KNIGHT
        ProfileAvatar.ROOK -> PieceType.ROOK
        ProfileAvatar.BISHOP -> PieceType.BISHOP
        ProfileAvatar.QUEEN -> PieceType.QUEEN
        ProfileAvatar.KING -> PieceType.KING
        ProfileAvatar.PAWN -> PieceType.PAWN
    }

internal val ProfileAvatar.label: StringResource
    get() = when (this) {
        ProfileAvatar.KNIGHT -> Res.string.profiles_piece_knight
        ProfileAvatar.ROOK -> Res.string.profiles_piece_rook
        ProfileAvatar.BISHOP -> Res.string.profiles_piece_bishop
        ProfileAvatar.QUEEN -> Res.string.profiles_piece_queen
        ProfileAvatar.KING -> Res.string.profiles_piece_king
        ProfileAvatar.PAWN -> Res.string.profiles_piece_pawn
    }

internal val ProfileColor.label: StringResource
    get() = when (this) {
        ProfileColor.RED -> Res.string.profiles_color_red
        ProfileColor.ORANGE -> Res.string.profiles_color_orange
        ProfileColor.YELLOW -> Res.string.profiles_color_yellow
        ProfileColor.GREEN -> Res.string.profiles_color_green
        ProfileColor.BLUE -> Res.string.profiles_color_blue
        ProfileColor.PURPLE -> Res.string.profiles_color_purple
    }
