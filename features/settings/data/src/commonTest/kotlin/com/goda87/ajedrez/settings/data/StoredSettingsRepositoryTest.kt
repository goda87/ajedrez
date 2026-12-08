package com.goda87.ajedrez.settings.data

import com.goda87.ajedrez.settings.domain.ThemeMode
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class StoredSettingsRepositoryTest {
    @Test
    fun themeModeSurvivesANewRepository() = runTest {
        val store = InMemoryKeyValueStore()
        StoredSettingsRepository(store, StandardTestDispatcher(testScheduler)).setThemeMode(ThemeMode.DARK)
        assertEquals(
            ThemeMode.DARK,
            StoredSettingsRepository(store, StandardTestDispatcher(testScheduler)).themeMode.value,
        )
    }

    @Test
    fun unknownStoredValueFallsBackToSystem() {
        val store = InMemoryKeyValueStore(mapOf("settings.theme_mode" to "PURPLE"))
        assertEquals(ThemeMode.SYSTEM, StoredSettingsRepository(store, StandardTestDispatcher()).themeMode.value)
    }
}
