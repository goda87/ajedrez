package com.goda87.ajedrez.engine

import com.goda87.ajedrez.engine.uci.UciInfo
import com.goda87.ajedrez.engine.uci.UciParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UciParserTest {
    @Test
    fun parsesAScoredInfoLine() {
        val line = "info depth 12 seldepth 18 multipv 2 score cp -35 nodes 1000 nps 9000 time 3 pv e7e5 g1f3 b8c6"
        assertEquals(UciInfo(12, 2, -35, null, false, listOf("e7e5", "g1f3", "b8c6")), UciParser.info(line))
    }

    @Test
    fun parsesMatesAndBounds() {
        val info = UciParser.info("info depth 9 score mate -2 lowerbound nodes 10 pv h7h8")
        assertEquals(-2, info?.mate)
        assertEquals(true, info?.upperOrLowerBound)
    }

    @Test
    fun ignoresLinesWithoutScore() {
        assertNull(UciParser.info("info string NNUE evaluation using nn-37f18f62d772.nnue"))
        assertNull(UciParser.info("info depth 3 currmove e2e4 currmovenumber 1"))
        assertNull(UciParser.info("bestmove e2e4"))
    }

    @Test
    fun parsesBestMove() {
        assertEquals("e2e4", UciParser.bestMove("bestmove e2e4 ponder e7e5"))
        assertEquals("(none)", UciParser.bestMove("bestmove (none)"))
    }
}
