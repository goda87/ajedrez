package com.goda87.ajedrez.profiles.presentation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.profiles.domain.Nickname
import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.presentation.resources.Res
import com.goda87.ajedrez.profiles.presentation.resources.profiles_avatar
import com.goda87.ajedrez.profiles.presentation.resources.profiles_avatar_description
import com.goda87.ajedrez.profiles.presentation.resources.profiles_color
import com.goda87.ajedrez.profiles.presentation.resources.profiles_error_empty
import com.goda87.ajedrez.profiles.presentation.resources.profiles_error_taken
import com.goda87.ajedrez.profiles.presentation.resources.profiles_error_too_long
import com.goda87.ajedrez.profiles.presentation.resources.profiles_kind
import com.goda87.ajedrez.profiles.presentation.resources.profiles_kind_adult
import com.goda87.ajedrez.profiles.presentation.resources.profiles_kind_child
import com.goda87.ajedrez.profiles.presentation.resources.profiles_nickname
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A profile being written, and what is wrong with its nickname after the last attempt to save it. */
internal data class ProfileFormUi(val draft: ProfileDraft = ProfileDraft(), val problem: NicknameProblem? = null)

/** Nickname, piece, colour and kind: everything a profile has. Used by the welcome screen and the editor. */
@Composable
internal fun ProfileForm(form: ProfileFormUi, onChange: (ProfileDraft) -> Unit, modifier: Modifier = Modifier) {
    val draft = form.draft
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        ProfileAvatarImage(
            avatar = draft.avatar,
            color = draft.color,
            size = 72.dp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        OutlinedTextField(
            value = draft.nickname,
            // A little slack over the limit, so the error explains instead of the field silently refusing keys.
            onValueChange = { onChange(draft.copy(nickname = it.take(Nickname.MAX_LENGTH + 2))) },
            label = { Text(stringResource(Res.string.profiles_nickname)) },
            isError = form.problem != null,
            supportingText = form.problem?.let { problem -> { Text(problem.message()) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth().testTag("nickname"),
        )

        Label(stringResource(Res.string.profiles_avatar))
        Choices(
            options = ProfileAvatar.entries,
            selected = draft.avatar,
            tag = { "avatar_${it.name}" },
            describe = { stringResource(it.label) },
            onSelect = { onChange(draft.copy(avatar = it)) },
        ) { ProfileAvatarImage(it, draft.color, size = 40.dp) }

        Label(stringResource(Res.string.profiles_color))
        Choices(
            options = ProfileColor.entries,
            selected = draft.color,
            tag = { "color_${it.name}" },
            describe = {
                stringResource(
                    Res.string.profiles_avatar_description,
                    stringResource(draft.avatar.label),
                    stringResource(it.label),
                )
            },
            onSelect = { onChange(draft.copy(color = it)) },
        ) { ProfileAvatarImage(draft.avatar, it, size = 40.dp) }

        Label(stringResource(Res.string.profiles_kind))
        Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
            ProfileKind.entries.forEach { kind ->
                FilterChip(
                    selected = kind == draft.kind,
                    onClick = { onChange(draft.copy(kind = kind)) },
                    label = { Text(stringResource(kind.label)) },
                    modifier = Modifier.testTag("kind_${kind.name}"),
                )
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun <T> Choices(
    options: List<T>,
    selected: T,
    tag: (T) -> String,
    describe: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    item: @Composable (T) -> Unit,
) {
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        options.forEach { option ->
            val isSelected = option == selected
            val ring = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent
            val description = describe(option)
            Box(
                Modifier
                    .testTag(tag(option))
                    .border(3.dp, ring, CircleShape)
                    .clip(CircleShape)
                    .selectable(selected = isSelected, onClick = { onSelect(option) }, role = Role.RadioButton)
                    .semantics { contentDescription = description },
            ) { item(option) }
        }
    }
}

private val ProfileKind.label: StringResource
    get() = when (this) {
        ProfileKind.CHILD -> Res.string.profiles_kind_child
        ProfileKind.ADULT -> Res.string.profiles_kind_adult
    }

@Composable
private fun NicknameProblem.message(): String = when (this) {
    NicknameProblem.EMPTY -> stringResource(Res.string.profiles_error_empty)
    NicknameProblem.TOO_LONG -> stringResource(Res.string.profiles_error_too_long, Nickname.MAX_LENGTH)
    NicknameProblem.TAKEN -> stringResource(Res.string.profiles_error_taken)
}
