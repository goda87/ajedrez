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
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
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

    @Test
    fun closingTheGateEndsOpenConnections() = runTest {
        online.setOpen(true)
        val session = async { runCatching { api.whileOnline { awaitCancellation() } } }
        runCurrent()
        assertTrue(session.isActive)
        online.setOpen(false)
        assertIs<OnlineDisabledException>(session.await().exceptionOrNull())
    }

    @Test
    fun noConnectionStartsWhileOffline() = runTest {
        var started = false
        assertFailsWith<OnlineDisabledException> { api.whileOnline { started = true } }
        assertFalse(started)
    }

    @Test
    fun aConnectionThatEndsOnItsOwnReturnsItsResult() = runTest {
        online.setOpen(true)
        assertEquals(42, api.whileOnline { 42 })
    }
}
