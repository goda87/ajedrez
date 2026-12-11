package com.goda87.ajedrez.parental

import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class ParentalGateTest {
    private val store = InMemoryKeyValueStore()
    private var now = Instant.fromEpochSeconds(1_800_000_000)
    private var resets = 0

    private fun TestScope.pin() = ParentalPin(store, { now }, StandardTestDispatcher(testScheduler))

    private fun TestScope.gate(pin: ParentalPin = pin(), online: OnlineAccess = OnlineAccess(store)) =
        ParentalGateController(pin, online, setOf(ParentalResetListener { resets++ }))

    @Test
    fun onlyASaltedHashIsKept() = runTest {
        pin().set("4321")
        val stored = store.getString(Keys.PIN).orEmpty()
        assertFalse("4321" in stored)
        assertEquals(PinCheck.Right, pin().check("4321"))
        assertIs<PinCheck.Wrong>(pin().check("1234"))
        assertTrue(pin().isSet.value)
    }

    @Test
    fun wrongTriesLockTheGateForLongerAndLonger() = runTest {
        val pin = pin()
        pin.set("2468")
        repeat(4) { assertEquals(PinCheck.Wrong(4 - it), pin.check("0000")) }
        assertEquals(PinCheck.Locked(now + 30.seconds), pin.check("0000"))
        assertIs<PinCheck.Locked>(pin.check("2468"), "even the right PIN waits")
        now += 31.seconds
        assertEquals(PinCheck.Locked(now + 2.minutes), pin.check("0000"))
        now += 3.minutes
        assertEquals(PinCheck.Right, pin.check("2468"))
        assertEquals(PinCheck.Wrong(4), pin.check("0000"), "a right PIN starts the count again")
    }

    @Test
    fun quickWrongTriesAreAllCounted() = runTest {
        val pin = pin()
        pin.set("2468")
        val tries = List(ParentalPin.FREE_TRIES) { async { pin.check("0000") } }.map { it.await() }
        assertEquals(PinCheck.Locked(now + 30.seconds), tries.last())
        assertIs<PinCheck.Locked>(pin.check("2468"))
    }

    @Test
    fun theFirstUnlockCreatesThePin() = runTest {
        val gate = gate()
        val unlocked = async { gate.requestUnlock(UnlockReason.ONLINE_SETTING) }
        runCurrent()
        assertEquals(PinMode.CREATE, gate.request.value?.mode)
        gate.submit("12", "12")
        assertEquals(PinError.TooShort, gate.request.value?.error)
        gate.submit("1234", "1243")
        assertEquals(PinError.Mismatch, gate.request.value?.error)
        gate.submit("1234", "1234")
        assertTrue(unlocked.await())
        assertNull(gate.request.value)
        assertEquals(PinCheck.Right, pin().check("1234"))
    }

    @Test
    fun aWrongPinKeepsAskingAndCancellingSaysNo() = runTest {
        pin().set("1234")
        val gate = gate()
        val unlocked = async { gate.requestUnlock(UnlockReason.EXTERNAL_LINK) }
        runCurrent()
        assertEquals(PinMode.VERIFY, gate.request.value?.mode)
        gate.submit("9999")
        assertEquals(PinError.Wrong(4), gate.request.value?.error)
        gate.cancel()
        assertFalse(unlocked.await())
    }

    @Test
    fun forgettingThePinMakesTheAppStricter() = runTest {
        pin().set("1234")
        val online = OnlineAccess(store).apply { setOpen(true) }
        val gate = gate(online = online)
        val unlocked = async { gate.requestUnlock(UnlockReason.ONLINE_SETTING) }
        runCurrent()
        gate.forgot()
        assertEquals(true, gate.request.value?.confirmingReset)
        gate.keepPin()
        assertEquals(false, gate.request.value?.confirmingReset)
        gate.forgot()
        gate.confirmReset()
        assertFalse(unlocked.await())
        assertFalse(pin().isSet.value)
        assertFalse(online.isOpen.value)
        assertFalse(OnlineAccess(store).isOpen.value, "stored too")
        assertEquals(1, resets)
    }

    @Test
    fun changingThePinAsksForTheOldOneFirst() = runTest {
        pin().set("1234")
        val gate = gate()
        val changed = async { gate.changePin() }
        runCurrent()
        gate.submit("1234")
        runCurrent()
        assertEquals(PinMode.CREATE, gate.request.value?.mode)
        gate.submit("5678", "5678")
        assertTrue(changed.await())
        assertEquals(PinCheck.Right, pin().check("5678"))
    }

    @Test
    fun onlineIsClosedOnANewInstall() {
        assertFalse(OnlineAccess(InMemoryKeyValueStore()).isOpen.value)
    }
}
