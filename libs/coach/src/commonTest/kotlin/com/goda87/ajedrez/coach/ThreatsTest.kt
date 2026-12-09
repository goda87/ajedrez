package com.goda87.ajedrez.coach

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Piece
import com.goda87.ajedrez.chess.PieceType
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import kotlin.test.Test
import kotlin.test.assertEquals

class ThreatsTest {
    private fun sq(name: String) = requireNotNull(Square.parse(name))

    private fun after(vararg san: String) = san.fold(Game.new()) { g, m -> g.playSan(m) }.position

    @Test
    fun anUndefendedPieceTheOpponentAttacksIsAThreatOnOurTurn() {
        // 1. e4 d5: white to move, the e4 pawn is attacked by d5 and undefended.
        assertEquals(
            listOf(Threat(sq("d5"), sq("e4"), Piece(Side.WHITE, PieceType.PAWN))),
            Threats.against(after("e4", "d5"), Side.WHITE),
        )
    }

    @Test
    fun aKnightAttackedByAPawnIsAThreatEvenIfDefended() {
        // 1. Nc3 d5 2. Nf3 d4: white to move, the defended c3 knight is attacked by a pawn.
        val threats = Threats.against(after("Nc3", "d5", "Nf3", "d4"), Side.WHITE)
        assertEquals(listOf(sq("c3")), threats.map { it.square })
    }

    @Test
    fun theSideNotToMoveCanBeAskedToo() {
        // 1. e4 d5: black is not to move, yet nothing of black's is threatened (e4xd5 is met by Qxd5).
        assertEquals(emptyList(), Threats.against(after("e4", "d5"), Side.BLACK))
    }

    @Test
    fun noThreatsAtTheStartOrInCheck() {
        assertEquals(emptyList(), Threats.against(Position.START, Side.WHITE))
        assertEquals(emptyList(), Threats.against(after("e4", "e5", "Qh5", "Nc6", "Qxf7+"), Side.BLACK))
    }
}
