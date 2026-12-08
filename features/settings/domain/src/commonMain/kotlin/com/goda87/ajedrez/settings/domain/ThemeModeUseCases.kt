package com.goda87.ajedrez.settings.domain

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow

/** Observed by the app root (`App()`) to pick light/dark, and by the settings screen. */
@Inject
public class ObserveThemeModeUseCase(private val repository: SettingsRepository) {
    public operator fun invoke(): Flow<ThemeMode> = repository.themeMode
}

@Inject
public class SetThemeModeUseCase(private val repository: SettingsRepository) {
    public suspend operator fun invoke(mode: ThemeMode): Unit = repository.setThemeMode(mode)
}
