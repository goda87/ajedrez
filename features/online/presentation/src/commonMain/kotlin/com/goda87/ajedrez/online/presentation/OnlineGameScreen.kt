package com.goda87.ajedrez.online.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.chessboard.ChessBoard
import com.goda87.ajedrez.chessboard.PieceAvatar
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.ErrorContent
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.online.domain.OnlineColor
import com.goda87.ajedrez.online.domain.Reactions
import com.goda87.ajedrez.online.presentation.resources.Res
import com.goda87.ajedrez.online.presentation.resources.online_accept_draw
import com.goda87.ajedrez.online.presentation.resources.online_block
import com.goda87.ajedrez.online.presentation.resources.online_block_confirm
import com.goda87.ajedrez.online.presentation.resources.online_blocked
import com.goda87.ajedrez.online.presentation.resources.online_cancel
import com.goda87.ajedrez.online.presentation.resources.online_decline_draw
import com.goda87.ajedrez.online.presentation.resources.online_draw_offered
import com.goda87.ajedrez.online.presentation.resources.online_draw_sent
import com.goda87.ajedrez.online.presentation.resources.online_game_title
import com.goda87.ajedrez.online.presentation.resources.online_offer_draw
import com.goda87.ajedrez.online.presentation.resources.online_reaction_from
import com.goda87.ajedrez.online.presentation.resources.online_report
import com.goda87.ajedrez.online.presentation.resources.online_reported
import com.goda87.ajedrez.online.presentation.resources.online_resign
import com.goda87.ajedrez.online.presentation.resources.online_resign_confirm
import com.goda87.ajedrez.online.presentation.resources.online_their_move
import com.goda87.ajedrez.online.presentation.resources.online_vs
import com.goda87.ajedrez.online.presentation.resources.online_yes
import com.goda87.ajedrez.online.presentation.resources.online_your_move
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun OnlineGameScreen(
    state: OnlineGameUiState,
    modifier: Modifier = Modifier,
    onAction: (OnlineGameAction) -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.online_game_title), onBack = onBack) },
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding)
        when (state) {
            OnlineGameUiState.Loading -> LoadingContent(content)

            is OnlineGameUiState.Failed -> ErrorContent(
                message = stringResource(state.problem.message),
                modifier = content,
            )

            is OnlineGameUiState.Content -> Game(state, onAction, content)
        }
    }
}

@Composable
private fun Game(state: OnlineGameUiState.Content, onAction: (OnlineGameAction) -> Unit, modifier: Modifier) {
    val game = state.game
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var reporting by remember { mutableStateOf(false) }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(AppTheme.spacing.m),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        state.problem?.let { ProblemBanner(stringResource(it.message)) { onAction(OnlineGameAction.DismissProblem) } }
        PlayerLine(
            game.opponent.nickname,
            game.opponent.avatarId,
            state.clock?.of(game.myColor.other()),
            running =
                state.clock?.running == game.myColor.other(),
        )
        ChessBoard(
            state = if (state.sending) state.board.copy(movableSides = emptySet()) else state.board,
            onMove = { onAction(OnlineGameAction.Play(it)) },
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().testTag("online_board"),
        )
        PlayerLine(null, null, state.clock?.of(game.myColor), running = state.clock?.running == game.myColor)
        Status(state)
        state.reaction?.let { id ->
            REACTION_LABELS[id]?.let { label ->
                Text(
                    stringResource(Res.string.online_reaction_from, game.opponent.nickname, stringResource(label)),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("online_reaction"),
                )
            }
        }
        if (!game.finished) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                Reactions.ALL.forEach { id ->
                    REACTION_LABELS[id]?.let { label ->
                        AssistChip(onClick = {
                            onAction(OnlineGameAction.React(id))
                        }, label = { Text(stringResource(label)) })
                    }
                }
            }
            DrawButtons(state, onAction)
            OutlinedButton(onClick = {
                confirm = Confirm.RESIGN
            }, enabled = !state.sending, modifier = Modifier.testTag("online_resign")) {
                Text(stringResource(Res.string.online_resign))
            }
        }
        Moderation(state, onReport = { reporting = true }, onBlock = { confirm = Confirm.BLOCK })
    }
    confirm?.let { which ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            text = {
                Text(
                    when (which) {
                        Confirm.RESIGN -> stringResource(Res.string.online_resign_confirm)
                        Confirm.BLOCK -> stringResource(Res.string.online_block_confirm, game.opponent.nickname)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onAction(if (which == Confirm.RESIGN) OnlineGameAction.Resign else OnlineGameAction.Block)
                    confirm = null
                }, modifier = Modifier.testTag("online_confirm")) { Text(stringResource(Res.string.online_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text(stringResource(Res.string.online_cancel)) }
            },
        )
    }
    if (reporting) ReportDialog(onDismiss = { reporting = false }) { onAction(OnlineGameAction.Report(it)) }
}

