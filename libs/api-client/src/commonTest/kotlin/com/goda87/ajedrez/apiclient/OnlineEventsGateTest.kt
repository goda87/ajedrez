package com.goda87.ajedrez.apiclient

import app.cash.turbine.test
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.network.NetworkConfig
import com.goda87.ajedrez.network.createHttpClient
import com.goda87.ajedrez.parental.OnlineAccess
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

class OnlineEventsGateTest {
    @Test
    fun closingTheGateMidWaitEndsTheStream() = runTest {
        val online = OnlineAccess(InMemoryKeyValueStore()).apply { setOpen(true) }
        val engine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) }
        val config = NetworkConfig("https://api.test/")
        val client = ApiClient(createHttpClient(engine, config, NoOpLogger), online)
        OnlineEvents(GamesApi(client), client, config, NoOpLogger).events("tok").test {
            advanceTimeBy(500)
            online.setOpen(false)
            awaitComplete()
        }
        assertEquals(500L, currentTime, "it ended right away, not after the backoff wait")
    }
}
