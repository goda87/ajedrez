package com.goda87.ajedrez.parental

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.measureTime

/** The hash must cost enough to slow guessing, and little enough not to annoy (ADR-0008: ~200 ms on wasm). */
class PinCostTest {
    @Test
    fun hashingThePinTakesAFewTensOfMillisecondsOnTheJvm() {
        ParentalPin.derive("warm-up", ByteArray(16), ParentalPin.ITERATIONS)
        val took = measureTime { ParentalPin.derive("1234", ByteArray(16), ParentalPin.ITERATIONS) }
        println("PBKDF2 with ${ParentalPin.ITERATIONS} iterations: $took")
        assertTrue(took.inWholeMilliseconds < 2_000)
    }
}
