package com.goda87.ajedrez.account.presentation

import com.goda87.ajedrez.account.domain.AccountProblem
import com.goda87.ajedrez.account.presentation.resources.Res
import com.goda87.ajedrez.account.presentation.resources.account_color_blue
import com.goda87.ajedrez.account.presentation.resources.account_color_green
import com.goda87.ajedrez.account.presentation.resources.account_color_orange
import com.goda87.ajedrez.account.presentation.resources.account_color_purple
import com.goda87.ajedrez.account.presentation.resources.account_color_red
import com.goda87.ajedrez.account.presentation.resources.account_color_yellow
import com.goda87.ajedrez.account.presentation.resources.account_piece_bishop
import com.goda87.ajedrez.account.presentation.resources.account_piece_king
import com.goda87.ajedrez.account.presentation.resources.account_piece_knight
import com.goda87.ajedrez.account.presentation.resources.account_piece_pawn
import com.goda87.ajedrez.account.presentation.resources.account_piece_queen
import com.goda87.ajedrez.account.presentation.resources.account_piece_rook
import com.goda87.ajedrez.account.presentation.resources.account_problem_invite_invalid
import com.goda87.ajedrez.account.presentation.resources.account_problem_link_code_invalid
import com.goda87.ajedrez.account.presentation.resources.account_problem_nickname_blocked
import com.goda87.ajedrez.account.presentation.resources.account_problem_nickname_characters
import com.goda87.ajedrez.account.presentation.resources.account_problem_nickname_digits
import com.goda87.ajedrez.account.presentation.resources.account_problem_nickname_length
import com.goda87.ajedrez.account.presentation.resources.account_problem_nickname_taken
import com.goda87.ajedrez.account.presentation.resources.account_problem_offline
import com.goda87.ajedrez.account.presentation.resources.account_problem_session_ended
import com.goda87.ajedrez.account.presentation.resources.account_problem_too_many_children
import com.goda87.ajedrez.account.presentation.resources.account_problem_too_many_requests
import com.goda87.ajedrez.account.presentation.resources.account_problem_unavailable
import org.jetbrains.compose.resources.StringResource

internal val AccountProblem.message: StringResource
    get() = when (this) {
        AccountProblem.INVITE_INVALID -> Res.string.account_problem_invite_invalid
        AccountProblem.LINK_CODE_INVALID -> Res.string.account_problem_link_code_invalid
        AccountProblem.NICKNAME_LENGTH -> Res.string.account_problem_nickname_length
        AccountProblem.NICKNAME_CHARACTERS -> Res.string.account_problem_nickname_characters
        AccountProblem.NICKNAME_DIGITS -> Res.string.account_problem_nickname_digits
        AccountProblem.NICKNAME_BLOCKED -> Res.string.account_problem_nickname_blocked
        AccountProblem.NICKNAME_TAKEN -> Res.string.account_problem_nickname_taken
        AccountProblem.TOO_MANY_CHILDREN -> Res.string.account_problem_too_many_children
        AccountProblem.TOO_MANY_REQUESTS -> Res.string.account_problem_too_many_requests
        AccountProblem.OFFLINE -> Res.string.account_problem_offline
        AccountProblem.SESSION_ENDED -> Res.string.account_problem_session_ended
        AccountProblem.UNAVAILABLE -> Res.string.account_problem_unavailable
    }

/** The catalogue's pieces and colours (`AvatarCatalog`), with the words a screen reader says for them. */
internal val PIECE_LABELS: Map<String, StringResource> = mapOf(
    "knight" to Res.string.account_piece_knight,
    "rook" to Res.string.account_piece_rook,
    "bishop" to Res.string.account_piece_bishop,
    "queen" to Res.string.account_piece_queen,
    "king" to Res.string.account_piece_king,
    "pawn" to Res.string.account_piece_pawn,
)

internal val COLOR_LABELS: Map<String, StringResource> = mapOf(
    "red" to Res.string.account_color_red,
    "orange" to Res.string.account_color_orange,
    "yellow" to Res.string.account_color_yellow,
    "green" to Res.string.account_color_green,
    "blue" to Res.string.account_color_blue,
    "purple" to Res.string.account_color_purple,
)
