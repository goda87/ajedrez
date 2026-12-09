package com.goda87.ajedrez.profiles.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.profiles.domain.CreateProfileUseCase
import com.goda87.ajedrez.profiles.domain.ObserveAskingWhoPlaysUseCase
import com.goda87.ajedrez.profiles.domain.ObserveProfilesUseCase
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.SaveProfileResult
import com.goda87.ajedrez.profiles.domain.SelectProfileUseCase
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

internal sealed interface ProfileGateUiState {
    /** Someone is playing: show the app. */
    data object Ready : ProfileGateUiState

    /** First run: there is nobody yet. */
    data class Welcome(val form: ProfileFormUi) : ProfileGateUiState

    data class WhoPlays(val profiles: List<PlayerProfile>) : ProfileGateUiState
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class ProfileGateViewModel(
    observeProfiles: ObserveProfilesUseCase,
    observeAskingWhoPlays: ObserveAskingWhoPlaysUseCase,
    private val createProfile: CreateProfileUseCase,
    private val selectProfile: SelectProfileUseCase,
    private val logger: Logger,
) : ViewModel() {
    private val form = MutableStateFlow(ProfileFormUi())

    // Both sources are StateFlows, so the first frame is already right: no flash of the app before the gate.
    val state: StateFlow<ProfileGateUiState> = combine(observeProfiles(), observeAskingWhoPlays(), form, ::gate)
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            gate(observeProfiles().value, observeAskingWhoPlays().value, form.value),
        )

    fun onFormChange(draft: ProfileDraft) {
        form.value = ProfileFormUi(draft)
    }

    fun onCreate() {
        viewModelScope.launch {
            when (val result = createProfile(form.value.draft)) {
                is SaveProfileResult.Saved -> {
                    logger.info(TAG, "First profile created")
                    form.value = ProfileFormUi()
                }

                is SaveProfileResult.Invalid -> {
                    form.update { it.copy(problem = result.problem) }
                }
            }
        }
    }

    fun onChoose(id: ProfileId) {
        viewModelScope.launch { selectProfile(id) }
    }

    private fun gate(profiles: List<PlayerProfile>, asking: Boolean, form: ProfileFormUi): ProfileGateUiState = when {
        profiles.isEmpty() -> ProfileGateUiState.Welcome(form)
        asking && profiles.size > 1 -> ProfileGateUiState.WhoPlays(profiles)
        else -> ProfileGateUiState.Ready
    }

    private companion object {
        const val TAG = "ProfileGate"
    }
}
