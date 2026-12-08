package com.goda87.ajedrez.settings.domain

import kotlinx.coroutines.flow.Flow

public interface SettingsRepository {
    public val themeMode: Flow<ThemeMode>

    public suspend fun setThemeMode(mode: ThemeMode)
}