/** Report and block, each with its own feedback; doing one never hides the other. */
@Composable
private fun Moderation(state: OnlineGameUiState.Content, onReport: () -> Unit, onBlock: () -> Unit) {
    if (state.reported) Text(stringResource(Res.string.online_reported), style = MaterialTheme.typography.bodyMedium)
    if (state.blocked) {
        Text(
            stringResource(Res.string.online_blocked, state.game.opponent.nickname),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        if (!state.reported) TextButton(onClick = onReport) { Text(stringResource(Res.string.online_report)) }
        if (!state.blocked) TextButton(onClick = onBlock) { Text(stringResource(Res.string.online_block)) }
    }
}

@Composable
private fun Status(state: OnlineGameUiState.Content) {
    val game = state.game
    val outcome = game.outcome
    val text = when {
        outcome != null -> listOfNotNull(
            stringResource(outcome),
            game.reasonLabel?.let {
                stringResource(it)
            },
        ).joinToString(" ")

        game.yourTurn -> stringResource(Res.string.online_your_move)

        else -> stringResource(Res.string.online_their_move, game.opponent.nickname)
    }
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("online_status"))
    Text(
        stringResource(Res.string.online_vs, game.opponent.nickname) + " · " + stringResource(game.mode.label),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun DrawButtons(state: OnlineGameUiState.Content, onAction: (OnlineGameAction) -> Unit) {
    val game = state.game
    when {
        game.drawOfferedByOpponent -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(Res.string.online_draw_offered, game.opponent.nickname))
            Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
                TextButton(onClick = { onAction(OnlineGameAction.DeclineDraw) }, enabled = !state.sending) {
                    Text(stringResource(Res.string.online_decline_draw))
                }
                TextButton(onClick = {
                    onAction(OnlineGameAction.OfferDraw)
                }, enabled = !state.sending, modifier = Modifier.testTag("online_accept_draw")) {
                    Text(stringResource(Res.string.online_accept_draw))
                }
            }
        }

        game.drawOfferedByMe -> Text(
            stringResource(Res.string.online_draw_sent),
            style = MaterialTheme.typography.bodyMedium,
        )

        else -> TextButton(onClick = { onAction(OnlineGameAction.OfferDraw) }, enabled = !state.sending) {
            Text(stringResource(Res.string.online_offer_draw))
        }
    }
}

@Composable
private fun PlayerLine(nickname: String?, avatarId: String?, clockMs: Long?, running: Boolean) {
    Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (avatarId != null) PieceAvatar(avatarId, size = 32.dp)
        Text(nickname.orEmpty(), modifier = Modifier.padding(start = AppTheme.spacing.s).weight(1f))
        clockMs?.let {
            Text(
                formatClock(it),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (running) FontWeight.Bold else FontWeight.Normal,
                color = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private enum class Confirm { RESIGN, BLOCK }

private fun OnlineColor.other(): OnlineColor = if (this == OnlineColor.WHITE) OnlineColor.BLACK else OnlineColor.WHITE

private fun ClockDisplay.of(color: OnlineColor): Long = if (color == OnlineColor.WHITE) whiteMs else blackMs

/** `m:ss`, rounding up so a clock shows 0:00 only when the time is really gone. */
internal fun formatClock(ms: Long): String {
    val seconds = (ms + ClockFormat.MS_PER_SECOND - 1) / ClockFormat.MS_PER_SECOND
    val minutes = seconds / ClockFormat.SECONDS_PER_MINUTE
    return "$minutes:${(seconds % ClockFormat.SECONDS_PER_MINUTE).toString().padStart(2, '0')}"
}

private object ClockFormat {
    const val MS_PER_SECOND = 1_000L
    const val SECONDS_PER_MINUTE = 60L
}
