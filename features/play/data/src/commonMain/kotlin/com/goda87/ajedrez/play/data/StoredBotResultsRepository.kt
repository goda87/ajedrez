package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.di.ApplicationScope
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.BotOutcome
import com.goda87.ajedrez.play.domain.BotRecord
import com.goda87.ajedrez.play.domain.BotResultsRepository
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Wins, draws and losses against one bot. */
@Serializable
internal data class StoredBotRecordDto(val wins: Int = 0, val draws: Int = 0, val losses: Int = 0)

/**
 * The **active profile**'s results against each bot, as a JSON map by bot id in the [KeyValueStore]. Follows the
 * active profile like `StoredLocalGameRepository`; unreadable data is logged and counts as no results.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredBotResultsRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    profiles: ProfileRepository,
    @ApplicationScope scope: CoroutineScope,
) : BotResultsRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val writing = Mutex()

    @Volatile
    private var profile: ProfileId? = profiles.activeProfileId.value

    private val _records = MutableStateFlow(load(profile))
    override val records: StateFlow<Map<String, BotRecord>> = _records.asStateFlow()

    init {
        scope.launch { profiles.activeProfileId.collect(::switchTo) }
    }

    override suspend fun record(botId: String, outcome: BotOutcome, replacing: BotOutcome?) {
        writing.withLock {
            val owner = profile
            val before = _records.value[botId] ?: BotRecord()
            val updated = _records.value + (botId to (replacing?.let { before - it } ?: before) + outcome)
            _records.value = updated
            val encoded = json.encodeToString(
                updated.mapValues { (_, r) ->
                    StoredBotRecordDto(r.wins, r.draws, r.losses)
                },
            )
            withContext(ioDispatcher + NonCancellable) { store.putString(owner.scopedKey(PlayKeys.BOTS), encoded) }
        }
    }

    private suspend fun switchTo(id: ProfileId?) = writing.withLock {
        // Read under the lock, like every per-profile repository (PHASE_LOG 2026-12-10_per-profile-writes).
        if (id == profile) return@withLock
        _records.value = withContext(ioDispatcher) { load(id) }
        profile = id
    }

    private fun load(owner: ProfileId?): Map<String, BotRecord> {
        val stored = store.getString(owner.scopedKey(PlayKeys.BOTS)) ?: return emptyMap()
        return try {
            json.decodeFromString<Map<String, StoredBotRecordDto>>(stored)
                .mapValues { (_, dto) -> BotRecord(dto.wins, dto.draws, dto.losses) }
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            logger.error(TAG, "Discarding unreadable bot results", error)
            emptyMap()
        }
    }

    private companion object {
        const val TAG = "StoredBotResultsRepository"
    }
}
