package com.goda87.ajedrez.online.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.goda87.ajedrez.chessboard.PieceAvatar
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.online.domain.OnlineChallenge
import com.goda87.ajedrez.online.domain.OnlineGame
import com.goda87.ajedrez.online.domain.OnlineIdentity
import com.goda87.ajedrez.online.domain.OnlineMate
import com.goda87.ajedrez.online.domain.OnlineMode
import com.goda87.ajedrez.online.domain.ReportReason
import com.goda87.ajedrez.online.presentation.resources.Res
import com.goda87.ajedrez.online.presentation.resources.online_accept
import com.goda87.ajedrez.online.presentation.resources.online_block
import com.goda87.ajedrez.online.presentation.resources.online_block_confirm
import com.goda87.ajedrez.online.presentation.resources.online_cancel
import com.goda87.ajedrez.online.presentation.resources.online_cancel_challenge
import com.goda87.ajedrez.online.presentation.resources.online_challenge
import com.goda87.ajedrez.online.presentation.resources.online_challenge_title
import com.goda87.ajedrez.online.presentation.resources.online_close
import com.goda87.ajedrez.online.presentation.resources.online_days
import com.goda87.ajedrez.online.presentation.resources.online_days_1
import com.goda87.ajedrez.online.presentation.resources.online_days_3
import com.goda87.ajedrez.online.presentation.resources.online_days_7
import com.goda87.ajedrez.online.presentation.resources.online_days_none
import com.goda87.ajedrez.online.presentation.resources.online_decline
import com.goda87.ajedrez.online.presentation.resources.online_incoming
import com.goda87.ajedrez.online.presentation.resources.online_mates
import com.goda87.ajedrez.online.presentation.resources.online_mode_live
import com.goda87.ajedrez.online.presentation.resources.online_mode_turn
import com.goda87.ajedrez.online.presentation.resources.online_more
import com.goda87.ajedrez.online.presentation.resources.online_no_mates
import com.goda87.ajedrez.online.presentation.resources.online_not_online
import com.goda87.ajedrez.online.presentation.resources.online_outgoing
import com.goda87.ajedrez.online.presentation.resources.online_report
import com.goda87.ajedrez.online.presentation.resources.online_report_title
import com.goda87.ajedrez.online.presentation.resources.online_send
import com.goda87.ajedrez.online.presentation.resources.online_sibling
import com.goda87.ajedrez.online.presentation.resources.online_tab
import com.goda87.ajedrez.online.presentation.resources.online_waiting
import com.goda87.ajedrez.online.presentation.resources.online_yes
import com.goda87.ajedrez.online.presentation.resources.online_your_turn
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun OnlineHomeScreen(
    state: OnlineHomeUiState,
    modifier: Modifier = Modifier,
    onAction: (OnlineHomeAction) -> Unit = {},
    onOpenGame: (String) -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(title = stringResource(Res.string.online_tab)) {
                if (state is OnlineHomeUiState.Content) {
                    IconButton(onClick = { onAction(OnlineHomeAction.Refresh) }) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                    }
                }
            }
        },
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding)
        when (state) {
            OnlineHomeUiState.Loading -> LoadingContent(content)

            OnlineHomeUiState.NotOnline -> Text(
                stringResource(Res.string.online_not_online),
                modifier = content.padding(AppTheme.spacing.m).testTag("online_not_online"),
                style = MaterialTheme.typography.bodyLarge,
            )

            is OnlineHomeUiState.Content -> Home(state, onAction, onOpenGame, content)
        }
    }
}

