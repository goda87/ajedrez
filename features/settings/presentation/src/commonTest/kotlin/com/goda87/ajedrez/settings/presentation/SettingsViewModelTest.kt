package com.goda87.ajedrez.settings.presentation

import app.cash.turbine.test
import com.goda87.ajedrez.di.AppInfo
import com.goda87.ajedrez.settings.domain.ObserveThemeModeUseCase
import com.goda87.ajedrez.settings.domain.SetThemeModeUseCase
import com.goda87.ajedrez.settings.domain.SettingsRepository
import com.goda87.ajedrez.settings.domain.ThemeMode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = object : SettingsRepository {
        override val themeMode = MutableStateFlow(ThemeMode.SYSTEM)

        override suspend fun setThemeMode(mode: ThemeMode) {
            themeMode.value = mode
        }
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun selectingAThemeModeUpdatesTheState() = runTest(dispatcher) {
        val viewModel = SettingsViewModel(
            observeThemeMode = ObserveThemeModeUseCase(repository),
            setThemeMode = SetThemeModeUseCase(repository),
            appInfo = AppInfo(name = "Test", versionName = "1.2.3", versionCode = 42),
            links = emptySet(),
        )

        viewModel.state.test {
            assertEquals(ThemeMode.SYSTEM, awaitItem().themeMode)

            viewModel.onThemeModeSelected(ThemeMode.DARK)

            val state = awaitItem()
            assertEquals(ThemeMode.DARK, state.themeMode)
            assertEquals("1.2.3", state.versionName)
        }
    }
}
