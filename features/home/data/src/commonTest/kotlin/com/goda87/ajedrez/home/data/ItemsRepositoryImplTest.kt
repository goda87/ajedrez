package com.goda87.ajedrez.home.data

import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.network.NetworkConfig
import com.goda87.ajedrez.network.createHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest

class ItemsRepositoryImplTest {
    private var requests = 0

    private val engine = MockEngine { request ->
        requests++
        val body = when (request.url.encodedPath) {
            "/posts" -> """[{"id":1,"title":"first","body":"a","userId":7},{"id":2,"title":"second","body":"b"}]"""
            "/posts/3" -> """{"id":3,"title":"third","body":"c"}"""
            else -> error("Unexpected request ${request.url}")
        }
        respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
    }

    private fun createRepository(dispatcher: TestDispatcher) = ItemsRepositoryImpl(
        remote = ItemsRemoteDataSource(
            createHttpClient(engine, NetworkConfig(baseUrl = "https://api.test/"), NoOpLogger),
        ),
        ioDispatcher = dispatcher,
    )

    @Test
    fun itemsAreMappedToDomainAndCached() = runTest {
        val repository = createRepository(StandardTestDispatcher(testScheduler))

        val first = repository.getItems()
        val second = repository.getItems()

        assertEquals(listOf("First", "Second"), first.map { it.title })
        assertEquals(first, second)
        assertEquals(1, requests)
    }

    @Test
    fun forceRefreshHitsTheNetworkAgain() = runTest {
        val repository = createRepository(StandardTestDispatcher(testScheduler))

        repository.getItems()
        repository.getItems(forceRefresh = true)

        assertEquals(2, requests)
    }

    @Test
    fun anUncachedItemIsFetchedById() = runTest {
        val repository = createRepository(StandardTestDispatcher(testScheduler))

        assertEquals("Third", repository.getItem(3).title)
    }
}
