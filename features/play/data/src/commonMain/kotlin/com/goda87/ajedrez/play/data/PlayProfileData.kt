package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.profiles.domain.ProfileDataOwner
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Keys of the play feature, scoped per profile with [scopedKey]. */
internal object PlayKeys {
    const val CURRENT = "play.current"
    const val ARCHIVE = "play.archive"
    const val BOTS = "play.bots"
    const val COACH = "play.coach"
    val all = listOf(CURRENT, ARCHIVE, BOTS, COACH)
}

/**
 * The play feature's part in profile lifecycles: the game played before profiles existed goes to the first
 * profile, and a deleted profile's games, bot results and coach settings are deleted. Works on the store only, so
 * it does not depend on the repositories (which depend on the profiles).
 */
@Inject
@ContributesIntoSet(AppScope::class)
internal class PlayProfileData(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ProfileDataOwner {
    override suspend fun adoptUnownedData(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        PlayKeys.all.forEach { key ->
            store.getString(key)?.let { value ->
                store.putString(id.scopedKey(key), value)
                store.remove(key)
            }
        }
    }

    override suspend fun deleteDataOf(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        PlayKeys.all.forEach { store.remove(id.scopedKey(it)) }
    }
}
