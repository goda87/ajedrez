package com.goda87.ajedrez.medals.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.di.ApplicationScope
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.medals.domain.PracticeClock
import com.goda87.ajedrez.medals.domain.PracticeRepository
import com.goda87.ajedrez.profiles.domain.ProfileDataOwner
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.scopedKey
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
import kotlinx.serialization.json.Json

/** Keys of the medals feature, scoped per profile. */
internal object MedalKeys {
    const val PRACTICE = "medals.practice"
    val all = listOf(PRACTICE)
}

/**
 * The **active profile**'s practice days, as a JSON list of ISO dates under its scoped key. Keeps the last
 * [MAX_DAYS] days, more than any streak shown needs. Unreadable data is logged and starts over.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredPracticeRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val profiles: ProfileRepository,
    @ApplicationScope scope: CoroutineScope,
) : PracticeRepository {
    private val json = Json { ignoreUnknownKeys = true }

    /** Whose days [days] holds: reloading only on a real switch keeps a day recorded meanwhile. */
    @Volatile
    private var owner: ProfileId? = profiles.activeProfileId.value
    private val _days = MutableStateFlow(load(owner))
    override val days: StateFlow<List<LocalDate>> = _days.asStateFlow()

    init {
        scope.launch {
            profiles.activeProfileId.collect { id ->
                if (id != owner) {
                    owner = id
                    _days.value = withContext(ioDispatcher) { load(id) }
                }
            }
        }
    }

    override suspend fun record(day: LocalDate) {
        val owner = profiles.activeProfileId.value
        val updated = (_days.value + day).distinct().sorted().takeLast(MAX_DAYS)
        _days.value = updated
        withContext(ioDispatcher + NonCancellable) {
            store.putString(owner.scopedKey(MedalKeys.PRACTICE), json.encodeToString(updated.map { it.toString() }))
        }
    }

    private fun load(owner: ProfileId?): List<LocalDate> {
        val stored = store.getString(owner.scopedKey(MedalKeys.PRACTICE)) ?: return emptyList()
        return try {
            json.decodeFromString<List<String>>(stored).map(LocalDate::parse).distinct().sorted()
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            logger.error(TAG, "Discarding unreadable practice days", error)
            emptyList()
        }
    }

    private companion object {
        const val TAG = "StoredPracticeRepository"
        const val MAX_DAYS = 400
    }
}

/** A deleted profile's practice days go with it; days from before profiles existed go to the first one. */
@Inject
@ContributesIntoSet(AppScope::class)
internal class MedalsProfileData(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ProfileDataOwner {
    override suspend fun adoptUnownedData(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        MedalKeys.all.forEach { key ->
            store.getString(key)?.let { value ->
                store.putString(id.scopedKey(key), value)
                store.remove(key)
            }
        }
    }

    override suspend fun deleteDataOf(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        MedalKeys.all.forEach { store.remove(id.scopedKey(it)) }
    }
}

/** The device's date, in its time zone. */
@Inject
@ContributesBinding(AppScope::class)
internal class SystemPracticeClock : PracticeClock {
    override fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
}
