package com.goda87.ajedrez.review.presentation

import com.goda87.ajedrez.coroutines.DefaultDispatcher
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.review.domain.OpeningBook
import com.goda87.ajedrez.review.presentation.resources.Res
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * The opening names, read from the bundled Lichess data set (`files/openings.tsv`, CC0) the first time a review
 * needs them, then kept for the app's life. Lives here because the file is a Compose resource of this module.
 */
@Inject
@SingleIn(AppScope::class)
internal class OpeningBookLoader(
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    private val logger: Logger,
) {
    private val mutex = Mutex()
    private var book: OpeningBook? = null

    /**
     * An empty book if the file cannot be read: a review without the opening's name is still a review. Only a book
     * that loaded is kept, so the next review tries again.
     */
    @OptIn(ExperimentalResourceApi::class)
    suspend fun book(): OpeningBook = mutex.withLock {
        book ?: try {
            withContext(dispatcher) {
                OpeningBook.parseYielding(Res.readBytes(OPENINGS).decodeToString())
            }.also { book = it }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            logger.error(TAG, "Could not read the opening names", error)
            OpeningBook.EMPTY
        }
    }

    private companion object {
        const val TAG = "OpeningBookLoader"
        const val OPENINGS = "files/openings.tsv"
    }
}
