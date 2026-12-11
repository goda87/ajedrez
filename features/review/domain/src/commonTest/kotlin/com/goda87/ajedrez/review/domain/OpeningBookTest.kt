package com.goda87.ajedrez.review.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class OpeningBookTest {
    private val tsv =
        """
        eco	name	pgn
        B20	Sicilian Defense	1. e4 c5
        B27	Sicilian Defense: Hyperaccelerated Dragon	1. e4 c5 2. Nf3 g6
        C20	King's Pawn Game	1. e4 e5
        C44	King's Pawn Game: Tayler Opening	1. e4 e5 2. Nf3 Nc6 3. Be2
        C50	Italian Game	1. e4 e5 2. Nf3 Nc6 3. Bc4
        A00	Broken Line	1. e4 Zz9
        D06	Queen's Gambit	1. d4 d5 2. c4
        """.trimIndent()
    private val book = OpeningBook.parse(tsv)

    private fun play(vararg sans: String) = sans.fold(Game.new()) { g, san -> g.playSan(san) }

    @Test
    fun namesTheDeepestKnownPosition() {
        assertEquals(Opening("C50", "Italian Game"), book.openingOf(play("e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5", "d3")))
        assertEquals(Opening("B20", "Sicilian Defense"), book.openingOf(play("e4", "c5", "Nc3")))
    }

    @Test
    fun findsTranspositions() {
        // Queen's Gambit reached through 1. c4 d5 2. d4.
        assertEquals(Opening("D06", "Queen's Gambit"), book.openingOf(play("c4", "d5", "d4")))
    }

    @Test
    fun unknownStartsAndOtherPositionsHaveNoName() {
        assertNull(book.openingOf(play("a3", "h6")))
        assertNull(book.openingOf(Game.new(Position.fromFen("4k3/8/8/8/8/8/8/4K2R w K - 0 1"))))
        assertNull(OpeningBook.EMPTY.openingOf(play("e4", "c5")))
    }

    @Test
    fun skipsBrokenLinesAndTheHeader() {
        assertEquals(6, book.size)
    }

    @Test
    fun parsingInSlicesGivesTheSameBook() = runTest {
        // Many lines, so the parse lets other coroutines run several times on the way.
        val long = tsv + "\n" + List(200) { "C20\tKing's Pawn Game\t1. e4 e5" }.joinToString("\n")
        val sliced = OpeningBook.parseYielding(long)
        assertEquals(book.size, sliced.size)
        assertEquals(Opening("C50", "Italian Game"), sliced.openingOf(play("e4", "e5", "Nf3", "Nc6", "Bc4")))
    }
}
