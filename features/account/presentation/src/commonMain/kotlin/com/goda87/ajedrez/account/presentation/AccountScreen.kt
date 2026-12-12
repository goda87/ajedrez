package com.goda87.ajedrez.account.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.tooling.preview.Preview
import com.goda87.ajedrez.account.domain.FamilyDevice
import com.goda87.ajedrez.account.domain.OnlineClub
import com.goda87.ajedrez.account.presentation.resources.Res
import com.goda87.ajedrez.account.presentation.resources.account_add_child
import com.goda87.ajedrez.account.presentation.resources.account_add_child_hint
import com.goda87.ajedrez.account.presentation.resources.account_add_children
import com.goda87.ajedrez.account.presentation.resources.account_change_avatar
import com.goda87.ajedrez.account.presentation.resources.account_child_clubs
import com.goda87.ajedrez.account.presentation.resources.account_child_linked
import com.goda87.ajedrez.account.presentation.resources.account_child_no_session
import com.goda87.ajedrez.account.presentation.resources.account_child_unlinked
import com.goda87.ajedrez.account.presentation.resources.account_children
import com.goda87.ajedrez.account.presentation.resources.account_children_only
import com.goda87.ajedrez.account.presentation.resources.account_close
import com.goda87.ajedrez.account.presentation.resources.account_clubs
import com.goda87.ajedrez.account.presentation.resources.account_device
import com.goda87.ajedrez.account.presentation.resources.account_device_current
import com.goda87.ajedrez.account.presentation.resources.account_devices
import com.goda87.ajedrez.account.presentation.resources.account_erase_child
import com.goda87.ajedrez.account.presentation.resources.account_erase_family
import com.goda87.ajedrez.account.presentation.resources.account_join_another
import com.goda87.ajedrez.account.presentation.resources.account_link_device
import com.goda87.ajedrez.account.presentation.resources.account_link_to
import com.goda87.ajedrez.account.presentation.resources.account_new_link_code
import com.goda87.ajedrez.account.presentation.resources.account_not_joined
import com.goda87.ajedrez.account.presentation.resources.account_redeem
import com.goda87.ajedrez.account.presentation.resources.account_rename
import com.goda87.ajedrez.account.presentation.resources.account_revoke
import com.goda87.ajedrez.account.presentation.resources.account_sign_out
import com.goda87.ajedrez.account.presentation.resources.account_title
import com.goda87.ajedrez.chessboard.PieceAvatar
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** What the account screen can ask for; each runs in [AccountViewModel]. */
internal data class AccountActions(
    val onRedeem: () -> Unit = {},
    val onLinkDevice: () -> Unit = {},
    val onLink: (localProfileId: String, childId: String?) -> Unit = { _, _ -> },
    val onAddChild: (LocalPlayer) -> Unit = {},
    val onRename: (childId: String, nickname: String) -> Unit = { _, _ -> },
    val onChangeAvatar: (childId: String, avatarId: String) -> Unit = { _, _ -> },
    val onClubChange: (childId: String, clubId: String, member: Boolean) -> Unit = { _, _, _ -> },
    val onEraseChild: (childId: String) -> Unit = {},
    val onCreateLinkCode: (childIds: List<String>) -> Unit = {},
    val onDismissLinkCode: () -> Unit = {},
    val onRevokeDevice: (deviceId: String) -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onEraseFamily: () -> Unit = {},
    val onDismissProblem: () -> Unit = {},
)

@Composable
internal fun AccountScreen(
    state: AccountUiState,
    modifier: Modifier = Modifier,
    actions: AccountActions = AccountActions(),
    onBack: (() -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.account_title), onBack = onBack) },
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding)
        when (state) {
            AccountUiState.Locked -> LoadingContent(content)
            AccountUiState.NotJoined -> NotJoined(actions, content)
            is AccountUiState.Joined -> Joined(state, actions, content)
        }
    }
}

@Composable
private fun NotJoined(actions: AccountActions, modifier: Modifier) {
    Column(
        modifier = modifier.padding(AppTheme.spacing.m),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
    ) {
        Text(stringResource(Res.string.account_not_joined), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = actions.onRedeem, modifier = Modifier.fillMaxWidth().testTag("account_redeem")) {
            Text(stringResource(Res.string.account_redeem))
        }
        OutlinedButton(onClick = actions.onLinkDevice, modifier = Modifier.fillMaxWidth().testTag("account_link")) {
            Text(stringResource(Res.string.account_link_device))
        }
    }
}

