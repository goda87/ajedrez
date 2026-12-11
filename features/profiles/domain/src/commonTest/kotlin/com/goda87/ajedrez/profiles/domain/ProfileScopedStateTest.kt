package com.goda87.ajedrez.profiles.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class ProfileScopedStateTest {
    private val ana = ProfileId("ana")
    private val leo = ProfileId("leo")
    private val stored = mutableMapOf<ProfileId?, String>(ana to "ana", leo to "leo")
    private val profiles = FakeProfileRepository().apply { activeProfileId.value = ana }

    private fun TestScope.state() = ProfileScopedState(
        profiles = profiles,
        scope = backgroundScope,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        read = { stored[it].orEmpty() },
        write = { id, value -> stored[id] = value },
    )

    @Test
    fun anUpdateRacingASwitchIsBuiltOnTheNewProfilesData() = runTest {
        val state = state()
        runCurrent()
        profiles.activeProfileId.value = leo
        // The switch has started reading Leo's data when the update arrives.
        launch { state.update { "$it+star" } }
        runCurrent()
        assertEquals("ana", stored[ana])
        assertEquals("leo+star", stored[leo])
        assertEquals("leo+star", state.value.value)
    }

    @Test
    fun anUpdateBeforeTheFirstCollectIsNotUndoneByAReload() = runTest {
        val state = state()
        state.update { "$it+star" }
        runCurrent()
        assertEquals("ana+star", state.value.value)
        assertEquals("ana+star", stored[ana])
    }
}
