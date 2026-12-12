package com.goda87.ajedrez.profiles.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.chessboard.AvatarCatalog
import com.goda87.ajedrez.chessboard.PieceAvatar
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

/** A profile's picture: a white piece from the board's art set on a coloured circle ([PieceAvatar]). */
@Composable
internal fun ProfileAvatarImage(
    avatar: ProfileAvatar,
    color: ProfileColor,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    PieceAvatar(avatarId = avatarIdOf(avatar, color), modifier = modifier, size = size)
}

private fun avatarIdOf(avatar: ProfileAvatar, color: ProfileColor): String =
    AvatarCatalog.id(avatar.name.lowercase(), color.name.lowercase())

internal val ProfileColor.ui: Color get() = AvatarCatalog.color(name.lowercase())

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
