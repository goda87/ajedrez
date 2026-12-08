package com.goda87.ajedrez.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SanTest {
    private fun san(fen: String, uci: String) = Position.fromFen(fen).san(Move.parseUci(uci)!!)

    private fun parse(fen: String, san: String) = Position.fromFen(fen).parseSan(san).uci

    @Test
    fun basicMoves() {
        assertEquals("e4", Position.START.san(Move.parseUci("e2e4")!!))
        assertEquals("Nf3", Position.START.san(Move.parseUci("g1f3")!!))
    }

    @Test
    fun castling() {
        val fen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        assertEquals("O-O", san(fen, "e1g1"))
        assertEquals("O-O-O", san(fen, "e1c1"))
        assertEquals("e1g1", parse(fen, "O-O"))
        assertEquals("e1c1", parse(fen, "0-0-0"))
    }

    @Test
    fun enPassantAndPawnCaptures() {
        val fen = "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1"
        assertEquals("exd6", san(fen, "e5d6"))
        assertEquals("e5d6", parse(fen, "exd6"))
    }

    @Test
    fun promotionWithCheckAndMate() {
        assertEquals("e8=Q+", san("2k5/4P3/8/8/8/8/8/4K3 w - - 0 1", "e7e8q"))
        // Back-rank mate by promotion.
        assertEquals("e8=Q#", san("6k1/4Pppp/8/8/8/8/8/4K3 w - - 0 1", "e7e8q"))
        assertEquals("e8=N", san("k7/4P3/8/8/8/8/8/4K3 w - - 0 1", "e7e8n"))
        assertEquals("e7e8q", parse("k7/4P3/8/8/8/8/8/4K3 w - - 0 1", "e8Q"))
        assertEquals("e7e8n", parse("k7/4P3/8/8/8/8/8/4K3 w - - 0 1", "e8=N"))
    }

    @Test
    fun checkmateSuffix() {
        // Scholar's mate.
        assertEquals("Qxf7#", san("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4", "h5f7"))
    }

    @Test
    fun disambiguation() {
        // Knights on b1 and f3 can both reach d2.
        assertEquals("Nbd2", san("4k3/8/8/8/8/5N2/8/1N2K3 w - - 0 1", "b1d2"))
        // Rooks on a1 and a5 can both reach a3.
        assertEquals("R1a3", san("4k3/8/8/R7/8/8/8/R3K3 w - - 0 1", "a1a3"))
        // Queens on h4, e4 and h1 all reach e1: needs the full square.
        assertEquals("Qh4e1", san("1k6/8/8/8/4Q2Q/8/8/K6Q w - - 0 1", "h4e1"))
    }

    @Test
    fun lenientParsing() {
        assertEquals("g1f3", parse(Position.START_FEN, "Ngf3"))
        assertEquals("g1f3", parse(Position.START_FEN, "Nf3+"))
        assertEquals("e2e4", parse(Position.START_FEN, "e4!?"))
        assertFailsWith<IllegalMoveException> { Position.START.parseSan("e5") }
        assertFailsWith<IllegalMoveException> { Position.START.parseSan("Qh5") }
    }

    @Test
    fun everyLegalMoveRoundTripsThroughSan() {
        listOf(
            Position.START_FEN,
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
            "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
        ).forEach { fen ->
            val position = Position.fromFen(fen)
            position.legalMoves.forEach { move -> assertEquals(move, position.parseSan(position.san(move)), fen) }
        }
    }
}
