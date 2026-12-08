package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.play_check
import com.goda87.ajedrez.play.presentation.resources.play_result_agreement
import com.goda87.ajedrez.play.presentation.resources.play_result_checkmate_black
import com.goda87.ajedrez.play.presentation.resources.play_result_checkmate_white
import com.goda87.ajedrez.play.presentation.resources.play_result_fifty_moves
import com.goda87.ajedrez.play.presentation.resources.play_result_insufficient_material
import com.goda87.ajedrez.play.presentation.resources.play_result_resignation_black
import com.goda87.ajedrez.play.presentation.resources.play_result_resignation_white
import com.goda87.ajedrez.play.presentation.resources.play_result_stalemate
import com.goda87.ajedrez.play.presentation.resources.play_result_threefold
import com.goda87.ajedrez.play.presentation.resources.play_result_timeout_black
import com.goda87.ajedrez.play.presentation.resources.play_result_timeout_white
import com.goda87.ajedrez.play.presentation.resources.play_turn_black
import com.goda87.ajedrez.play.presentation.resources.play_turn_white
import com.goda87.ajedrez.play.presentation.resources.play_your_turn
import org.jetbrains.compose.resources.StringResource

internal val GameStatusUi.label: StringResource
    get() = when (this) {
        is GameStatusUi.Turn -> when {
            inCheck -> Res.string.play_check
            isYourTurn -> Res.string.play_your_turn
            side == Side.WHITE -> Res.string.play_turn_white
            else -> Res.string.play_turn_black
        }

        is GameStatusUi.Finished -> result.label
    }

private val GameResult.label: StringResource
    get() = when (this) {
        is GameResult.Checkmate -> {
            winner.pick(Res.string.play_result_checkmate_white, Res.string.play_result_checkmate_black)
        }

        is GameResult.Resignation -> {
            winner.pick(Res.string.play_result_resignation_white, Res.string.play_result_resignation_black)
        }

        is GameResult.Timeout -> {
            winner.pick(Res.string.play_result_timeout_white, Res.string.play_result_timeout_black)
        }

        GameResult.Stalemate -> {
            Res.string.play_result_stalemate
        }

        GameResult.InsufficientMaterial -> {
            Res.string.play_result_insufficient_material
        }

        GameResult.ThreefoldRepetition -> {
            Res.string.play_result_threefold
        }

        GameResult.FiftyMoveRule -> {
            Res.string.play_result_fifty_moves
        }

        GameResult.Agreement -> {
            Res.string.play_result_agreement
        }
    }

private fun Side.pick(white: StringResource, black: StringResource): StringResource =
    if (this == Side.WHITE) white else black
