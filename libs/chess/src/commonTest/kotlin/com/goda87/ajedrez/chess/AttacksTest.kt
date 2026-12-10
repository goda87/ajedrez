package com.goda87.ajedrez.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AttacksTest {
    private fun sq(name: String) = requireNotNull(Square.parse(name))

    private fun squares(vararg names: String) = names.map(::sq).toSet()

    @Test
    fun pawnsAttackDiagonallyForwardOnly() {
        val position = Position.fromFen("4k3/8/8/3p4/4P3/8/8/4K3 w - - 0 1")
        assertEquals(squares("d5", "f5"), position.attacks(sq("e4")).toSet())
        assertEquals(squares("c4", "e4"), position.attacks(sq("d5")).toSet())
        assertEquals(squares("b3"), Position.fromFen("4k3/8/8/8/8/8/P7/4K3 w - - 0 1").attacks(sq("a2")).toSet())
    }

    @Test
    fun knightsAndKingsJump() {
        assertEquals(squares("a3", "c3", "d2"), Position.START.attacks(sq("b1")).toSet())
        assertEquals(squares("d1", "d2", "e2", "f2", "f1"), Position.START.attacks(sq("e1")).toSet())
    }

    @Test
    fun slidersStopAtTheFirstPieceAndAttackIt() {
        val position = Position.fromFen("4k3/8/8/8/1p6/8/8/R2QK3 w - - 0 1")
        // The rook sees b1, c1 and its own queen on d1, and up the a-file.
        assertEquals(
            squares("b1", "c1", "d1", "a2", "a3", "a4", "a5", "a6", "a7", "a8"),
            position.attacks(sq("a1")).toSet(),
        )
        assertTrue(sq("b4") !in position.attacks(sq("d1")))
        assertTrue(sq("a4") in position.attacks(sq("d1")))
        assertEquals(emptyList(), position.attacks(sq("e4")))
    }

    @Test
    fun attackersOfASquareBySide() {
        // After 1. e4 e5 2. Nf3: the knight attacks e5, which the black queen does not defend yet.
        val position = listOf("e4", "e5", "Nf3").fold(Game.new()) { g, m -> g.playSan(m) }.position
        assertEquals(listOf(sq("f3")), position.attackers(sq("e5"), Side.WHITE))
        assertEquals(emptyList(), position.attackers(sq("e5"), Side.BLACK))
        assertEquals(squares("d8", "e8", "f8", "g8"), position.attackers(sq("e7"), Side.BLACK).toSet())
    }

    @Test
    fun aPinnedPieceStillAttacks() {
        // The e4 knight is pinned by the e8 rook against its king, yet it still attacks f6.
        val position = Position.fromFen("4r1k1/8/5p2/8/4N3/8/8/4K3 w - - 0 1")
        assertTrue(sq("f6") in position.attacks(sq("e4")))
        assertEquals(listOf(sq("e4")), position.attackers(sq("f6"), Side.WHITE))
    }

    @Test
    fun slidingDirections() {
        assertTrue(PieceType.ROOK.slidesAlong(0, 1))
        assertTrue(!PieceType.ROOK.slidesAlong(1, 1))
        assertTrue(PieceType.BISHOP.slidesAlong(-1, 1))
        assertTrue(PieceType.QUEEN.slidesAlong(1, 0))
        assertTrue(!PieceType.KNIGHT.slidesAlong(1, 0))
        assertEquals(8, SLIDING_DIRECTIONS.size)
    }

    @Test
    fun castlingRightsPerSide() {
        assertTrue(Position.START.hasCastlingRights(Side.WHITE))
        val afterKingMove = listOf("e4", "e5", "Ke2").fold(Game.new()) { g, m -> g.playSan(m) }.position
        assertTrue(!afterKingMove.hasCastlingRights(Side.WHITE))
        assertTrue(afterKingMove.hasCastlingRights(Side.BLACK))
        assertTrue(!Position.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1").hasCastlingRights(Side.BLACK))
    }
}
