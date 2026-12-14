package com.goda87.ajedrez.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PositionTest {
    @Test
    fun fenRoundTrips() {
        listOf(
            Position.START_FEN,
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
            "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
        ).forEach { assertEquals(it, Position.fromFen(it).fen) }
    }

    @Test
    fun fenWithoutCountersGetsDefaults() {
        assertEquals("8/8/8/8/8/8/8/K6k w - - 0 1", Position.fromFen("8/8/8/8/8/8/8/K6k w - -").fen)
    }

    @Test
    fun rejectsInvalidFens() {
        listOf(
            "",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP w KQkq - 0 1",
            "rnbqkbnr/pppppppp/9/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR x KQkq - 0 1",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQ1BNR w kq - 0 1",
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq e4 0 1",
            "P3k3/8/8/8/8/8/8/4K3 w - - 0 1",
            // White to move while the black king is already in check: impossible.
            "4k3/8/8/8/8/8/8/4R1K1 w - - 0 1",
            // Castling rights without the rook (h1) or the king (e8) on its starting square.
            "4k3/8/8/8/8/8/8/R3K3 w K - 0 1",
            "r6r/4k3/8/8/8/8/8/4K3 w kq - 0 1",
            // En passant on the wrong rank for the side to move, and with no pawn that just moved.
            "4k3/8/8/3pP3/8/8/8/4K3 w - d3 0 1",
            "4k3/8/8/4P3/8/8/8/4K3 w - d6 0 1",
        ).forEach { fen -> assertFailsWith<InvalidFenException>(fen) { Position.fromFen(fen) } }
    }

    @Test
    fun legalCastlingAndEnPassantFieldsAreAccepted() {
        Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        Position.fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1")
        Position.fromFen("4k3/8/8/8/3Pp3/8/8/4K3 b - d3 0 1")
        val afterDoublePush = Position.START.play(Move.parseUci("e2e4")!!)
        assertEquals(afterDoublePush, Position.fromFen(afterDoublePush.fen))
    }

    @Test
    fun startPositionBasics() {
        val p = Position.START
        assertEquals(Side.WHITE, p.sideToMove)
        assertEquals(Piece(Side.WHITE, PieceType.KING), p[Square.parse("e1")!!])
        assertNull(p[Square.parse("e4")!!])
        assertEquals(32, p.pieces.size)
        assertEquals(Square.parse("e8"), p.kingSquare(Side.BLACK))
        assertFalse(p.isCheck)
    }

    @Test
    fun playingAMoveProducesTheNextPosition() {
        val after = Position.START.play(Move.parseUci("e2e4")!!)
        assertEquals("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1", after.fen.replace(" e3 ", " - "))
        assertEquals(Side.BLACK, after.sideToMove)
        assertFailsWith<IllegalMoveException> { after.play(Move.parseUci("e2e4")!!) }
    }

    @Test
    fun detectsCheckmateAndStalemate() {
        val mate = Position.fromFen("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3")
        assertTrue(mate.isCheck)
        assertTrue(mate.isCheckmate)
        val stalemate = Position.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(stalemate.isStalemate)
        assertFalse(stalemate.isCheckmate)
    }

    @Test
    fun insufficientMaterial() {
        assertTrue(Position.fromFen("8/8/8/4k3/8/8/8/4K3 w - - 0 1").isInsufficientMaterial)
        assertTrue(Position.fromFen("8/8/8/4k3/8/8/8/4KN2 w - - 0 1").isInsufficientMaterial)
        assertTrue(Position.fromFen("8/8/8/4k3/8/8/8/4KB2 w - - 0 1").isInsufficientMaterial)
        // Bishops on same-coloured squares (f1 and c8 are both light).
        assertTrue(Position.fromFen("2b5/8/8/4k3/8/8/8/4KB2 w - - 0 1").isInsufficientMaterial)
        // Opposite-coloured bishops can still mate.
        assertFalse(Position.fromFen("1b6/8/8/4k3/8/8/8/4KB2 w - - 0 1").isInsufficientMaterial)
        assertFalse(Position.fromFen("8/8/8/4k3/8/8/4P3/4K3 w - - 0 1").isInsufficientMaterial)
        assertFalse(Position.fromFen("8/8/8/4k3/8/8/8/3NKN2 w - - 0 1").isInsufficientMaterial)
    }

    @Test
    fun captureAndCastlingHelpers() {
        val p = Position.fromFen("r3k2r/8/8/3pP3/8/8/8/R3K2R w KQkq d6 0 1")
        assertTrue(p.isCapture(Move.parseUci("e5d6")!!))
        assertTrue(p.isCastling(Move.parseUci("e1g1")!!))
        assertTrue(p.isCastling(Move.parseUci("e1c1")!!))
        assertFalse(p.isCastling(Move.parseUci("e1f1")!!))
    }

    @Test
    fun uciParsing() {
        assertEquals(Move(Square.parse("e7")!!, Square.parse("e8")!!, PieceType.QUEEN), Move.parseUci("e7e8q"))
        assertNull(Move.parseUci("e7e8k"))
        assertNull(Move.parseUci("e2e2"))
        assertNull(Move.parseUci("z9e4"))
        assertEquals("e7e8q", Move.parseUci("e7e8q")!!.uci)
    }

    @Test
    fun passingHandsTheMoveOverUnlessInCheck() {
        // After 1. e4 (en passant square e3), black passes: white moves again, without the en passant square.
        val afterE4 = Position.START.play(requireNotNull(Move.parseUci("e2e4")))
        val passed = requireNotNull(afterE4.passTurn())
        assertEquals(Side.WHITE, passed.sideToMove)
        assertEquals(null, passed.enPassantSquare)
        assertEquals(afterE4.pieces, passed.pieces)
        assertTrue(passed.isLegal(requireNotNull(Move.parseUci("d2d4"))))

        val inCheck = Position.fromFen("4k3/8/8/8/8/8/8/4R1K1 b - - 0 1")
        assertEquals(null, inCheck.passTurn())
    }
}
