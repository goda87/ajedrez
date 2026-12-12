package com.goda87.ajedrez.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.di.AppInfo
import com.goda87.ajedrez.navigation.SettingsLink
import com.goda87.ajedrez.parental.OnlineAccess
import com.goda87.ajedrez.parental.ParentalGate
import com.goda87.ajedrez.parental.ParentalPin
import com.goda87.ajedrez.parental.UnlockReason
import com.goda87.ajedrez.settings.domain.ObserveThemeModeUseCase
import com.goda87.ajedrez.settings.domain.SetThemeModeUseCase
import com.goda87.ajedrez.settings.domain.ThemeMode
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class SettingsUiState(
    val themeMode: ThemeMode,
    val appName: String,
    val versionName: String,
    val versionCode: Int,
    /** Other features' screens reachable from here (players…), in order. */
    val links: List<SettingsLink> = emptyList(),
    /** "Solo offline" (ADR-0008): on in a new install; only an adult turns it off. */
    val offlineOnly: Boolean = true,
    /** Whether an adult has created the PIN yet: "Crear PIN" or "Cambiar PIN". */
    val pinSet: Boolean = false,
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class SettingsViewModel(
    observeThemeMode: ObserveThemeModeUseCase,
    private val setThemeMode: SetThemeModeUseCase,
    private val appInfo: AppInfo,
    links: Set<SettingsLink>,
    private val online: OnlineAccess,
    pin: ParentalPin,
    private val gate: ParentalGate,
) : ViewModel() {
    private val links = links.sortedBy(SettingsLink::order)

    val state: StateFlow<SettingsUiState> = combine(observeThemeMode(), online.isOpen, pin.isSet, ::toUiState)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            toUiState(ThemeMode.SYSTEM, online.isOpen.value, pin.isSet.value),
        )

    fun onThemeModeSelected(mode: ThemeMode) {
        viewModelScope.launch { setThemeMode(mode) }
    }

    /** Either way asks for the adult's PIN first (creating it the first time). */
    fun onOfflineOnlyChange(offlineOnly: Boolean) {
        viewModelScope.launch {
            if (gate.requestUnlock(UnlockReason.ONLINE_SETTING)) online.setOpen(!offlineOnly)
        }
    }

    fun onChangePin() {
        viewModelScope.launch { gate.changePin() }
    }

    private fun toUiState(mode: ThemeMode, onlineOpen: Boolean, pinSet: Boolean) = SettingsUiState(
        themeMode = mode,
        appName = appInfo.name,
        versionName = appInfo.versionName,
        versionCode = appInfo.versionCode,
        links = links.filter { onlineOpen || !it.requiresOnline },
        offlineOnly = !onlineOpen,
        pinSet = pinSet,
    )

    private companion object {
        // Keeps the upstream alive across a configuration change, stops it when the screen is really gone.
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
