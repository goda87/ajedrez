package com.goda87.ajedrez.medals.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.di.ApplicationScope
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.medals.domain.DayChanges
import com.goda87.ajedrez.medals.domain.PracticeClock
import com.goda87.ajedrez.medals.domain.PracticeRepository
import com.goda87.ajedrez.profiles.domain.ProfileDataOwner
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.ProfileScopedState
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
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
 * The **active profile**'s practice days, as a JSON list of ISO dates under its scoped key. Every day is kept: the
 * best streak and the day medals are worked out from the whole list, so trimming it would take medals away (a day is
 * about 13 bytes, some 5 KB a year). Unreadable data is logged and starts over.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredPracticeRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    profiles: ProfileRepository,
    @ApplicationScope scope: CoroutineScope,
) : PracticeRepository {
    private val json = Json { ignoreUnknownKeys = true }

    private val state = ProfileScopedState(profiles, scope, ioDispatcher, ::load) { owner, days ->
        store.putString(owner.scopedKey(MedalKeys.PRACTICE), json.encodeToString(days.map { it.toString() }))
    }
    override val days: StateFlow<List<LocalDate>> = state.value

    override suspend fun record(day: LocalDate) {
        state.update { days -> (days + day).distinct().sorted() }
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

/**
 * The device's date, looked at once a minute: cheap, and right after the device sleeps or the time zone changes,
 * which a single wait until midnight would miss.
 */
@Inject
@ContributesBinding(AppScope::class)
internal class SystemDayChanges(private val clock: PracticeClock) : DayChanges {
    override fun days(): Flow<LocalDate> = flow {
        while (true) {
            emit(clock.today())
            delay(1.minutes)
        }
    }.distinctUntilChanged()
}
