package com.goda87.ajedrez.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WinProbabilityTest {
    @Test
    fun matchesLichessCurve() {
        assertEquals(50.0, WinProbability.ofCentipawns(0), 1e-9)
        // Lichess: +100 cp ≈ 59.1 %, +300 cp ≈ 75.1 %.
        assertEquals(59.1, WinProbability.ofCentipawns(100), 0.1)
        assertEquals(75.1, WinProbability.ofCentipawns(300), 0.1)
        assertEquals(100.0 - WinProbability.ofCentipawns(300), WinProbability.ofCentipawns(-300), 1e-9)
    }

    @Test
    fun clampsAndHandlesMates() {
        assertEquals(WinProbability.ofCentipawns(1000), WinProbability.ofCentipawns(5000), 1e-9)
        assertTrue(WinProbability.ofCentipawns(1000) < 100.0)
        assertEquals(100.0, WinProbability.of(EngineScore.Mate(3)))
        assertEquals(0.0, WinProbability.of(EngineScore.Mate(-1)))
    }
}
