package com.goda87.ajedrez.lessons.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.di.ApplicationScope
import com.goda87.ajedrez.lessons.domain.LessonProgress
import com.goda87.ajedrez.lessons.domain.LessonProgressRepository
import com.goda87.ajedrez.logging.Logger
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Keys of the lessons feature, scoped per profile. */
internal object LessonKeys {
    const val PROGRESS = "lessons.progress"
    val all = listOf(PROGRESS)
}

@Serializable
internal data class StoredLessonProgressDto(val stars: Map<String, Int> = emptyMap())

/** The **active profile**'s stars, as JSON under its scoped key. Unreadable data is logged and starts over. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredLessonProgressRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val profiles: ProfileRepository,
    @ApplicationScope scope: CoroutineScope,
) : LessonProgressRepository {
    private val json = Json { ignoreUnknownKeys = true }

    /** Whose stars [progress] holds: reloading only on a real switch keeps what was saved meanwhile. */
    @Volatile
    private var owner: ProfileId? = profiles.activeProfileId.value
    private val _progress = MutableStateFlow(load(owner))
    override val progress: StateFlow<LessonProgress> = _progress.asStateFlow()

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

    override suspend fun save(progress: LessonProgress) {
        val owner = profiles.activeProfileId.value
        _progress.value = progress
        withContext(ioDispatcher + NonCancellable) {
            store.putString(
                owner.scopedKey(LessonKeys.PROGRESS),
                json.encodeToString(StoredLessonProgressDto(progress.stars)),
            )
        }
    }

    private fun load(owner: ProfileId?): LessonProgress {
        val stored = store.getString(owner.scopedKey(LessonKeys.PROGRESS)) ?: return LessonProgress()
        return try {
            LessonProgress(json.decodeFromString<StoredLessonProgressDto>(stored).stars)
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            logger.error(TAG, "Discarding unreadable lesson progress", error)
            LessonProgress()
        }
    }

    private companion object {
        const val TAG = "StoredLessonProgressRepository"
    }
}

/** A deleted profile's stars go with it; stars won before profiles existed go to the first one. */
@Inject
@ContributesIntoSet(AppScope::class)
internal class LessonsProfileData(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ProfileDataOwner {
    override suspend fun adoptUnownedData(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        LessonKeys.all.forEach { key ->
            store.getString(key)?.let { value ->
                store.putString(id.scopedKey(key), value)
                store.remove(key)
            }
        }
    }

    override suspend fun deleteDataOf(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        LessonKeys.all.forEach { store.remove(id.scopedKey(it)) }
    }
}
