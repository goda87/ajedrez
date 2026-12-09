package com.goda87.ajedrez.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameTest {
    private fun Game.play(vararg san: String): Game = san.fold(this) { game, m -> game.playSan(m) }

    @Test
    fun foolsMateEndsInCheckmate() {
        val game = Game.new().play("f3", "e5", "g4", "Qh4#")
        assertEquals(GameResult.Checkmate(Side.BLACK), game.result)
        assertEquals(listOf("f3", "e5", "g4", "Qh4#"), game.sanMoves)
        assertFailsWith<IllegalStateException> { game.playSan("a3") }
    }

    @Test
    fun undoRemovesTheLastMoveAndTheResult() {
        val mated = Game.new().play("f3", "e5", "g4", "Qh4#")
        val undone = mated.undo()
        assertNull(undone.result)
        assertEquals(3, undone.moves.size)
        assertEquals(Game.new(), Game.new().undo())
    }

    @Test
    fun undoAfterResignationOnlyReopensTheGame() {
        val resigned = Game.new().play("e4").resign(Side.BLACK)
        val reopened = resigned.undo()
        assertNull(reopened.result)
        assertEquals(listOf("e4"), reopened.sanMoves)
    }

    @Test
    fun threefoldRepetitionIsAutomatic() {
        val shuffle = arrayOf("Nf3", "Nf6", "Ng1", "Ng8")
        val twice = Game.new().play(*shuffle)
        assertNull(twice.result)
        assertEquals(GameResult.ThreefoldRepetition, twice.play(*shuffle).result)
    }

    @Test
    fun fiftyMoveRuleIsAutomatic() {
        val game = Game.new(Position.fromFen("4k3/8/8/8/8/8/8/R3K3 w - - 99 80")).play("Ra2")
        assertEquals(GameResult.FiftyMoveRule, game.result)
    }

    @Test
    fun checkmateWinsOverFiftyMoveRule() {
        val game = Game.new(Position.fromFen("k7/8/1K6/8/8/8/8/7R w - - 99 80")).play("Rh8#")
        assertEquals(GameResult.Checkmate(Side.WHITE), game.result)
    }

    @Test
    fun stalemateAndInsufficientMaterial() {
        val stalemate = Game.new(Position.fromFen("7k/8/6K1/5Q2/8/8/8/8 w - - 0 1")).play("Qf7")
        assertEquals(GameResult.Stalemate, stalemate.result)
        assertEquals(
            GameResult.InsufficientMaterial,
            Game.new(Position.fromFen("4k3/8/8/8/8/8/3q4/4K3 w - - 0 1")).play("Kxd2").result,
        )
    }

    @Test
    fun manualEndings() {
        assertEquals(GameResult.Resignation(Side.BLACK), Game.new().resign(Side.WHITE).result)
        assertEquals(GameResult.Agreement, Game.new().play("e4").agreeDraw().result)
        assertEquals(GameResult.Timeout(Side.WHITE), Game.new().timeout(Side.BLACK).result)
        assertTrue(Game.new().resign(Side.WHITE).isOver)
    }

    @Test
    fun rebuildsFromUci() {
        val game = Game.fromUci(Position.START_FEN, listOf("e2e4", "e7e5", "g1f3"))
        assertEquals(listOf("e4", "e5", "Nf3"), game.sanMoves)
        val resigned = Game.fromUci(Position.START_FEN, listOf("e2e4"), GameResult.Resignation(Side.WHITE))
        assertEquals(GameResult.Resignation(Side.WHITE), resigned.result)
    }
}