@Composable
private fun Joined(state: AccountUiState.Joined, actions: AccountActions, modifier: Modifier) {
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(AppTheme.spacing.m),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
        state.problem?.let { problem ->
            item { ProblemBanner(stringResource(problem.message), actions.onDismissProblem) }
        }
        if (!state.adultHere) {
            item { Text(stringResource(Res.string.account_children_only), style = MaterialTheme.typography.bodyMedium) }
        }
        item { SectionTitle(stringResource(Res.string.account_children)) }
        items(state.children, key = { it.id }) { child ->
            ChildCard(child, state.adultHere, state.busy) { dialog = it }
        }
        if (state.adultHere && state.unlinkedPlayers.isNotEmpty()) {
            item { SectionTitle(stringResource(Res.string.account_add_children)) }
            item { Text(stringResource(Res.string.account_add_child_hint), style = MaterialTheme.typography.bodySmall) }
            items(state.unlinkedPlayers, key = { "local-${it.id}" }) { player ->
                PlayerRow(player) {
                    TextButton(onClick = { actions.onAddChild(player) }, enabled = !state.busy) {
                        Text(stringResource(Res.string.account_add_child))
                    }
                }
            }
        }
        if (state.adultHere) {
            item { SectionTitle(stringResource(Res.string.account_clubs)) }
            items(state.clubs, key = { "club-${it.id}" }) { club -> ClubRow(club, state.children) }
            item {
                TextButton(
                    onClick = actions.onRedeem,
                    enabled = !state.busy,
                    modifier = Modifier.testTag("account_join_club"),
                ) { Text(stringResource(Res.string.account_join_another)) }
            }
            item { SectionTitle(stringResource(Res.string.account_devices)) }
            items(state.devices, key = { "device-${it.id}" }) { device ->
                DeviceRow(device, enabled = !state.busy) { actions.onRevokeDevice(device.id) }
            }
            item {
                OutlinedButton(
                    onClick = { actions.onCreateLinkCode(state.children.map { it.id }) },
                    enabled = !state.busy && state.children.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(Res.string.account_new_link_code)) }
            }
        }
        item {
            OutlinedButton(
                onClick = { dialog = AccountDialog.SignOut },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().testTag("account_sign_out"),
            ) { Text(stringResource(Res.string.account_sign_out)) }
        }
        if (state.adultHere) {
            item {
                TextButton(
                    onClick = { dialog = AccountDialog.EraseFamily },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(Res.string.account_erase_family), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    state.linkCode?.let { LinkCodeDialog(it, actions.onDismissLinkCode) }
    dialog?.let { AccountDialogHost(it, state, actions) { dialog = null } }
}

@Composable
private fun ChildCard(child: ChildRow, adultHere: Boolean, busy: Boolean, open: (AccountDialog) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().testTag("account_child_${child.id}")) {
        Column(Modifier.padding(AppTheme.spacing.m), verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PieceAvatar(child.avatarId)
                Column(Modifier.padding(start = AppTheme.spacing.m).weight(1f)) {
                    Text(child.nickname, style = MaterialTheme.typography.titleMedium)
                    val subtitle = when {
                        !child.sessionHere -> stringResource(Res.string.account_child_no_session)

                        child.localPlayer != null -> stringResource(
                            Res.string.account_child_linked,
                            child.localPlayer.nickname,
                        )

                        else -> stringResource(Res.string.account_child_unlinked)
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                if (child.sessionHere) {
                    TextButton(onClick = { open(AccountDialog.Link(child.id)) }, enabled = !busy) {
                        Text(stringResource(Res.string.account_link_to))
                    }
                }
                if (adultHere) {
                    TextButton(onClick = { open(AccountDialog.Rename(child.id)) }, enabled = !busy) {
                        Text(stringResource(Res.string.account_rename))
                    }
                }
            }
            if (adultHere) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
                    TextButton(onClick = { open(AccountDialog.Avatar(child.id)) }, enabled = !busy) {
                        Text(stringResource(Res.string.account_change_avatar))
                    }
                    TextButton(onClick = { open(AccountDialog.Clubs(child.id)) }, enabled = !busy) {
                        Text(stringResource(Res.string.account_child_clubs))
                    }
                    TextButton(onClick = { open(AccountDialog.EraseChild(child.id)) }, enabled = !busy) {
                        Text(stringResource(Res.string.account_erase_child), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerRow(player: LocalPlayer, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PieceAvatar(player.avatarId)
        Text(player.nickname, modifier = Modifier.padding(start = AppTheme.spacing.m).weight(1f))
        trailing()
    }
}

@Composable
private fun ClubRow(club: OnlineClub, children: List<ChildRow>) {
    val names = children.filter { it.id in club.childIds }.joinToString { it.nickname }
    Column(Modifier.fillMaxWidth().padding(vertical = AppTheme.spacing.xs)) {
        Text(club.name, style = MaterialTheme.typography.titleSmall)
        if (names.isNotEmpty()) Text(names, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DeviceRow(device: FamilyDevice, enabled: Boolean, onRevoke: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val who = device.nickname.ifEmpty {
            stringResource(Res.string.account_device_current).takeIf { device.current }
                ?: "—"
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.account_device, platformName(device.platform), who))
            if (device.current) {
                Text(stringResource(Res.string.account_device_current), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (!device.current) {
            TextButton(onClick = onRevoke, enabled = enabled) { Text(stringResource(Res.string.account_revoke)) }
        }
    }
}

/** Platform ids are not translated: they are product names. */
private fun platformName(platform: String): String = when (platform) {
    "android" -> "Android"
    "ios" -> "iPhone/iPad"
    "desktop" -> "PC"
    "web" -> "Web"
    else -> platform
}

@Composable
private fun SectionTitle(text: String) {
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
        modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss).testTag("account_problem"),
    ) {
        Row(Modifier.padding(AppTheme.spacing.m), verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.account_close)) }
        }
    }
}

@Preview
@Composable
private fun AccountScreenPreview() {
    AppTheme {
        AccountScreen(
            state = AccountUiState.Joined(
                adultHere = true,
                children = listOf(
                    ChildRow("a", "Alba", "knight-red", LocalPlayer("1", "Alba", "knight-red"), true, setOf("c")),
                    ChildRow("b", "Bruno", "rook-blue", null, false, emptySet()),
                ),
                clubs = listOf(OnlineClub("c", "4ºB", listOf("a"))),
                devices = listOf(FamilyDevice("d", "", "android", 0, current = true)),
            ),
        )
    }
}
