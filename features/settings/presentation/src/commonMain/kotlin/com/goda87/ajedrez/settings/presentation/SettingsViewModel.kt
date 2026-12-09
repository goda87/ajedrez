package com.goda87.ajedrez.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.di.AppInfo
import com.goda87.ajedrez.navigation.SettingsLink
import com.goda87.ajedrez.settings.domain.ObserveThemeModeUseCase
import com.goda87.ajedrez.settings.domain.SetThemeModeUseCase
import com.goda87.ajedrez.settings.domain.ThemeMode
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class SettingsUiState(
    val themeMode: ThemeMode,
    val appName: String,
    val versionName: String,
    val versionCode: Int,
    /** Other features' screens reachable from here (players…), in order. */
    val links: List<SettingsLink> = emptyList(),
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class SettingsViewModel(
    observeThemeMode: ObserveThemeModeUseCase,
    private val setThemeMode: SetThemeModeUseCase,
    private val appInfo: AppInfo,
    links: Set<SettingsLink>,
) : ViewModel() {
    private val links = links.sortedBy(SettingsLink::order)

    val state: StateFlow<SettingsUiState> = observeThemeMode()
        .map(::toUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), toUiState(ThemeMode.SYSTEM))

    fun onThemeModeSelected(mode: ThemeMode) {
        viewModelScope.launch { setThemeMode(mode) }
    }

    private fun toUiState(mode: ThemeMode) = SettingsUiState(
        themeMode = mode,
        appName = appInfo.name,
        versionName = appInfo.versionName,
        versionCode = appInfo.versionCode,
        links = links,
    )

    private companion object {
        // Keeps the upstream alive across a configuration change, stops it when the screen is really gone.
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
