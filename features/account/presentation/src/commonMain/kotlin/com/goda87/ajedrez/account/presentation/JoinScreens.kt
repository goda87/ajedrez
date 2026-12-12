package com.goda87.ajedrez.account.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.goda87.ajedrez.account.presentation.resources.Res
import com.goda87.ajedrez.account.presentation.resources.account_link_code
import com.goda87.ajedrez.account.presentation.resources.account_link_hint
import com.goda87.ajedrez.account.presentation.resources.account_link_submit
import com.goda87.ajedrez.account.presentation.resources.account_link_title
import com.goda87.ajedrez.account.presentation.resources.account_redeem_code
import com.goda87.ajedrez.account.presentation.resources.account_redeem_existing
import com.goda87.ajedrez.account.presentation.resources.account_redeem_no_players
import com.goda87.ajedrez.account.presentation.resources.account_redeem_submit
import com.goda87.ajedrez.account.presentation.resources.account_redeem_terms
import com.goda87.ajedrez.account.presentation.resources.account_redeem_title
import com.goda87.ajedrez.account.presentation.resources.account_redeem_who
import com.goda87.ajedrez.api.Terms
import com.goda87.ajedrez.chessboard.PieceAvatar
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

internal data class RedeemActions(
    val onCodeChange: (String) -> Unit = {},
    val onPlayerToggle: (String) -> Unit = {},
    val onExistingToggle: (String) -> Unit = {},
    val onTermsChange: (Boolean) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onDismissProblem: () -> Unit = {},
)

@Composable
internal fun RedeemScreen(
    state: RedeemUiState,
    modifier: Modifier = Modifier,
    actions: RedeemActions = RedeemActions(),
    onBack: (() -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.account_redeem_title), onBack = onBack) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(AppTheme.spacing.m),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        ) {
            state.problem?.let { ProblemBanner(stringResource(it.message), onDismiss = actions.onDismissProblem) }
            OutlinedTextField(
                value = state.code,
                onValueChange = actions.onCodeChange,
                label = { Text(stringResource(Res.string.account_redeem_code)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth().testTag("redeem_code"),
            )
            Text(stringResource(Res.string.account_redeem_who), style = MaterialTheme.typography.titleSmall)
            if (state.players.isEmpty() && state.existing.isEmpty()) {
                Text(stringResource(Res.string.account_redeem_no_players), style = MaterialTheme.typography.bodyMedium)
            }
            state.players.forEach { player ->
                CheckRow(player.id in state.selected, {
                    actions.onPlayerToggle(player.id)
                }, "redeem_player_${player.id}") {
                    PlayerRow(player, Modifier.weight(1f))
                }
            }
            if (state.existing.isNotEmpty()) {
                Text(stringResource(Res.string.account_redeem_existing), style = MaterialTheme.typography.titleSmall)
            }
            state.existing.forEach { child ->
                CheckRow(child.id in state.selectedExisting, {
                    actions.onExistingToggle(child.id)
                }, "redeem_child_${child.id}") {
                    PieceAvatar(child.avatarId)
                    Text(child.nickname, modifier = Modifier.padding(start = AppTheme.spacing.m).weight(1f))
                }
            }
            CheckRow(state.termsAccepted, { actions.onTermsChange(!state.termsAccepted) }, "redeem_terms") {
                Text(
                    stringResource(Res.string.account_redeem_terms, Terms.CURRENT_VERSION.toString()),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Button(
                onClick = actions.onSubmit,
                enabled = state.canSubmit,
                modifier = Modifier.fillMaxWidth().testTag("redeem_submit"),
            ) { Text(stringResource(Res.string.account_redeem_submit)) }
        }
    }
}

@Composable
internal fun LinkDeviceScreen(
    state: LinkDeviceUiState,
    modifier: Modifier = Modifier,
    onCodeChange: (String) -> Unit = {},
    onSubmit: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onDismissProblem: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.account_link_title), onBack = onBack) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(AppTheme.spacing.m),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        ) {
            state.problem?.let { ProblemBanner(stringResource(it.message), onDismiss = onDismissProblem) }
            Text(stringResource(Res.string.account_link_hint), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = state.code,
                onValueChange = onCodeChange,
                label = { Text(stringResource(Res.string.account_link_code)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().testTag("link_code"),
            )
            Button(
                onClick = onSubmit,
                enabled = state.canSubmit,
                modifier = Modifier.fillMaxWidth().testTag("link_submit"),
            ) { Text(stringResource(Res.string.account_link_submit)) }
        }
    }
}

@Composable
private fun CheckRow(
    checked: Boolean,
    onToggle: () -> Unit,
    tag: String,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(vertical = AppTheme.spacing.xs)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
        Checkbox(checked = checked, onCheckedChange = null)
    }
}

@Preview
@Composable
private fun RedeemScreenPreview() {
    AppTheme {
        RedeemScreen(
            RedeemUiState(
                code = "TORRE-7KQ2X",
                players = listOf(LocalPlayer("1", "Alba", "knight-red")),
                selected = setOf("1"),
            ),
        )
    }
}
