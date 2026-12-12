package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.network.AppJson
import com.goda87.ajedrez.storage.SecureStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * The online sessions this device holds and which local profile ("¿Quién juega?") each child's belongs to.
 * [links] maps a local profile id to an online profile id; a session not linked yet is still listed.
 */
@Serializable
public data class OnlineSessionsState(
    val grants: List<SessionGrant> = emptyList(),
    val links: Map<String, String> = emptyMap(),
) {
    /** The family's adult on this device, who manages profiles and devices. */
    val adult: SessionGrant? get() = grants.firstOrNull { it.role != Role.CHILD }

    val children: List<SessionGrant> get() = grants.filter { it.role == Role.CHILD }

    /** The online session of a local profile, if it is linked to one. */
    public fun forLocalProfile(localProfileId: String): SessionGrant? =
        links[localProfileId]?.let { online -> grants.firstOrNull { it.profileId == online } }

    /** The local profile an online child is linked to. */
    public fun localProfileOf(onlineProfileId: String): String? =
        links.entries.firstOrNull { it.value == onlineProfileId }?.key
}

/**
 * Keeps [OnlineSessionsState] in the [SecureStore]: tokens never go to plain settings. Reads and writes run on the
 * IO dispatcher, one at a time.
 */
@Inject
@SingleIn(AppScope::class)
public class OnlineSessions(
    private val store: SecureStore,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val mutex = Mutex()
    private val loaded = MutableStateFlow<OnlineSessionsState?>(null)

    public val state: Flow<OnlineSessionsState> = loaded.onStart { current() }.filterNotNull()

    public suspend fun current(): OnlineSessionsState = loaded.value ?: mutex.withLock { load() }

    /** Adds [grants], replacing any session this device already had for the same profile. */
    public suspend fun add(grants: List<SessionGrant>): OnlineSessionsState = update { state ->
        val ids = grants.map { it.profileId }.toSet()
        state.copy(grants = state.grants.filterNot { it.profileId in ids } + grants)
    }

    /** Links [localProfileId] to the online child [onlineProfileId]; each side has at most one link. */
    public suspend fun link(localProfileId: String, onlineProfileId: String): OnlineSessionsState = update { state ->
        val links = state.links.filterValues { it != onlineProfileId } + (localProfileId to onlineProfileId)
        state.copy(links = links)
    }

    public suspend fun unlink(localProfileId: String): OnlineSessionsState =
        update { state -> state.copy(links = state.links - localProfileId) }

    /** Drops one profile's session (signed out, revoked, deleted) and its link. */
    public suspend fun forget(onlineProfileId: String): OnlineSessionsState = update { state ->
        OnlineSessionsState(
            grants = state.grants.filterNot { it.profileId == onlineProfileId },
            links = state.links.filterValues { it != onlineProfileId },
        )
    }

    /** Forgets every session on this device. */
    public suspend fun clear(): OnlineSessionsState = update { OnlineSessionsState() }

    private suspend fun update(change: (OnlineSessionsState) -> OnlineSessionsState): OnlineSessionsState =
        mutex.withLock {
            val next = change(load())
            withContext(io) {
                if (next.grants.isEmpty()) {
                    store.remove(KEY)
                } else {
                    store.putString(KEY, AppJson.encodeToString(OnlineSessionsState.serializer(), next))
                }
            }
            loaded.value = next
            next
        }

    /** Under [mutex]. */
    private suspend fun load(): OnlineSessionsState = loaded.value ?: withContext(io) {
        store.getString(KEY)
            ?.let { runCatching { AppJson.decodeFromString(OnlineSessionsState.serializer(), it) }.getOrNull() }
            ?: OnlineSessionsState()
    }.also { loaded.value = it }

    private companion object {
        const val KEY = "online.sessions"
    }
}