@Composable
private fun Home(
    state: OnlineHomeUiState.Content,
    onAction: (OnlineHomeAction) -> Unit,
    onOpenGame: (String) -> Unit,
    modifier: Modifier,
) {
    var challenging by remember { mutableStateOf<OnlineMate?>(null) }
    var blocking by remember { mutableStateOf<OnlineMate?>(null) }
    var reporting by remember { mutableStateOf<OnlineMate?>(null) }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(AppTheme.spacing.m),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
        state.problem?.let { problem ->
            item { ProblemBanner(stringResource(problem.message)) { onAction(OnlineHomeAction.DismissProblem) } }
        }
        if (!state.loaded && state.problem == null) item { LoadingContent(Modifier.fillMaxWidth()) }
        section(Res.string.online_your_turn, state.yourTurn) { game -> GameRow(game, highlighted = true, onOpenGame) }
        section(Res.string.online_incoming, state.incoming) { challenge ->
            ChallengeRow(challenge) {
                TextButton(onClick = { onAction(OnlineHomeAction.Decline(challenge.id)) }, enabled = !state.busy) {
                    Text(stringResource(Res.string.online_decline))
                }
                TextButton(
                    onClick = { onAction(OnlineHomeAction.Accept(challenge.id)) },
                    enabled = !state.busy,
                    modifier = Modifier.testTag("online_accept_${challenge.id}"),
                ) { Text(stringResource(Res.string.online_accept)) }
            }
        }
        section(Res.string.online_waiting, state.waiting) { game -> GameRow(game, highlighted = false, onOpenGame) }
        section(Res.string.online_outgoing, state.outgoing) { challenge ->
            ChallengeRow(challenge) {
                TextButton(onClick = { onAction(OnlineHomeAction.Cancel(challenge.id)) }, enabled = !state.busy) {
                    Text(stringResource(Res.string.online_cancel_challenge))
                }
            }
        }
        item { SectionTitle(stringResource(Res.string.online_mates)) }
        if (state.loaded && state.mates.isEmpty()) {
            item { Text(stringResource(Res.string.online_no_mates), style = MaterialTheme.typography.bodyMedium) }
        }
        items(state.mates, key = { "mate-${it.id}" }) { mate ->
            MateRow(
                mate,
                enabled = !state.busy,
                onChallenge = { challenging = mate },
                onBlock = { blocking = mate },
                onReport = { reporting = mate },
            )
        }
    }
    challenging?.let { mate ->
        ChallengeDialog(mate, onDismiss = { challenging = null }) { mode, days ->
            onAction(OnlineHomeAction.Challenge(mate.id, mode, days))
        }
    }
    blocking?.let { mate ->
        AlertDialog(
            onDismissRequest = { blocking = null },
            title = { Text(stringResource(Res.string.online_block)) },
            text = { Text(stringResource(Res.string.online_block_confirm, mate.nickname)) },
            confirmButton = {
                TextButton(onClick = {
                    onAction(OnlineHomeAction.Block(mate.id))
                    blocking = null
                }) { Text(stringResource(Res.string.online_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { blocking = null }) { Text(stringResource(Res.string.online_cancel)) }
            },
        )
    }
    reporting?.let { mate ->
        ReportDialog(onDismiss = { reporting = null }) { onAction(OnlineHomeAction.Report(mate.id, it)) }
    }
}

private fun <T> LazyListScope.section(
    title: StringResource,
    entries: List<T>,
    row: @Composable (T) -> Unit,
) {
    if (entries.isEmpty()) return
    item { SectionTitle(stringResource(title)) }
    items(entries) { row(it) }
}

@Composable
private fun GameRow(game: OnlineGame, highlighted: Boolean, onOpenGame: (String) -> Unit) {
    val colors = if (highlighted) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    } else {
        CardDefaults.cardColors()
    }
    Card(
        colors = colors,
        modifier = Modifier.fillMaxWidth().clickable {
            onOpenGame(game.id)
        }.testTag("online_game_${game.id}"),
    ) {
        Row(Modifier.padding(AppTheme.spacing.m), verticalAlignment = Alignment.CenterVertically) {
            PieceAvatar(game.opponent.avatarId)
            Column(Modifier.padding(start = AppTheme.spacing.m).weight(1f)) {
                Text(game.opponent.nickname, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(game.mode.label), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ChallengeRow(challenge: OnlineChallenge, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PieceAvatar(challenge.mate.avatarId)
        Column(Modifier.padding(start = AppTheme.spacing.m).weight(1f)) {
            Text(challenge.mate.nickname, style = MaterialTheme.typography.titleSmall)
            Text(stringResource(challenge.mode.label), style = MaterialTheme.typography.bodySmall)
        }
        actions()
    }
}

@Composable
private fun MateRow(
    mate: OnlineMate,
    enabled: Boolean,
    onChallenge: () -> Unit,
    onBlock: () -> Unit,
    onReport: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().testTag("online_mate_${mate.id}"), verticalAlignment = Alignment.CenterVertically) {
        PieceAvatar(mate.avatarId)
        Column(Modifier.padding(start = AppTheme.spacing.m).weight(1f)) {
            Text(mate.nickname, style = MaterialTheme.typography.titleSmall)
            if (mate.sibling) {
                Text(
                    stringResource(Res.string.online_sibling),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        TextButton(
            onClick = onChallenge,
            enabled = enabled,
            modifier = Modifier.testTag("online_challenge_${mate.id}"),
        ) {
            Text(stringResource(Res.string.online_challenge))
        }
        IconButton(onClick = { menu = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.online_more))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(Res.string.online_report)) }, onClick = {
                menu = false
                onReport()
            })
            DropdownMenuItem(text = { Text(stringResource(Res.string.online_block)) }, onClick = {
                menu = false
                onBlock()
            })
        }
    }
}

@Composable
private fun ChallengeDialog(mate: OnlineMate, onDismiss: () -> Unit, onSend: (OnlineMode, Int?) -> Unit) {
    var mode by remember { mutableStateOf(OnlineMode.TURN) }
    var days by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.online_challenge_title, mate.nickname)) },
        text = {
            Column {
                OnlineMode.entries.forEach { option ->
                    Choice(stringResource(option.label), option == mode) { mode = option }
                }
                if (mode == OnlineMode.TURN) {
                    SectionTitle(stringResource(Res.string.online_days))
                    DAY_OPTIONS.forEach { (value, label) ->
                        Choice(stringResource(label), value == days) { days = value }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSend(mode, days.takeIf { mode == OnlineMode.TURN })
                    onDismiss()
                },
                modifier = Modifier.testTag("online_send"),
            ) { Text(stringResource(Res.string.online_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.online_cancel)) } },
    )
}

