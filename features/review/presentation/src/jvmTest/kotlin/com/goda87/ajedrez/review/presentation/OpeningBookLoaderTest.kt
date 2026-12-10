package com.goda87.ajedrez.review.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.logging.NoOpLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTimedValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** The bundled Lichess data set: it loads, and it names common openings and their transpositions. */
class OpeningBookLoaderTest {
    private fun play(vararg sans: String) = sans.fold(Game.new()) { g, san -> g.playSan(san) }

    @Test
    fun namesCommonOpeningsFromTheBundledDataSet() = runBlocking {
        val (book, took) = measureTimedValue { OpeningBookLoader(Dispatchers.Default, NoOpLogger).book() }
        println("Opening book: ${book.size} positions in $took")
        assertTrue(book.size > 3000, "only ${book.size} positions")
        assertEquals("Italian Game", book.openingOf(play("e4", "e5", "Nf3", "Nc6", "Bc4", "Qe7"))?.name)
        assertEquals("C50", book.openingOf(play("e4", "e5", "Nf3", "Nc6", "Bc4", "Qe7"))?.eco)
        assertEquals(
            "Sicilian Defense: Najdorf Variation",
            book.openingOf(play("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6"))?.name,
        )
        // 1. d4 d5 2. c4 e6 and 1. c4 e6 2. d4 d5 are the same Queen's Gambit Declined.
        assertEquals(
            book.openingOf(play("d4", "d5", "c4", "e6")),
            book.openingOf(play("c4", "e6", "d4", "d5")),
        )
        assertTrue(book.openingOf(play("c4", "e6", "d4", "d5"))?.name.orEmpty().startsWith("Queen's Gambit Declined"))
    }
}
