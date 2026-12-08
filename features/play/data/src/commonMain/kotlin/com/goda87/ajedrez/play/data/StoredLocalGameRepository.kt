package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.LocalGameRepository
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * The current game and the archive as JSON in the [KeyValueStore]. The current game is read once at start-up
 * and then kept in memory; every change is written through. Corrupt data is logged and replaced by a new game
 * instead of crashing the app.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredLocalGameRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : LocalGameRepository {
    private val json = Json { ignoreUnknownKeys = true }

    private val _current = MutableStateFlow(loadCurrent())
    override val current: StateFlow<LocalGame> = _current.asStateFlow()

    override suspend fun save(game: LocalGame) {
        _current.value = game
        val encoded = json.encodeToString(game.toDto())
        // The in-memory value is already visible, so the disk must follow even if the caller is cancelled now
        // (the play screen collects `current` with collectLatest, which cancels the very coroutine that saved).
        withContext(ioDispatcher + NonCancellable) { store.putString(KEY_CURRENT, encoded) }
    }

    override suspend fun archived(): List<Game> = withContext(ioDispatcher) {
        readArchive().mapNotNull { dto -> decodeOrNull("archived game") { dto.toGame() } }
    }

    override suspend fun archive(game: Game) {
        withContext(ioDispatcher + NonCancellable) {
            val updated = (listOf(game.toDto()) + readArchive()).take(MAX_ARCHIVED)
            store.putString(KEY_ARCHIVE, json.encodeToString(updated))
        }
    }

    private fun loadCurrent(): LocalGame {
        val stored = store.getString(KEY_CURRENT) ?: return LocalGame()
        return decodeOrNull("current game") {
            json.decodeFromString<StoredLocalGameDto>(stored).toLocalGame()
        } ?: LocalGame()
    }

    private fun readArchive(): List<StoredGameDto> {
        val stored = store.getString(KEY_ARCHIVE) ?: return emptyList()
        return decodeOrNull("archive") { json.decodeFromString<List<StoredGameDto>>(stored) }.orEmpty()
    }

    private inline fun <T> decodeOrNull(what: String, decode: () -> T): T? = try {
        decode()
    } catch (
        @Suppress("TooGenericExceptionCaught") error: Exception,
    ) {
        // Serialization and illegal-move errors alike: stored data from an older or broken version.
        logger.error(TAG, "Discarding unreadable $what", error)
        null
    }

    private companion object {
        const val TAG = "StoredLocalGameRepository"
        const val KEY_CURRENT = "play.current"
        const val KEY_ARCHIVE = "play.archive"
        const val MAX_ARCHIVED = 50
    }
}
