package com.goda87.ajedrez.network

import com.goda87.ajedrez.logging.NoOpLogger
import io.ktor.client.call.body
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable

class HttpClientFactoryTest {
    @Serializable
    private data class Dto(val id: Int)

    private val config = NetworkConfig(baseUrl = "https://api.example.com/")

    @Test
    fun requestsAreResolvedAgainstTheBaseUrlAndJsonIsDecoded() = runTest {
        val engine = MockEngine { request ->
            assertEquals("https://api.example.com/things/1", request.url.toString())
            respond(
                content = """{"id":1,"unknown":"ignored"}""",
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val dto: Dto = createHttpClient(engine, config, NoOpLogger).get("things/1").body()

        assertEquals(Dto(id = 1), dto)
    }

    @Test
    fun aNon2xxResponseSurfacesAsHttpError() = runTest {
        val engine = MockEngine { respond(content = "nope", status = HttpStatusCode.NotFound) }

        val error = assertFailsWith<HttpError> {
            createHttpClient(engine, config, NoOpLogger).get("missing")
        }

        assertEquals(404, error.code)
        assertEquals("nope", error.body)
    }
}
