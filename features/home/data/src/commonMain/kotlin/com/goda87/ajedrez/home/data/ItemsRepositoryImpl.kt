package com.goda87.ajedrez.home.data

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.home.domain.Item
import com.goda87.ajedrez.home.domain.ItemsRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Remote source + in-memory cache. Add a local data source (Room, DataStore, SQLDelight…) here when the
 * feature needs offline support; the domain contract does not change.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class ItemsRepositoryImpl(
    private val remote: ItemsRemoteDataSource,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ItemsRepository {
    private val mutex = Mutex()
    private var cache: List<Item>? = null

    override suspend fun getItems(forceRefresh: Boolean): List<Item> = mutex.withLock {
        cache?.takeUnless { forceRefresh }
            ?: withContext(ioDispatcher) { remote.fetchItems().map(ItemDto::toDomain) }.also { cache = it }
    }

    override suspend fun getItem(id: Long): Item =
        mutex.withLock { cache?.firstOrNull { it.id == id } }
            ?: withContext(ioDispatcher) { remote.fetchItem(id).toDomain() }
}
