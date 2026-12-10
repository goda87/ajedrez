package com.goda87.ajedrez.puzzles.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.di.ApplicationScope
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.profiles.domain.ProfileDataOwner
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.puzzles.domain.DailyPuzzle
import com.goda87.ajedrez.puzzles.domain.PuzzleProgress
import com.goda87.ajedrez.puzzles.domain.PuzzleProgressRepository
import com.goda87.ajedrez.puzzles.domain.PuzzleRating
import com.goda87.ajedrez.puzzles.domain.Today
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Keys of the puzzles feature, scoped per profile. */
internal object PuzzleKeys {
    const val PROGRESS = "puzzles.progress"
    val all = listOf(PROGRESS)
}

/** Dates are ISO strings (`2026-12-10`). */
@Serializable
internal data class StoredPuzzleProgressDto(
    val rating: Double = PuzzleRating.START,
    val deviation: Double = PuzzleRating.START_DEVIATION,
    val recent: List<String> = emptyList(),
    val solved: Int = 0,
    val bestStreak: Int = 0,
    val dailyDate: String? = null,
    val dailyId: String? = null,
    val dailySolved: Boolean = false,
)

/**
 * The **active profile**'s puzzle progress, as JSON under its scoped key; read when the profile becomes active and
 * written through. Unreadable data is logged and starts over.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredPuzzleProgressRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val profiles: ProfileRepository,
    @ApplicationScope scope: CoroutineScope,
) : PuzzleProgressRepository {
    private val json = Json { ignoreUnknownKeys = true }

    /** Whose progress [progress] holds: reloading only on a real switch keeps what was saved meanwhile. */
    @Volatile
    private var owner: ProfileId? = profiles.activeProfileId.value
    private val _progress = MutableStateFlow(load(owner))
    override val progress: StateFlow<PuzzleProgress> = _progress.asStateFlow()

    init {
        scope.launch {
            profiles.activeProfileId.collect { id ->
                if (id != owner) {
                    owner = id
                    _progress.value = withContext(ioDispatcher) { load(id) }
                }
            }
        }
    }

    override suspend fun save(progress: PuzzleProgress) {
        val owner = profiles.activeProfileId.value
        _progress.value = progress
        withContext(ioDispatcher + NonCancellable) {
            store.putString(owner.scopedKey(PuzzleKeys.PROGRESS), json.encodeToString(progress.toDto()))
        }
    }

    private fun load(owner: ProfileId?): PuzzleProgress {
        val stored = store.getString(owner.scopedKey(PuzzleKeys.PROGRESS)) ?: return PuzzleProgress()
        return try {
            json.decodeFromString<StoredPuzzleProgressDto>(stored).toProgress()
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            logger.error(TAG, "Discarding unreadable puzzle progress", error)
            PuzzleProgress()
        }
    }

    private companion object {
        const val TAG = "StoredPuzzleProgressRepository"
    }
}

private fun PuzzleProgress.toDto() = StoredPuzzleProgressDto(
    rating = rating.rating,
    deviation = rating.deviation,
    recent = recent,
    solved = solved,
    bestStreak = bestStreak,
    dailyDate = daily?.date?.toString(),
    dailyId = daily?.puzzleId,
    dailySolved = daily?.solved ?: false,
)

private fun StoredPuzzleProgressDto.toProgress() = PuzzleProgress(
    rating = PuzzleRating(rating, deviation),
    recent = recent,
    solved = solved,
    bestStreak = bestStreak,
    daily = if (dailyDate != null && dailyId != null) {
        DailyPuzzle(LocalDate.parse(dailyDate), dailyId, dailySolved)
    } else {
        null
    },
)

/** A deleted profile's puzzles go with it; progress made before profiles existed goes to the first one. */
@Inject
@ContributesIntoSet(AppScope::class)
internal class PuzzlesProfileData(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ProfileDataOwner {
    override suspend fun adoptUnownedData(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        PuzzleKeys.all.forEach { key ->
            store.getString(key)?.let { value ->
                store.putString(id.scopedKey(key), value)
                store.remove(key)
            }
        }
    }

    override suspend fun deleteDataOf(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        PuzzleKeys.all.forEach { store.remove(id.scopedKey(it)) }
    }
}

/** The device's date, in its time zone. */
@Inject
@ContributesBinding(AppScope::class)
internal class SystemToday : Today {
    override fun date(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
}
