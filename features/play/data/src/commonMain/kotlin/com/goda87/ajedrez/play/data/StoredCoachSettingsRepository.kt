package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.di.ApplicationScope
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.CoachSettingsRepository
import com.goda87.ajedrez.play.domain.CoachWarnings
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** [warnings] is a `CoachWarnings` name. */
@Serializable
internal data class StoredCoachSettingsDto(
    val enabled: Boolean,
    val warnings: String = CoachWarnings.BLUNDERS.name,
    val showThreats: Boolean = false,
)

/**
 * The **active profile**'s coach settings, as JSON under its scoped key. Until a profile saves its own, children get
 * the coach on and adults off (`CoachSettings.forChild` / `forAdult`); unreadable data falls back the same way.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredCoachSettingsRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val profiles: ProfileRepository,
    @ApplicationScope scope: CoroutineScope,
) : CoachSettingsRepository {
    private val json = Json { ignoreUnknownKeys = true }

    // The switch of profile and a save take turns (PHASE_LOG 2026-12-10_per-profile-writes): a reload that started
    // before a save must not undo it, and a save must not land under the profile that just became active.
    private val writing = Mutex()

    /**
     * Whose [settings] are on screen, switched under [writing] with them. A save goes there, not to whoever
     * `activeProfileId` names already: the switch to them may still be waiting for the lock.
     */
    @Volatile
    private var owner: ProfileId? = profiles.activeProfileId.value

    private val _settings = MutableStateFlow(load(owner))
    override val settings: StateFlow<CoachSettings> = _settings.asStateFlow()

    init {
        // The kind decides the default, so a renamed or re-kinded profile is followed too.
        scope.launch {
            combine(profiles.activeProfileId, profiles.profiles) { id, _ -> id }
                .collect { id ->
                    writing.withLock {
                        _settings.value = withContext(ioDispatcher) { load(id) }
                        owner = id
                    }
                }
        }
    }

    override suspend fun save(settings: CoachSettings) = withContext(NonCancellable) {
        writing.withLock {
            val owner = owner
            val dto = StoredCoachSettingsDto(settings.enabled, settings.warnings.name, settings.showThreats)
            // Stored before it is published: whoever reacts to the new value with settingsOf() must read it too.
            withContext(ioDispatcher) { store.putString(owner.scopedKey(PlayKeys.COACH), json.encodeToString(dto)) }
            _settings.value = settings
        }
    }

    override suspend fun settingsOf(profileId: String): CoachSettings =
        withContext(ioDispatcher) { load(ProfileId(profileId)) }

    private fun load(owner: ProfileId?): CoachSettings {
        val stored = store.getString(owner.scopedKey(PlayKeys.COACH)) ?: return defaultFor(owner)
        return try {
            val dto = json.decodeFromString<StoredCoachSettingsDto>(stored)
            CoachSettings(
                enabled = dto.enabled,
                warnings = CoachWarnings.entries.firstOrNull { it.name == dto.warnings } ?: CoachWarnings.BLUNDERS,
                showThreats = dto.showThreats,
            )
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            logger.error(TAG, "Discarding unreadable coach settings", error)
            defaultFor(owner)
        }
    }

    /** A deleted profile plays on as a guest would: without the coach. */
    private fun defaultFor(owner: ProfileId?): CoachSettings {
        val known = profiles.profiles.value
        val profile = known.firstOrNull { it.id == owner }
        return when {
            owner == null && known.isEmpty() -> CoachSettings.forChild
            profile == null -> CoachSettings.forAdult
            profile.kind == ProfileKind.ADULT -> CoachSettings.forAdult
            else -> CoachSettings.forChild
        }
    }

    private companion object {
        const val TAG = "StoredCoachSettingsRepository"
    }
}
