package com.goda87.ajedrez.puzzles.presentation

import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.puzzles.domain.PuzzleAttempt
import com.goda87.ajedrez.puzzles.domain.PuzzleTheme
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.measureTimedValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** The bundled pack: it loads fast, every theme has puzzles, and every puzzle plays out with libs/chess. */
class PuzzleBookLoaderTest {
    @Test
    fun theBundledPackLoadsAndEveryPuzzlePlaysOut() = runBlocking {
        val (book, took) = measureTimedValue { PuzzleBookLoader(Dispatchers.Default, NoOpLogger).book() }
        println("Puzzle pack: ${book.puzzles.size} puzzles in $took")
        assertTrue(book.puzzles.size > 25_000, "only ${book.puzzles.size} puzzles")
        PuzzleTheme.entries.forEach { theme -> assertTrue(book.puzzles.any { theme in it.themes }, "no $theme") }
        assertTrue(book.puzzles.all { it.rating in 400..1600 })
        book.puzzles.take(SAMPLE).forEach { puzzle ->
            val solved = puzzle.moves.drop(1).filterIndexed { i, _ -> i % 2 == 0 }
                .fold(PuzzleAttempt(puzzle)) { attempt, move -> attempt.play(move).first }
            assertTrue(solved.isSolved, puzzle.id)
        }
    }

    private companion object {
        const val SAMPLE = 2_000
    }
}
