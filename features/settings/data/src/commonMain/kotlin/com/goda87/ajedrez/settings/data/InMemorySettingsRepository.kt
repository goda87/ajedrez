package com.goda87.ajedrez.settings.data

import com.goda87.ajedrez.settings.domain.SettingsRepository
import com.goda87.ajedrez.settings.domain.ThemeMode
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Settings held in memory: they reset on every launch. To persist them, back this with
 * `androidx.datastore:datastore-preferences-core` (multiplatform) — the domain contract does not change.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class InMemorySettingsRepository : SettingsRepository {
    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    override val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    override suspend fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
    }
}
