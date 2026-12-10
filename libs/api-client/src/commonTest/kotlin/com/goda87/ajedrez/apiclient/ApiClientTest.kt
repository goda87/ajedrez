package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.parental.OnlineAccess
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class ApiClientTest {
    private val engine = MockEngine { respondOk("{}") }
    private val online = OnlineAccess(InMemoryKeyValueStore())
    private val api = ApiClient(HttpClient(engine), online)

    @Test
    fun aNewInstallSendsNothing() = runTest {
        assertFailsWith<OnlineDisabledException> { api.http.get("https://example.invalid/v1/me") }
        assertEquals(0, engine.requestHistory.size)
    }

    @Test
    fun requestsGoOutOnlyWhileTheAdultKeepsTheGateOpen() = runTest {
        online.setOpen(true)
        assertEquals(HttpStatusCode.OK, api.http.get("https://example.invalid/v1/me").status)
        online.setOpen(false)
        assertFailsWith<OnlineDisabledException> { api.http.get("https://example.invalid/v1/me") }
        assertEquals(1, engine.requestHistory.size)
    }
}
