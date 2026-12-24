package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ErrorCodes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** On Kotlin/JS, SQLite's errors and TypeErrors are JavaScript errors, not Kotlin Exceptions. */
class NativeErrorTest {
    @Test
    fun aJavaScriptErrorIsStillAJsonInternalErrorWithItsLogLine() {
        val api = TestApi()
        val logs = mutableListOf<String>()
        val router = ApiRouter(api.services, SingleThreadTickets(api.clock), ApiConfig(), logs::add) {
            throw js("new TypeError('no such table: secret_detail')").unsafeCast<Throwable>()
        }
        val response = router.handle(ApiRequest("GET", "/v1/me", emptyMap(), emptyMap(), null, "203.0.113.1"))
        assertEquals(Status.INTERNAL, response.status)
        assertEquals(ApiError(ErrorCodes.INTERNAL), response.decode())
        assertTrue(logs.any { it.startsWith("Unhandled error on GET /v1/me") }, logs.toString())
        assertTrue(logs.none { "secret_detail" in it }, "the message stays out of the log")
    }
}
