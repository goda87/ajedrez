package com.goda87.ajedrez.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PgnTest {
    @Test
    fun writesSevenTagRosterAndMovetext() {
        val game = listOf("e4", "e5", "Qh5", "Nc6", "Bc4", "Nf6", "Qxf7#").fold(Game.new()) { g, m -> g.playSan(m) }
        val pgn = game.toPgn(mapOf("White" to "Papá", "Black" to "Hijo"))
        assertTrue(pgn.startsWith("[Event \"?\"]\n[Site \"?\"]"), pgn)
        assertTrue("[White \"Papá\"]" in pgn)
        assertTrue("[Result \"1-0\"]" in pgn)
        assertTrue(pgn.trimEnd().endsWith("1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7# 1-0"), pgn)
    }

    @Test
    fun roundTrips() {
        val game = listOf("d4", "d5", "c4", "e6", "Nc3", "Nf6").fold(Game.new()) { g, m -> g.playSan(m) }
        assertEquals(game, Game.fromPgn(game.toPgn()))
    }

    @Test
    fun customStartPositionUsesFenTagAndBlackMoveNumbers() {
        val start = Position.fromFen("4k3/8/8/8/8/8/4P3/4K3 b - - 0 30")
        val game = Game.new(start).playSan("Kd7").playSan("e4")
        val pgn = game.toPgn()
        assertTrue("[SetUp \"1\"]" in pgn && "[FEN \"${start.fen}\"]" in pgn, pgn)
        assertTrue("30... Kd7 31. e4 *" in pgn, pgn)
        assertEquals(game, Game.fromPgn(pgn))
    }

    @Test
    fun readsCommentsVariationsAndNags() {
        val pgn =
            """
            [Event "Club"]
            [Result "0-1"]

            1.e4 {best by test} e5 (1... c5 2. Nf3) 2. Nf3 ${'$'}1 Nc6 ; a comment
            3. Bb5 a6 0-1
            """.trimIndent()
        val game = Game.fromPgn(pgn)
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6"), game.sanMoves)
        assertEquals(Side.BLACK, game.result?.winner)
    }
}