@Composable
internal fun ReportDialog(onDismiss: () -> Unit, onReport: (ReportReason) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.online_report_title)) },
        text = {
            Column {
                ReportReason.entries.forEach { reason ->
                    Text(
                        stringResource(reason.label),
                        modifier = Modifier.fillMaxWidth().clickable {
                            onReport(reason)
                            onDismiss()
                        }.padding(vertical = AppTheme.spacing.s).testTag("online_reason_${reason.id}"),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.online_close)) } },
    )
}

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = AppTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, modifier = Modifier.padding(start = AppTheme.spacing.s))
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = AppTheme.spacing.m),
    )
}

@Composable
internal fun ProblemBanner(text: String, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth().testTag("online_problem"),
    ) {
        Row(Modifier.padding(AppTheme.spacing.m), verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.online_close)) }
        }
    }
}

internal val OnlineMode.label: StringResource
    get() = when (this) {
        OnlineMode.TURN -> Res.string.online_mode_turn
        OnlineMode.LIVE -> Res.string.online_mode_live
    }

private val DAY_OPTIONS: List<Pair<Int?, StringResource>> = listOf(
    null to Res.string.online_days_none,
    1 to Res.string.online_days_1,
    3 to Res.string.online_days_3,
    7 to Res.string.online_days_7,
)

@Preview
@Composable
private fun OnlineHomePreview() {
    AppTheme {
        OnlineHomeScreen(
            OnlineHomeUiState.Content(
                me = OnlineIdentity("a", "Alba", "knight-red"),
                mates = listOf(OnlineMate("b", "Bruno", "rook-blue", sibling = true)),
                loaded = true,
            ),
        )
    }
}
