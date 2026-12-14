package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.server.db.ServerDatabase
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer

/** A fresh database for each test: JDBC on the JVM, Node's SQLite through [SyncSqlDriver] on JS. */
internal expect fun testDatabase(): ServerDatabase

internal class MutableClock(var instant: Instant = Instant.fromEpochSeconds(1_800_000_000)) : Clock {
    override fun now(): Instant = instant
}

/** The router over a fresh database, driven only through HTTP-shaped calls, as a host would. */
internal class TestApi(
    config: ApiConfig = ApiConfig(adminToken = ADMIN_TOKEN),
    tickets: TicketBox? = null,
) {
    val clock = MutableClock()
    val events = mutableListOf<Pair<String, ServerEvent>>()
    val logs = mutableListOf<String>()
    val services = ServerServices(
        testDatabase(),
        clock,
        object : EventSink {
            override fun publish(profileId: String, event: ServerEvent) {
                events += profileId to event
            }
        },
        Presence { null },
    )
    val router = ApiRouter(services, tickets ?: SingleThreadTickets(clock), config, logs::add)

    @Suppress("LongParameterList") // A request has this many parts; defaults keep each call short.
    fun call(
        method: String,
        path: String,
        body: String? = null,
        token: String? = null,
        headers: Map<String, String> = emptyMap(),
        address: String = "203.0.113.1",
    ): ApiResponse {
        val query = path.substringAfter('?', "").split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        val all = headers + listOfNotNull(token?.let { "Authorization" to "Bearer $it" })
        return router.handle(ApiRequest(method, path.substringBefore('?'), query, all, body, address))
    }

    inline fun <reified T> send(method: String, path: String, value: T, token: String? = null): ApiResponse =
        call(method, path, ApiJson.encodeToString(serializer<T>(), value), token)

    /** Runs the admin CLI over HTTP, as `scripts/worker-admin.sh` does, and returns what it printed. */
    fun admin(vararg args: String): List<String> {
        val response = send("POST", "/v1/admin/command", AdminCommand(args.toList()), ADMIN_TOKEN)
        check(response.status == Status.OK) { "admin ${args.toList()}: ${response.status} ${response.body}" }
        return ApiJson.decodeFromString(AdminResult.serializer(), response.body.orEmpty()).output
    }

    companion object {
        const val ADMIN_TOKEN = "an-admin-token-long-enough-for-the-router-0123456789"
    }
}

internal fun <T> ApiResponse.decode(serializer: KSerializer<T>): T =
    ApiJson.decodeFromString(serializer, checkNotNull(body) { "no body ($status)" })

internal inline fun <reified T> ApiResponse.decode(): T = decode(serializer<T>())
