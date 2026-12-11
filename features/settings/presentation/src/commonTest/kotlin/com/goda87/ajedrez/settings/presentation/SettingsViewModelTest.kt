package com.goda87.ajedrez.settings.presentation

import app.cash.turbine.test
import com.goda87.ajedrez.di.AppInfo
import com.goda87.ajedrez.parental.OnlineAccess
import com.goda87.ajedrez.parental.ParentalGate
import com.goda87.ajedrez.parental.ParentalPin
import com.goda87.ajedrez.parental.UnlockReason
import com.goda87.ajedrez.settings.domain.ObserveThemeModeUseCase
import com.goda87.ajedrez.settings.domain.SetThemeModeUseCase
import com.goda87.ajedrez.settings.domain.SettingsRepository
import com.goda87.ajedrez.settings.domain.ThemeMode
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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

    private val store = InMemoryKeyValueStore()
    private val online = OnlineAccess(store)
    private val gate = FakeParentalGate()

    private fun TestScope.viewModel() = SettingsViewModel(
        observeThemeMode = ObserveThemeModeUseCase(repository),
        setThemeMode = SetThemeModeUseCase(repository),
        appInfo = AppInfo(name = "Test", versionName = "1.2.3", versionCode = 42),
        links = emptySet(),
        online = online,
        pin = ParentalPin(store, { Instant.fromEpochSeconds(0) }, StandardTestDispatcher(testScheduler)),
        gate = gate,
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun selectingAThemeModeUpdatesTheState() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.state.test {
            assertEquals(ThemeMode.SYSTEM, awaitItem().themeMode)

            viewModel.onThemeModeSelected(ThemeMode.DARK)

            val state = awaitItem()
            assertEquals(ThemeMode.DARK, state.themeMode)
            assertEquals("1.2.3", state.versionName)
        }
    }

    @Test
    fun aNewInstallIsOfflineOnly() = runTest(dispatcher) {
        viewModel().state.test {
            val state = awaitItem()
            assertTrue(state.offlineOnly)
            assertFalse(state.pinSet)
        }
    }

    @Test
    fun turningOfflineOnlyOffNeedsTheAdult() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.state.test {
            assertTrue(awaitItem().offlineOnly)

            gate.answer = false
            viewModel.onOfflineOnlyChange(false)
            runCurrent()
            assertEquals(listOf(UnlockReason.ONLINE_SETTING), gate.asked)
            assertFalse(online.isOpen.value, "a child who cancels changes nothing")

            gate.answer = true
            viewModel.onOfflineOnlyChange(false)
            assertFalse(awaitItem().offlineOnly)

            viewModel.onOfflineOnlyChange(true)
            assertTrue(awaitItem().offlineOnly)
            assertEquals(3, gate.asked.size)
        }
    }

    @Test
    fun changingThePinGoesThroughTheGate() = runTest(dispatcher) {
        viewModel().onChangePin()
        runCurrent()
        assertEquals(1, gate.pinChanges)
    }
}

private class FakeParentalGate : ParentalGate {
    var answer = true
    val asked = mutableListOf<UnlockReason>()
    var pinChanges = 0

    override suspend fun requestUnlock(reason: UnlockReason): Boolean {
        asked += reason
        return answer
    }

    override suspend fun changePin(): Boolean {
        pinChanges++
        return answer
    }
}
