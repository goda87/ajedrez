package com.goda87.ajedrez.account.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.account.domain.DeviceLinkCode
import com.goda87.ajedrez.account.presentation.resources.Res
import com.goda87.ajedrez.account.presentation.resources.account_cancel
import com.goda87.ajedrez.account.presentation.resources.account_change_avatar
import com.goda87.ajedrez.account.presentation.resources.account_child_clubs
import com.goda87.ajedrez.account.presentation.resources.account_close
import com.goda87.ajedrez.account.presentation.resources.account_confirm
import com.goda87.ajedrez.account.presentation.resources.account_erase_child
import com.goda87.ajedrez.account.presentation.resources.account_erase_child_confirm
import com.goda87.ajedrez.account.presentation.resources.account_erase_family
import com.goda87.ajedrez.account.presentation.resources.account_erase_family_confirm
import com.goda87.ajedrez.account.presentation.resources.account_link_code_body
import com.goda87.ajedrez.account.presentation.resources.account_link_code_title
import com.goda87.ajedrez.account.presentation.resources.account_link_none
import com.goda87.ajedrez.account.presentation.resources.account_link_to
import com.goda87.ajedrez.account.presentation.resources.account_nickname
import com.goda87.ajedrez.account.presentation.resources.account_rename
import com.goda87.ajedrez.account.presentation.resources.account_save
import com.goda87.ajedrez.account.presentation.resources.account_sign_out
import com.goda87.ajedrez.account.presentation.resources.account_sign_out_confirm
import com.goda87.ajedrez.chessboard.AvatarCatalog
import com.goda87.ajedrez.chessboard.PieceAvatar
import com.goda87.ajedrez.designsystem.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The dialog open on the account screen, if any. Dialogs about a child hold its id and read the child from the
 * current state, so what they show follows each change (a club ticked, a link made).
 */
internal sealed interface AccountDialog {
    data class Link(override val childId: String) : ChildDialog

    data class Rename(override val childId: String) : ChildDialog

    data class Avatar(override val childId: String) : ChildDialog

    data class Clubs(override val childId: String) : ChildDialog

    data class EraseChild(override val childId: String) : ChildDialog

    data object SignOut : AccountDialog

    data object EraseFamily : AccountDialog
}

/** A dialog about one child. */
internal sealed interface ChildDialog : AccountDialog {
    val childId: String
}

@Composable
internal fun AccountDialogHost(
    dialog: AccountDialog,
    state: AccountUiState.Joined,
    actions: AccountActions,
    onDismiss: () -> Unit,
) {
    val child = (dialog as? ChildDialog)?.let { d -> state.children.firstOrNull { it.id == d.childId } }
    if (dialog is ChildDialog && child == null) {
        // The child is gone (erased meanwhile): nothing to show.
        onDismiss()
        return
    }
    when (dialog) {
        is AccountDialog.Link -> LinkDialog(requireNotNull(child), state, actions, onDismiss)

        is AccountDialog.Rename -> RenameDialog(requireNotNull(child), actions, onDismiss)

        is AccountDialog.Avatar -> AvatarDialog(requireNotNull(child), actions, onDismiss)

        is AccountDialog.Clubs -> ClubsDialog(requireNotNull(child), state, actions, onDismiss)

        is AccountDialog.EraseChild -> ConfirmDialog(
            title = stringResource(Res.string.account_erase_child),
            text = stringResource(Res.string.account_erase_child_confirm, requireNotNull(child).nickname),
            onConfirm = { actions.onEraseChild(dialog.childId) },
            onDismiss = onDismiss,
        )

        AccountDialog.SignOut -> ConfirmDialog(
            title = stringResource(Res.string.account_sign_out),
            text = stringResource(Res.string.account_sign_out_confirm),
            onConfirm = actions.onSignOut,
            onDismiss = onDismiss,
        )

        AccountDialog.EraseFamily -> ConfirmDialog(
            title = stringResource(Res.string.account_erase_family),
            text = stringResource(Res.string.account_erase_family_confirm),
            onConfirm = actions.onEraseFamily,
            onDismiss = onDismiss,
        )
    }
}

