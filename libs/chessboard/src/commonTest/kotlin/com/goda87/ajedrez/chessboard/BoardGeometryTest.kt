package com.goda87.ajedrez.chessboard

import androidx.compose.ui.geometry.Offset
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.Square
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BoardGeometryTest {
    private val a1 = Square.of(0, 0)
    private val h8 = Square.of(7, 7)
    private val e2 = Square.of(4, 1)

    @Test
    fun whiteOrientationPutsA1BottomLeft() {
        val g = BoardGeometry(squareSize = 10f, orientation = Side.WHITE)
        assertEquals(Offset(0f, 70f), g.topLeft(a1))
        assertEquals(Offset(70f, 0f), g.topLeft(h8))
        assertEquals(Offset(45f, 65f), g.center(e2))
    }

    @Test
    fun blackOrientationFlipsTheBoard() {
        val g = BoardGeometry(squareSize = 10f, orientation = Side.BLACK)
        assertEquals(Offset(70f, 0f), g.topLeft(a1))
        assertEquals(Offset(0f, 70f), g.topLeft(h8))
    }

    @Test
    fun squareAtIsTheInverseOfTopLeft() {
        for (orientation in Side.entries) {
            val g = BoardGeometry(squareSize = 10f, orientation = orientation)
            Square.ALL.forEach { square -> assertEquals(square, g.squareAt(g.center(square))) }
        }
    }

    @Test
    fun squareAtOutsideTheBoardIsNull() {
        val g = BoardGeometry(squareSize = 10f, orientation = Side.WHITE)
        assertNull(g.squareAt(Offset(-1f, 5f)))
        assertNull(g.squareAt(Offset(5f, 80f)))
        assertNull(BoardGeometry(squareSize = 0f, orientation = Side.WHITE).squareAt(Offset.Zero))
    }
}
