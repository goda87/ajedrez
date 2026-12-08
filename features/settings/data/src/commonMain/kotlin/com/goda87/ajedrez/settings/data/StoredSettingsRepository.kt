package com.goda87.ajedrez.settings.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.settings.domain.SettingsRepository
import com.goda87.ajedrez.settings.domain.ThemeMode
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Settings persisted in the platform [KeyValueStore]. Unknown stored values fall back to the defaults. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredSettingsRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SettingsRepository {
    private val _themeMode = MutableStateFlow(
        store.getString(KEY_THEME_MODE)?.let { stored -> ThemeMode.entries.firstOrNull { it.name == stored } }
            ?: ThemeMode.SYSTEM,
    )
    override val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    override suspend fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        // Same contract as the in-memory update before it: once visible, it reaches the disk.
        withContext(ioDispatcher + NonCancellable) { store.putString(KEY_THEME_MODE, mode.name) }
    }

    private companion object {
        const val KEY_THEME_MODE = "settings.theme_mode"
    }
}
