package com.goda87.ajedrez.profiles.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.parental.ParentalGate
import com.goda87.ajedrez.parental.UnlockReason
import com.goda87.ajedrez.profiles.domain.AskWhoPlaysUseCase
import com.goda87.ajedrez.profiles.domain.CreateProfileUseCase
import com.goda87.ajedrez.profiles.domain.DeleteProfileUseCase
import com.goda87.ajedrez.profiles.domain.MoveProfileUseCase
import com.goda87.ajedrez.profiles.domain.ObserveActiveProfileUseCase
import com.goda87.ajedrez.profiles.domain.ObserveProfilesUseCase
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.SaveProfileResult
import com.goda87.ajedrez.profiles.domain.UpdateProfileUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ProfilesUiState(
    val rows: List<ProfileRowUi> = emptyList(),
    val editor: ProfileEditorUi? = null,
    val deleting: DeletingUi? = null,
) {
    val canSwitch: Boolean get() = rows.size > 1
}

internal data class ProfileRowUi(
    val profile: PlayerProfile,
    val isActive: Boolean,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

/** The add/edit dialog. [editing] is `null` for a new profile. */
internal data class ProfileEditorUi(val editing: ProfileId?, val form: ProfileFormUi, val canDelete: Boolean)

/** "¿Borrar a …?" — confirmed, it still needs the adult's PIN (ADR-0008): a child must not delete a sibling. */
internal data class DeletingUi(val profile: PlayerProfile)

private data class Dialogs(val editor: ProfileEditorUi? = null, val deleting: DeletingUi? = null)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class ProfilesViewModel(
    observeProfiles: ObserveProfilesUseCase,
    observeActiveProfile: ObserveActiveProfileUseCase,
    private val createProfile: CreateProfileUseCase,
    private val updateProfile: UpdateProfileUseCase,
    private val deleteProfile: DeleteProfileUseCase,
    private val moveProfile: MoveProfileUseCase,
    private val askWhoPlays: AskWhoPlaysUseCase,
    private val gate: ParentalGate,
) : ViewModel() {
    private val profiles = observeProfiles()
    private val dialogs = MutableStateFlow(Dialogs())

    val state: StateFlow<ProfilesUiState> = combine(profiles, observeActiveProfile(), dialogs) {
        list,
        active,
        dialogs,
        ->
        ProfilesUiState(
            rows = list.mapIndexed { index, profile ->
                ProfileRowUi(
                    profile,
                    profile.id == active?.id,
                    canMoveUp = index > 0,
                    canMoveDown =
                        index < list.lastIndex,
                )
            },
            editor = dialogs.editor,
            deleting = dialogs.deleting,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ProfilesUiState())

    fun onAdd() = openEditor(null, ProfileDraft(color = nextColor()))

    fun onEdit(id: ProfileId) {
        profiles.value.find { it.id == id }?.let { openEditor(id, it.draft) }
    }

    fun onFormChange(draft: ProfileDraft) = dialogs.update { current ->
        current.copy(editor = current.editor?.copy(form = ProfileFormUi(draft)))
    }

    fun onSave() {
        val editor = dialogs.value.editor ?: return
        viewModelScope.launch {
            val result =
                editor.editing?.let { updateProfile(it, editor.form.draft) } ?: createProfile(editor.form.draft)
            when (result) {
                is SaveProfileResult.Saved -> dialogs.update { it.copy(editor = null) }

                is SaveProfileResult.Invalid -> dialogs.update { current ->
                    current.copy(
                        editor = current.editor?.copy(form = current.editor.form.copy(problem = result.problem)),
                    )
                }
            }
        }
    }

    fun onDismissEditor() = dialogs.update { it.copy(editor = null) }

    fun onDelete() {
        val id = dialogs.value.editor?.editing ?: return
        val profile = profiles.value.find { it.id == id } ?: return
        dialogs.value = Dialogs(deleting = DeletingUi(profile))
    }

    fun onDeleteConfirmed() {
        val deleting = dialogs.value.deleting ?: return
        dialogs.value = Dialogs()
        viewModelScope.launch {
            if (gate.requestUnlock(UnlockReason.DELETE_PROFILE)) deleteProfile(deleting.profile.id)
        }
    }

    fun onDismissDelete() = dialogs.update { it.copy(deleting = null) }

    fun onMove(id: ProfileId, offset: Int) {
        viewModelScope.launch { moveProfile(id, offset) }
    }

    fun onSwitchPlayer() = askWhoPlays()

    private fun openEditor(id: ProfileId?, draft: ProfileDraft) {
        dialogs.value =
            Dialogs(
                editor = ProfileEditorUi(id, ProfileFormUi(draft), canDelete = id != null && profiles.value.size > 1),
            )
    }

    /** Siblings tell their avatars apart at a glance: each new profile suggests a colour nobody has yet. */
    private fun nextColor() = ProfileDraft().color.let { default ->
        val used = profiles.value.map { it.color }.toSet()
        ProfileColor.entries.firstOrNull { it !in used } ?: default
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
