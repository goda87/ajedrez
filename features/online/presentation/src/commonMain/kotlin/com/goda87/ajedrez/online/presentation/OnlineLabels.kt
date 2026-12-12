package com.goda87.ajedrez.online.presentation

import com.goda87.ajedrez.online.domain.OnlineColor
import com.goda87.ajedrez.online.domain.OnlineGame
import com.goda87.ajedrez.online.domain.OnlineProblem
import com.goda87.ajedrez.online.domain.ReportReason
import com.goda87.ajedrez.online.presentation.resources.Res
import com.goda87.ajedrez.online.presentation.resources.online_problem_challenge_exists
import com.goda87.ajedrez.online.presentation.resources.online_problem_game_over
import com.goda87.ajedrez.online.presentation.resources.online_problem_gone
import com.goda87.ajedrez.online.presentation.resources.online_problem_illegal_move
import com.goda87.ajedrez.online.presentation.resources.online_problem_not_online
import com.goda87.ajedrez.online.presentation.resources.online_problem_not_your_turn
import com.goda87.ajedrez.online.presentation.resources.online_problem_offline
import com.goda87.ajedrez.online.presentation.resources.online_problem_session_ended
import com.goda87.ajedrez.online.presentation.resources.online_problem_too_many_challenges
import com.goda87.ajedrez.online.presentation.resources.online_problem_too_many_requests
import com.goda87.ajedrez.online.presentation.resources.online_problem_unavailable
import com.goda87.ajedrez.online.presentation.resources.online_reaction_good_game
import com.goda87.ajedrez.online.presentation.resources.online_reaction_good_move
import com.goda87.ajedrez.online.presentation.resources.online_reaction_hello
import com.goda87.ajedrez.online.presentation.resources.online_reaction_oops
import com.goda87.ajedrez.online.presentation.resources.online_reaction_thinking
import com.goda87.ajedrez.online.presentation.resources.online_reaction_wow
import com.goda87.ajedrez.online.presentation.resources.online_reason_agreement
import com.goda87.ajedrez.online.presentation.resources.online_reason_behaviour
import com.goda87.ajedrez.online.presentation.resources.online_reason_cheating
import com.goda87.ajedrez.online.presentation.resources.online_reason_checkmate
import com.goda87.ajedrez.online.presentation.resources.online_reason_fifty
import com.goda87.ajedrez.online.presentation.resources.online_reason_insufficient
import com.goda87.ajedrez.online.presentation.resources.online_reason_nickname
import com.goda87.ajedrez.online.presentation.resources.online_reason_other
import com.goda87.ajedrez.online.presentation.resources.online_reason_resignation
import com.goda87.ajedrez.online.presentation.resources.online_reason_stalemate
import com.goda87.ajedrez.online.presentation.resources.online_reason_threefold
import com.goda87.ajedrez.online.presentation.resources.online_reason_timeout
import com.goda87.ajedrez.online.presentation.resources.online_result_draw
import com.goda87.ajedrez.online.presentation.resources.online_result_loss
import com.goda87.ajedrez.online.presentation.resources.online_result_win
import org.jetbrains.compose.resources.StringResource

internal val OnlineProblem.message: StringResource
    get() = when (this) {
        OnlineProblem.NOT_ONLINE -> Res.string.online_problem_not_online
        OnlineProblem.OFFLINE -> Res.string.online_problem_offline
        OnlineProblem.SESSION_ENDED -> Res.string.online_problem_session_ended
        OnlineProblem.CHALLENGE_EXISTS -> Res.string.online_problem_challenge_exists
        OnlineProblem.TOO_MANY_CHALLENGES -> Res.string.online_problem_too_many_challenges
        OnlineProblem.ILLEGAL_MOVE -> Res.string.online_problem_illegal_move
        OnlineProblem.NOT_YOUR_TURN -> Res.string.online_problem_not_your_turn
        OnlineProblem.GAME_OVER -> Res.string.online_problem_game_over
        OnlineProblem.TOO_MANY_REQUESTS -> Res.string.online_problem_too_many_requests
        OnlineProblem.GONE -> Res.string.online_problem_gone
        OnlineProblem.UNAVAILABLE -> Res.string.online_problem_unavailable
    }

/** The words for each reaction id (`Reactions.ALL`); an id this app does not know shows nothing. */
internal val REACTION_LABELS: Map<String, StringResource> = mapOf(
    "hello" to Res.string.online_reaction_hello,
    "good_move" to Res.string.online_reaction_good_move,
    "wow" to Res.string.online_reaction_wow,
    "oops" to Res.string.online_reaction_oops,
    "thinking" to Res.string.online_reaction_thinking,
    "good_game" to Res.string.online_reaction_good_game,
)

internal val ReportReason.label: StringResource
    get() = when (this) {
        ReportReason.NICKNAME -> Res.string.online_reason_nickname
        ReportReason.BEHAVIOUR -> Res.string.online_reason_behaviour
        ReportReason.CHEATING -> Res.string.online_reason_cheating
        ReportReason.OTHER -> Res.string.online_reason_other
    }

/** "¡Has ganado!", "Has perdido" or "Tablas", from the player's side; `null` while the game goes on. */
internal val OnlineGame.outcome: StringResource?
    get() {
        val winner = when (result) {
            "1-0" -> OnlineColor.WHITE
            "0-1" -> OnlineColor.BLACK
            null -> return null
            else -> return Res.string.online_result_draw
        }
        return if (winner == myColor) Res.string.online_result_win else Res.string.online_result_loss
    }

/** Why it ended (`GameView.reason`), or `null` for a reason this app does not know. */
internal val OnlineGame.reasonLabel: StringResource?
    get() = when (reason) {
        "CHECKMATE" -> Res.string.online_reason_checkmate
        "RESIGNATION" -> Res.string.online_reason_resignation
        "TIMEOUT" -> Res.string.online_reason_timeout
        "STALEMATE" -> Res.string.online_reason_stalemate
        "INSUFFICIENT_MATERIAL" -> Res.string.online_reason_insufficient
        "THREEFOLD_REPETITION" -> Res.string.online_reason_threefold
        "FIFTY_MOVE_RULE" -> Res.string.online_reason_fifty
        "AGREEMENT" -> Res.string.online_reason_agreement
        else -> null
    }