/** Which player of this device the child plays as: the unlinked ones, the current one, or none. */
@Composable
private fun LinkDialog(child: ChildRow, state: AccountUiState.Joined, actions: AccountActions, onDismiss: () -> Unit) {
    val options = listOfNotNull(child.localPlayer) + state.unlinkedPlayers
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.account_link_to)) },
        text = {
            Column {
                options.forEach { player ->
                    PlayerRow(
                        player,
                        modifier = Modifier.selectable(
                            selected = player == child.localPlayer,
                            role = Role.RadioButton,
                            onClick = {
                                actions.onLink(player.id, child.id)
                                onDismiss()
                            },
                        ).padding(vertical = AppTheme.spacing.xs),
                    ) { RadioButton(selected = player == child.localPlayer, onClick = null) }
                }
                Row(
                    Modifier.fillMaxWidth().selectable(
                        selected = child.localPlayer == null,
                        role = Role.RadioButton,
                        onClick = {
                            child.localPlayer?.let { actions.onLink(it.id, null) }
                            onDismiss()
                        },
                    ).padding(vertical = AppTheme.spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(Res.string.account_link_none), modifier = Modifier.weight(1f))
                    RadioButton(selected = child.localPlayer == null, onClick = null)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.account_close)) } },
    )
}

@Composable
private fun RenameDialog(child: ChildRow, actions: AccountActions, onDismiss: () -> Unit) {
    var nickname by remember(child.id) { mutableStateOf(child.nickname) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.account_rename)) },
        text = {
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it.take(DialogStyle.MAX_NICKNAME) },
                label = { Text(stringResource(Res.string.account_nickname)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    actions.onRename(child.id, nickname.trim())
                    onDismiss()
                },
                enabled = nickname.isNotBlank() && nickname.trim() != child.nickname,
            ) { Text(stringResource(Res.string.account_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.account_cancel)) } },
    )
}

@Composable
private fun AvatarDialog(child: ChildRow, actions: AccountActions, onDismiss: () -> Unit) {
    val current = child.avatarId.split('-')
    var piece by remember(child.id) { mutableStateOf(current.getOrNull(0) ?: AvatarCatalog.PIECES.first()) }
    var color by remember(child.id) { mutableStateOf(current.getOrNull(1) ?: AvatarCatalog.COLORS.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.account_change_avatar)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
                PieceAvatar(AvatarCatalog.id(piece, color), size = 72.dp)
                Choices(AvatarCatalog.PIECES, piece, { piece = it }, PIECE_LABELS) { AvatarCatalog.id(it, color) }
                Choices(AvatarCatalog.COLORS, color, { color = it }, COLOR_LABELS) { AvatarCatalog.id(piece, it) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    actions.onChangeAvatar(child.id, AvatarCatalog.id(piece, color))
                    onDismiss()
                },
                enabled = AvatarCatalog.id(piece, color) != child.avatarId,
            ) { Text(stringResource(Res.string.account_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.account_cancel)) } },
    )
}

@Composable
private fun Choices(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    labels: Map<String, StringResource>,
    avatarOf: (String) -> String,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        options.forEach { option ->
            val label = labels[option]?.let { stringResource(it) } ?: option
            val alpha = if (option == selected) 1f else DialogStyle.UNSELECTED_ALPHA
            PieceAvatar(
                avatarOf(option),
                size = 40.dp,
                modifier = Modifier
                    .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) })
                    .semantics { contentDescription = label }
                    .padding(AppTheme.spacing.xxs)
                    .alpha(alpha),
            )
        }
    }
}

@Composable
private fun ClubsDialog(child: ChildRow, state: AccountUiState.Joined, actions: AccountActions, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(Res.string.account_child_clubs)} · ${child.nickname}") },
        text = {
            Column {
                state.clubs.forEach { club ->
                    val member = club.id in child.clubIds
                    Row(
                        Modifier.fillMaxWidth().toggleable(
                            value = member,
                            role = Role.Checkbox,
                            enabled = !state.busy,
                            onValueChange = { actions.onClubChange(child.id, club.id, it) },
                        ).padding(vertical = AppTheme.spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(club.name, modifier = Modifier.weight(1f))
                        Checkbox(checked = member, onCheckedChange = null)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.account_close)) } },
    )
}

@Composable
private fun ConfirmDialog(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
                onDismiss()
            }) { Text(stringResource(Res.string.account_confirm), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.account_cancel)) } },
    )
}

@Composable
internal fun LinkCodeDialog(code: DeviceLinkCode, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.account_link_code_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
                Text(code.code, style = MaterialTheme.typography.displaySmall)
                Text(stringResource(Res.string.account_link_code_body, code.code))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.account_close)) } },
    )
}

private object DialogStyle {
    const val MAX_NICKNAME = 16
    const val UNSELECTED_ALPHA = 0.45f
}
