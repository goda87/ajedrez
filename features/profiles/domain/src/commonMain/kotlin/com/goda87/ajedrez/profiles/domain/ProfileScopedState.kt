package com.goda87.ajedrez.profiles.domain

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

/**
 * One value of the **active profile**, kept in memory and written through: the shared core of the per-profile
 * repositories.
 *
 * A switch of profile and an [update] never interleave. The new value is computed from the data of the profile it is
 * written to, so a write that races a switch can neither store one child's data under another child's key nor be
 * overwritten by a reload that started before it.
 *
 * [read] and [write] are blocking storage calls; they run on [ioDispatcher].
 */
public class ProfileScopedState<T>(
    profiles: ProfileRepository,
    scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val read: (ProfileId?) -> T,
    private val write: (ProfileId?, T) -> Unit,
) {
    private val lock = Mutex()

    /** Whose data [value] holds; only read and written under [lock] after construction. */
    private var owner: ProfileId? = profiles.activeProfileId.value

    private val _value = MutableStateFlow(read(owner))
    public val value: StateFlow<T> = _value.asStateFlow()

    init {
        scope.launch { profiles.activeProfileId.collect(::switchTo) }
    }

    /**
     * Replaces the value with [transform] of the current one, in memory and in storage. The write completes even if
     * the caller is cancelled: the new value is already visible, so the storage must follow.
     */
    public suspend fun update(transform: (T) -> T): T = lock.withLock {
        val updated = transform(_value.value)
        _value.value = updated
        val to = owner
        withContext(ioDispatcher + NonCancellable) { write(to, updated) }
        updated
    }

    private suspend fun switchTo(id: ProfileId?) = lock.withLock {
        if (id == owner) return@withLock
        _value.value = withContext(ioDispatcher) { read(id) }
        owner = id
    }
}
