package com.goda87.ajedrez.profiles.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.SaveProfileResult
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Profiles as JSON in the [KeyValueStore], read once at start-up and written through. Whether to ask "who is
 * playing?" is per run of the app and never stored.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredProfileRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
) : ProfileRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    /** Additions one at a time, from the nickname check to the new list: see [add]. */
    private val adding = Mutex()

    private val _profiles = MutableStateFlow(loadProfiles())
    override val profiles: StateFlow<List<PlayerProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow(
        store.getString(KEY_ACTIVE)?.let(::ProfileId).validIn(_profiles.value),
    )
    override val activeProfileId: StateFlow<ProfileId?> = _activeProfileId.asStateFlow()

    private val _askingWhoPlays = MutableStateFlow(_profiles.value.size > 1)
    override val askingWhoPlays: StateFlow<Boolean> = _askingWhoPlays.asStateFlow()

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun add(
        draft: ProfileDraft,
        problem: (List<PlayerProfile>) -> NicknameProblem?,
        beforeFirst: suspend (ProfileId) -> Unit,
    ): SaveProfileResult = withContext(NonCancellable) {
        adding.withLock {
            problem(_profiles.value)?.let { return@withLock SaveProfileResult.Invalid(it) }
            val profile = PlayerProfile(
                ProfileId(Uuid.random().toString()),
                draft.nickname,
                draft.avatar,
                draft.color,
                draft.kind,
            )
            if (_profiles.value.isEmpty()) beforeFirst(profile.id)
            edit { it + profile }
            SaveProfileResult.Saved(profile)
        }
    }

    override suspend fun update(profile: PlayerProfile) = edit { list ->
        list.map { if (it.id == profile.id) profile else it }
    }

    override suspend fun remove(id: ProfileId) = edit { list -> list.filter { it.id != id } }

    override suspend fun setActive(id: ProfileId) {
        writing {
            if (_profiles.value.none { it.id == id }) return@writing
            _activeProfileId.value = id
            _askingWhoPlays.value = false
            store.putString(KEY_ACTIVE, id.value)
        }
    }

    override fun askWhoPlays() {
        _askingWhoPlays.value = true
    }

    override suspend fun reorder(ids: List<ProfileId>) = edit { list ->
        require(ids.toSet() == list.map { it.id }.toSet() && ids.size == list.size) { "Not a reordering: $ids" }
        ids.map { id -> list.first { it.id == id } }
    }

    private suspend fun edit(change: (List<PlayerProfile>) -> List<PlayerProfile>) = writing {
        val updated = change(_profiles.value)
        _profiles.value = updated
        store.putString(KEY_PROFILES, json.encodeToString(updated.map { it.toDto() }))
        // The active profile always exists while any does: a removed one is replaced by the first left.
        val active = _activeProfileId.value.validIn(updated)
        if (active != _activeProfileId.value) {
            _activeProfileId.value = active
            active?.let { store.putString(KEY_ACTIVE, it.value) } ?: store.remove(KEY_ACTIVE)
        }
    }

    /** Serialised, and finished even if the caller is cancelled: memory and disk never disagree. */
    private suspend fun writing(block: () -> Unit) =
        withContext(ioDispatcher + NonCancellable) { mutex.withLock { block() } }

    private fun ProfileId?.validIn(list: List<PlayerProfile>): ProfileId? =
        this?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id

    private fun loadProfiles(): List<PlayerProfile> {
        val stored = store.getString(KEY_PROFILES) ?: return emptyList()
        return try {
            json.decodeFromString<List<StoredProfileDto>>(stored).map { it.toProfile() }
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            // Never seen in practice; losing the list (not the games, stored per profile id) beats a crash loop.
            logger.error(TAG, "Discarding unreadable profiles", error)
            emptyList()
        }
    }

    private companion object {
        const val TAG = "StoredProfileRepository"
        const val KEY_PROFILES = "profiles.list"
        const val KEY_ACTIVE = "profiles.active"
    }
}

@Serializable
internal data class StoredProfileDto(
    val id: String,
    val nickname: String,
    val avatar: String,
    val color: String,
    val kind: String,
)

private fun PlayerProfile.toDto() = StoredProfileDto(id.value, nickname, avatar.name, color.name, kind.name)

/** Enum values a newer version wrote fall back to the defaults instead of losing the profile. */
private fun StoredProfileDto.toProfile(): PlayerProfile {
    val defaults = ProfileDraft()
    return PlayerProfile(
        id = ProfileId(id),
        nickname = nickname,
        avatar = ProfileAvatar.entries.firstOrNull { it.name == avatar } ?: defaults.avatar,
        color = ProfileColor.entries.firstOrNull { it.name == color } ?: defaults.color,
        kind = ProfileKind.entries.firstOrNull { it.name == kind } ?: defaults.kind,
    )
}
