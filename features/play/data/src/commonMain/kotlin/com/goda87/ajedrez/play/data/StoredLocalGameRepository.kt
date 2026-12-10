package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.di.ApplicationScope
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.ArchivedGame
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.LocalGameRepository
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * The current game and the archive of the **active profile** (a two-player game is also archived for the other
 * player's profile), as JSON in the [KeyValueStore] under keys scoped
 * to that profile. The current game is read when the profile becomes active and then kept in memory; every change
 * is written through. Corrupt data is logged and replaced by a new game instead of crashing the app.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredLocalGameRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val profiles: ProfileRepository,
    @ApplicationScope scope: CoroutineScope,
) : LocalGameRepository {
    private val json = Json { ignoreUnknownKeys = true }

    /** Archiving is read-modify-write, of up to two profiles' archives. */
    private val archiveMutex = Mutex()

    /** Whose game [current] is. Read and written together with it, on whichever thread saves or switches. */
    @Volatile
    private var profile: ProfileId? = profiles.activeProfileId.value

    private val _current = MutableStateFlow(loadCurrent(profile))
    override val current: StateFlow<LocalGame> = _current.asStateFlow()

    init {
        scope.launch { profiles.activeProfileId.collect(::switchTo) }
    }

    override suspend fun save(game: LocalGame) {
        // Captured with the in-memory update: a switch of profile right after cannot send this game to the next one.
        val owner = profile
        _current.value = game
        val encoded = json.encodeToString(game.toDto())
        // The in-memory value is already visible, so the disk must follow even if the caller is cancelled now
        // (the play screen collects `current` with collectLatest, which cancels the very coroutine that saved).
        withContext(ioDispatcher + NonCancellable) { store.putString(owner.scopedKey(PlayKeys.CURRENT), encoded) }
    }

    override suspend fun archived(): List<ArchivedGame> = withContext(ioDispatcher) {
        readArchive(profile).mapNotNull { dto -> decodeOrNull("archived game") { dto.toArchivedGame() } }
    }

    override suspend fun archive(game: ArchivedGame) {
        val owner = profile
        // Only profiles that still exist: writing under a deleted one would leave data nobody can ever delete.
        val existing = profiles.profiles.value.mapTo(mutableSetOf()) { it.id.value }
        val players = game.players.profiles.filter { it in existing }.map(::ProfileId)
        val owners = (listOf(owner) + players).distinct()
        val dto = game.toDto()
        withContext(ioDispatcher + NonCancellable) {
            archiveMutex.withLock {
                owners.forEach { id ->
                    val updated = (listOf(dto) + readArchive(id)).take(MAX_ARCHIVED)
                    store.putString(id.scopedKey(PlayKeys.ARCHIVE), json.encodeToString(updated))
                }
            }
        }
    }

    private suspend fun switchTo(id: ProfileId?) {
        if (id == profile) return
        val game = withContext(ioDispatcher) { loadCurrent(id) }
        profile = id
        _current.value = game
    }

    private fun loadCurrent(owner: ProfileId?): LocalGame {
        val stored = store.getString(owner.scopedKey(PlayKeys.CURRENT)) ?: return LocalGame()
        return decodeOrNull("current game") {
            json.decodeFromString<StoredLocalGameDto>(stored).toLocalGame()
        } ?: LocalGame()
    }

    private fun readArchive(owner: ProfileId?): List<StoredGameDto> {
        val stored = store.getString(owner.scopedKey(PlayKeys.ARCHIVE)) ?: return emptyList()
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
        const val MAX_ARCHIVED = 50
    }
}
