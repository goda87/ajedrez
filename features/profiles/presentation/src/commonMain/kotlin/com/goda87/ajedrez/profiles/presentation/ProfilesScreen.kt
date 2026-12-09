package com.goda87.ajedrez.profiles.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.presentation.resources.Res
import com.goda87.ajedrez.profiles.presentation.resources.profiles_add
import com.goda87.ajedrez.profiles.presentation.resources.profiles_cancel
import com.goda87.ajedrez.profiles.presentation.resources.profiles_delete
import com.goda87.ajedrez.profiles.presentation.resources.profiles_delete_body
import com.goda87.ajedrez.profiles.presentation.resources.profiles_delete_confirm
import com.goda87.ajedrez.profiles.presentation.resources.profiles_delete_confirm_body
import com.goda87.ajedrez.profiles.presentation.resources.profiles_delete_confirm_title
import com.goda87.ajedrez.profiles.presentation.resources.profiles_delete_title
import com.goda87.ajedrez.profiles.presentation.resources.profiles_edit
import com.goda87.ajedrez.profiles.presentation.resources.profiles_last_profile
import com.goda87.ajedrez.profiles.presentation.resources.profiles_move_down
import com.goda87.ajedrez.profiles.presentation.resources.profiles_move_up
import com.goda87.ajedrez.profiles.presentation.resources.profiles_new
import com.goda87.ajedrez.profiles.presentation.resources.profiles_playing_now
import com.goda87.ajedrez.profiles.presentation.resources.profiles_save
import com.goda87.ajedrez.profiles.presentation.resources.profiles_switch
import com.goda87.ajedrez.profiles.presentation.resources.profiles_title
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.profilesScreen(navigator: Navigator) {
    entry<ProfilesRoute> {
        val viewModel: ProfilesViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        ProfilesScreen(
            state = state,
            actions = ProfilesActions(
                onBack = navigator::goBack,
                onAdd = viewModel::onAdd,
                onEdit = viewModel::onEdit,
                onMove = viewModel::onMove,
                onSwitchPlayer = viewModel::onSwitchPlayer,
                onFormChange = viewModel::onFormChange,
                onSave = viewModel::onSave,
                onDismissEditor = viewModel::onDismissEditor,
                onDelete = viewModel::onDelete,
                onDeleteConfirmed = viewModel::onDeleteConfirmed,
                onDismissDelete = viewModel::onDismissDelete,
            ),
        )
    }
}

internal data class ProfilesActions(
    val onBack: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onEdit: (ProfileId) -> Unit = {},
    val onMove: (ProfileId, Int) -> Unit = { _, _ -> },
    val onSwitchPlayer: () -> Unit = {},
    val onFormChange: (ProfileDraft) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDismissEditor: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onDeleteConfirmed: () -> Unit = {},
    val onDismissDelete: () -> Unit = {},
)

@Composable
internal fun ProfilesScreen(state: ProfilesUiState, actions: ProfilesActions, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.profiles_title), onBack = actions.onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = actions.onAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(Res.string.profiles_add)) },
                modifier = Modifier.testTag("add_profile"),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            items(state.rows, key = { it.profile.id.value }) { row -> ProfileRow(row, actions) }
            if (state.canSwitch) {
                item {
                    OutlinedButton(
                        onClick = actions.onSwitchPlayer,
                        modifier = Modifier.fillMaxWidth().padding(AppTheme.spacing.m).testTag("switch_player"),
                    ) { Text(stringResource(Res.string.profiles_switch)) }
                }
            }
        }
    }
    state.editor?.let { ProfileEditorDialog(it, actions) }
    state.deleting?.let { DeleteDialog(it, actions) }
}

