package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ContentKeyTest {
    private fun play(vararg sans: String, from: Game = Game.new()) = sans.fold(from) { g, san -> g.playSan(san) }

    @Test
    fun theSameMovesGiveTheSameKeyWhateverTheEnding() {
        assertEquals(play("e4", "e5").contentKey, play("e4", "e5").contentKey)
        assertEquals(play("e4", "e5").contentKey, play("e4", "e5").resign(Side.WHITE).contentKey)
    }

    @Test
    fun otherMovesOrAnotherStartGiveAnotherKey() {
        assertNotEquals(play("e4", "e5").contentKey, play("e4", "c5").contentKey)
        assertNotEquals(play("e4").contentKey, play("e4", "e5").contentKey)
        val other = Game.new(Position.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"))
        assertNotEquals(Game.new().contentKey, other.contentKey)
    }
}
