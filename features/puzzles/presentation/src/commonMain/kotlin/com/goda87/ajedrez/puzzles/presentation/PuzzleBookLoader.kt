package com.goda87.ajedrez.puzzles.presentation

import com.goda87.ajedrez.coroutines.DefaultDispatcher
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.puzzles.domain.PuzzleBook
import com.goda87.ajedrez.puzzles.presentation.resources.Res
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.measureTimedValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi

/** Where the puzzles come from: the bundled pack in the app, a small book in tests. */
internal fun interface PuzzleBookSource {
    suspend fun book(): PuzzleBook
}

/**
 * The puzzle pack (`files/puzzles.tsv`, built by `tools/puzzle-pack` from the Lichess database, CC0), read the first
 * time the puzzles are opened, then kept for the app's life. Lives here because the file is a Compose resource.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class PuzzleBookLoader(
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : PuzzleBookSource {
    private val mutex = Mutex()
    private var book: PuzzleBook? = null

    /** An empty book if the file cannot be read; the screens then say the puzzles are not available. */
    @OptIn(ExperimentalResourceApi::class)
    override suspend fun book(): PuzzleBook = mutex.withLock {
        book ?: try {
            val (loaded, took) = measureTimedValue {
                val tsv = Res.readBytes(PUZZLES).decodeToString()
                withContext(dispatcher) { PuzzleBook.parse(tsv) }
            }
            logger.info(TAG, "Loaded ${loaded.puzzles.size} puzzles in $took")
            loaded
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            logger.error(TAG, "Could not read the puzzles", error)
            PuzzleBook.EMPTY
        }.also { book = it }
    }

    private companion object {
        const val TAG = "PuzzleBookLoader"
        const val PUZZLES = "files/puzzles.tsv"
    }
}