@Composable
private fun ProfileRow(row: ProfileRowUi, actions: ProfilesActions) {
    val profile = row.profile
    ListItem(
        modifier = Modifier.clickable { actions.onEdit(profile.id) }.testTag("profile_${profile.id.value}"),
        leadingContent = { ProfileAvatarImage(profile.avatar, profile.color) },
        headlineContent = { Text(profile.nickname) },
        supportingContent = if (row.isActive) {
            { Text(stringResource(Res.string.profiles_playing_now), color = MaterialTheme.colorScheme.primary) }
        } else {
            null
        },
        trailingContent = {
            Row {
                IconButton(onClick = { actions.onMove(profile.id, -1) }, enabled = row.canMoveUp) {
                    Icon(
                        Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(Res.string.profiles_move_up, profile.nickname),
                    )
                }
                IconButton(onClick = { actions.onMove(profile.id, 1) }, enabled = row.canMoveDown) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(Res.string.profiles_move_down, profile.nickname),
                    )
                }
            }
        },
    )
}

@Composable
private fun ProfileEditorDialog(editor: ProfileEditorUi, actions: ProfilesActions) {
    AlertDialog(
        onDismissRequest = actions.onDismissEditor,
        title = {
            Text(
                stringResource(
                    if (editor.editing ==
                        null
                    ) {
                        Res.string.profiles_new
                    } else {
                        Res.string.profiles_edit
                    },
                ),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ProfileForm(editor.form, actions.onFormChange)
                if (editor.editing != null) {
                    if (editor.canDelete) {
                        TextButton(
                            onClick = actions.onDelete,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("delete_profile"),
                        ) { Text(stringResource(Res.string.profiles_delete)) }
                    } else {
                        Text(
                            stringResource(Res.string.profiles_last_profile),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = AppTheme.spacing.s),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = actions.onSave, modifier = Modifier.testTag("save_profile")) {
                Text(stringResource(Res.string.profiles_save))
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissEditor) { Text(stringResource(Res.string.profiles_cancel)) }
        },
    )
}

@Composable
private fun DeleteDialog(deleting: DeletingUi, actions: ProfilesActions) {
    val name = deleting.profile.nickname
    AlertDialog(
        onDismissRequest = actions.onDismissDelete,
        title = {
            Text(
                if (deleting.sure) {
                    stringResource(Res.string.profiles_delete_confirm_title)
                } else {
                    stringResource(Res.string.profiles_delete_title, name)
                },
            )
        },
        text = {
            Text(
                if (deleting.sure) {
                    stringResource(Res.string.profiles_delete_confirm_body, name)
                } else {
                    stringResource(Res.string.profiles_delete_body)
                },
            )
        },
        confirmButton = {
            Button(
                onClick = actions.onDeleteConfirmed,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag(if (deleting.sure) "delete_sure" else "delete_first"),
            ) {
                Text(
                    stringResource(
                        if (deleting.sure) Res.string.profiles_delete_confirm else Res.string.profiles_delete,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onDismissDelete) { Text(stringResource(Res.string.profiles_cancel)) }
        },
    )
}

private val previewProfiles = listOf(
    PlayerProfile(ProfileId("a"), "Ana", ProfileAvatar.QUEEN, ProfileColor.PURPLE, ProfileKind.CHILD),
    PlayerProfile(ProfileId("b"), "Leo", ProfileAvatar.KNIGHT, ProfileColor.GREEN, ProfileKind.CHILD),
    PlayerProfile(ProfileId("c"), "Papá", ProfileAvatar.KING, ProfileColor.BLUE, ProfileKind.ADULT),
)

@Preview
@Composable
private fun ProfilesScreenPreview() {
    AppTheme {
        ProfilesScreen(
            state = ProfilesUiState(
                rows = previewProfiles.mapIndexed {
                    i,
                    p,
                    ->
                    ProfileRowUi(p, i == 0, i > 0, i < previewProfiles.lastIndex)
                },
            ),
            actions = ProfilesActions(),
        )
    }
}

@Preview
@Composable
private fun ProfileEditorPreview() {
    AppTheme {
        ProfilesScreen(
            state = ProfilesUiState(
                rows = previewProfiles.map { ProfileRowUi(it, false, false, false) },
                editor = ProfileEditorUi(ProfileId("a"), ProfileFormUi(previewProfiles[0].draft), canDelete = true),
            ),
            actions = ProfilesActions(),
        )
    }
}
