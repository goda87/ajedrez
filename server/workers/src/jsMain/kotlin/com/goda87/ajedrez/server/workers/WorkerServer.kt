@file:OptIn(ExperimentalJsExport::class)

package com.goda87.ajedrez.server.workers

import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.server.AllowedOrigin
import com.goda87.ajedrez.server.ApiConfig
import com.goda87.ajedrez.server.ApiJson
import com.goda87.ajedrez.server.ApiRequest
import com.goda87.ajedrez.server.ApiResponse
import com.goda87.ajedrez.server.ApiRouter
import com.goda87.ajedrez.server.EventSink
import com.goda87.ajedrez.server.Presence
import com.goda87.ajedrez.server.ServerServices
import com.goda87.ajedrez.server.SingleThreadTickets
import com.goda87.ajedrez.server.SqlBackend
import com.goda87.ajedrez.server.SqlDump
import com.goda87.ajedrez.server.SyncSqlDriver
import com.goda87.ajedrez.server.db.ServerDatabase
import com.goda87.ajedrez.server.migrateServerDatabase
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/**
 * The backend inside one Durable Object (plan 05b). `worker/index.js` builds it with the object's `ctx` and `env`
 * and hands it every request, WebSocket event and alarm; everything else — the rules, the API, the schema — is
 * :server:core, the same code the Ktor host runs.
 *
 * One object holds the whole database: requests run one at a time, so the services see what they would see on a
 * single Ktor process. Each request runs in `ctx.storage.transactionSync` (a Durable Object forbids `BEGIN`).
 */
@JsExport
@Suppress("TooManyFunctions") // Every entry point index.js calls: one per runtime event, request kind and backup step.
public class WorkerServer(private val ctx: dynamic, env: dynamic) {
    private val sql: dynamic = ctx.storage.sql
    private val backend = DurableObjectBackend(sql, ctx.storage)

    /** The real clock; tests set theirs before [start]. */
    internal var clock: Clock = Clock.System
    private val events = BufferedEvents()
    private val presence = SocketPresence()
    private lateinit var database: ServerDatabase
    private lateinit var services: ServerServices
    private lateinit var router: ApiRouter
    private lateinit var tickets: SingleThreadTickets
    private val config = ApiConfig(
        allowedOrigins = AllowedOrigin.parseList(env.ALLOWED_ORIGINS.unsafeCast<String?>()),
        adminToken = env.ADMIN_TOKEN.unsafeCast<String?>(),
    )
    private val version: String = env.CF_VERSION_METADATA?.id.unsafeCast<String?>() ?: "dev"

    /** Brings the schema up to date; `index.js` runs it in `blockConcurrencyWhile` before any request. */
    public fun start() {
        inTransaction {
            backend.execute(
                "CREATE TABLE IF NOT EXISTS ajedrez_meta (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)",
                emptyArray(),
            )
            database = SyncSqlDriver(backend).migrateServerDatabase()
            // After the schema, whose profiles it points at: erasing a profile takes its row with it.
            backend.execute(
                "CREATE TABLE IF NOT EXISTS ajedrez_presence (profile_id TEXT PRIMARY KEY NOT NULL " +
                    "REFERENCES profile(id) ON DELETE CASCADE, left_at INTEGER NOT NULL)",
                emptyArray(),
            )
            presence.load()
            // The first backup comes a day after the object first started, not at once.
            if (meta(BACKUP_KEY) == null) setMeta(BACKUP_KEY, clock.now().toEpochMilliseconds().toString())
        }
        tickets = SingleThreadTickets(clock)
        services = ServerServices(database, clock, events, presence)
        router = ApiRouter(services, tickets, config, ::log) { work ->
            try {
                inTransaction(work)
            } catch (
                @Suppress("TooGenericExceptionCaught") failure: Throwable,
            ) {
                // Rolled back: the events it would have sent never happened.
                events.discard()
                throw failure
            }
        }
    }

    /**
     * One REST request, as `{ method, path, query, headers, body, clientAddress }` (query and headers are plain
     * objects); the answer is `{ status, body, headers }`.
     */
    public fun handle(request: dynamic): dynamic {
        val apiRequest = apiRequest(request)
        val response = router.handle(apiRequest)
        events.flush(::send)
        // Revoking a device or erasing a profile or family ends its event stream now, not at the next alarm.
        if (apiRequest.method == "DELETE" && response.status in SUCCESS) closeRevokedSockets()
        return response.toJs()
    }

    /** An error `index.js` answers itself (a body over its limit), as the router answers its own. */
    public fun refuse(request: dynamic, status: Int, code: String): dynamic =
        router.refuse(apiRequest(request), status, code).toJs()

    /**
     * The backup routes of `index.js`: `null` to go ahead, or the refusal (rate limit, token) to send back. The same
     * checks as `POST /v1/admin/command`.
     */
    public fun admitAdmin(request: dynamic): dynamic = router.admitAdmin(apiRequest(request))?.toJs()

    /**
     * `WS /v1/events?ticket=…`: the session the ticket stands for, as `{ tags, attachment }` for
     * `ctx.acceptWebSocket`, or `null` to close the socket as Ktor does (1008, "unauthorized"). The ticket holds the
     * session as it was when issued: a device revoked since then gets nothing.
     */
    public fun acceptSocket(ticket: String): dynamic {
        val principal = tickets.redeem(ticket) ?: return null
        if (!services.tokens.isActive(principal.sessionId)) return null
        inTransaction { presence.connected(principal.profileId) }
        val result: dynamic = js("({})")
        result.tags = arrayOf(principal.profileId)
        result.attachment = js("({})")
        result.attachment.profileId = principal.profileId
        result.attachment.sessionId = principal.sessionId
        result.ready = ApiJson.encodeToString(ServerEvent.serializer(), ServerEvent.Ready)
        return result
    }

    /** A socket closed or failed: from now on its player counts as away (the live game's grace starts). */
    public fun socketClosed(attachment: dynamic) {
        val profileId = attachment?.profileId.unsafeCast<String?>() ?: return
        inTransaction { presence.disconnected(profileId, clock.now().toEpochMilliseconds()) }
    }

    /**
     * The alarm: settles live games that fell due, closes the streams of revoked sessions and, once a day, returns
     * the backup for `index.js` to put in R2 (`null` when none is due). The day counts as backed up only once
     * `index.js` reports the copy stored ([backupStored]); a failed one is retried a few minutes later
     * ([backupFailed]).
     */
    public fun alarm(): String? {
        try {
            inTransaction { services.games.sweepLive() }
        } catch (
            @Suppress("TooGenericExceptionCaught") failure: Throwable,
        ) {
            events.discard()
            throw failure
        }
        events.flush(::send)
        closeRevokedSockets()
        val now = clock.now().toEpochMilliseconds()
        inTransaction { setMeta(SESSION_CHECK_KEY, now.toString()) }
        if (now < backupDue()) return null
        return inTransaction { SqlDump.dump(backend) }
    }

    /** The copy [alarm] returned is in R2: the next one is due in a day. */
    public fun backupStored() {
        inTransaction {
            setMeta(BACKUP_KEY, clock.now().toEpochMilliseconds().toString())
            backend.execute("DELETE FROM ajedrez_meta WHERE key = ?", arrayOf(BACKUP_RETRY_KEY))
        }
    }

    /** Storing it failed: try again in a few minutes, not at once in a loop. */
    public fun backupFailed() {
        inTransaction { setMeta(BACKUP_RETRY_KEY, clock.now().toEpochMilliseconds().toString()) }
    }

    private fun backupDue(): Long {
        val daily = (meta(BACKUP_KEY)?.toLongOrNull() ?: 0L) + BACKUP_EVERY.inWholeMilliseconds
        val retry = meta(BACKUP_RETRY_KEY)?.toLongOrNull()?.plus(BACKUP_RETRY.inWholeMilliseconds) ?: 0L
        return maxOf(daily, retry)
    }

    /** When the alarm should next ring (epoch ms), or `null` when nothing is waiting. */
    public fun nextAlarm(): Double? {
        val now = clock.now().toEpochMilliseconds()
        val sockets = ctx.getWebSockets().unsafeCast<Array<dynamic>>().isNotEmpty()
        // From the last check, not from now: each request asks again, and `now + 1 minute` would keep moving the
        // check away for as long as requests keep coming.
        val sessionCheck = if (sockets) {
            val last = meta(SESSION_CHECK_KEY)?.toLongOrNull()
                ?: now.also { inTransaction { setMeta(SESSION_CHECK_KEY, it.toString()) } }
            last + SESSION_CHECK.inWholeMilliseconds
        } else {
            null
        }
        val candidates = listOfNotNull(
            services.games.nextLiveDue()?.plus(ALARM_SLACK_MS),
            sessionCheck,
            backupDue(),
        )
        return candidates.minOrNull()?.coerceAtLeast(now + ALARM_SLACK_MS)?.toDouble()
    }

    /** A backup now, outside the daily alarm (`POST /v1/admin/backup`). */
    public fun backupNow(): String = inTransaction { SqlDump.dump(backend) }

    /**
     * `admin restore`: loads a backup into this object, which must be new (no data yet). `null` when done, or why it
     * was refused (not a backup, another schema version, data already here).
     */
    public fun restore(dump: String): String? = try {
        inTransaction { SqlDump.restore(backend, dump) }
        null
    } catch (refused: IllegalArgumentException) {
        refused.message ?: "refused"
    }

    /** The backup key in R2 for today: one file a day, `backups/2026-12-13.sql`. */
    public fun backupKey(): String = "backups/${clock.now().toString().take(DATE_LENGTH)}.sql"

    private fun closeRevokedSockets() {
        val now = clock.now().toEpochMilliseconds()
        ctx.getWebSockets().unsafeCast<Array<dynamic>>().forEach { socket ->
            val attachment = socket.deserializeAttachment()
            val sessionId = attachment?.sessionId.unsafeCast<String?>()
            if (sessionId == null || !services.tokens.isActive(sessionId)) {
                // One broken socket must not stop the others closing, nor the alarm's backup.
                try {
                    socket.close(POLICY_VIOLATION, ErrorCodes.UNAUTHORIZED)
                } catch (
                    @Suppress("TooGenericExceptionCaught") _: Throwable,
                ) {
                }
                // Away from now on, with the usual grace: the runtime sends no close event for a socket we closed.
                val profileId = attachment?.profileId.unsafeCast<String?>()
                if (profileId != null) inTransaction { presence.disconnected(profileId, now) }
            }
        }
    }

    private fun send(profileId: String, event: ServerEvent) {
        val text = ApiJson.encodeToString(ServerEvent.serializer(), event)
        ctx.getWebSockets(profileId).unsafeCast<Array<dynamic>>().forEach { socket ->
            // A socket closing as we write is no reason to fail the request that caused the event.
            try {
                socket.send(text)
            } catch (
                @Suppress("TooGenericExceptionCaught") _: Throwable,
            ) {
            }
        }
    }

    private fun <T> inTransaction(block: () -> T): T = ctx.storage.transactionSync(block).unsafeCast<T>()

    private fun apiRequest(request: dynamic) = ApiRequest(
        method = request.method.unsafeCast<String>(),
        path = request.path.unsafeCast<String>(),
        query = entries(request.query),
        headers = entries(request.headers),
        body = request.body.unsafeCast<String?>(),
        clientAddress = request.clientAddress.unsafeCast<String?>().orEmpty(),
    )

    private fun meta(key: String): String? =
        backend.query("SELECT value FROM ajedrez_meta WHERE key = ?", arrayOf(key)).firstOrNull()?.get(0)?.toString()

    private fun setMeta(key: String, value: String) {
        backend.execute(
            "INSERT INTO ajedrez_meta (key, value) VALUES (?, ?) " +
                "ON CONFLICT (key) DO UPDATE SET value = excluded.value",
            arrayOf(key, value),
        )
    }

    private fun log(line: String) {
        console.log(line)
    }

    /**
     * Who has the event stream open: the sockets the runtime holds for each profile (they survive hibernation), and
     * when each one left, kept in SQLite so a hibernated object still knows. A profile never seen counts as away
     * since this version started, as a restarted Ktor process does: apps reconnect well within the grace.
     */
    private inner class SocketPresence : Presence {
        private var startedAt = 0L

        fun load() {
            val key = "started:$version"
            startedAt = meta(key)?.toLongOrNull() ?: clock.now().toEpochMilliseconds().also {
                backend.execute("DELETE FROM ajedrez_meta WHERE key LIKE 'started:%'", emptyArray())
                setMeta(key, it.toString())
            }
        }

        fun connected(profileId: String) {
            backend.execute("DELETE FROM ajedrez_presence WHERE profile_id = ?", arrayOf(profileId))
        }

        fun disconnected(profileId: String, now: Long) {
            if (open(profileId) > 0) return
            // Only for a profile that still exists: an erased one's stream closes after its row is gone.
            backend.execute(
                "INSERT INTO ajedrez_presence (profile_id, left_at) SELECT id, ? FROM profile WHERE id = ? " +
                    "ON CONFLICT (profile_id) DO UPDATE SET left_at = excluded.left_at",
                arrayOf(now.toDouble(), profileId),
            )
        }

        override fun absentSince(profileId: String): Long? {
            if (open(profileId) > 0) return null
            return backend.query("SELECT left_at FROM ajedrez_presence WHERE profile_id = ?", arrayOf(profileId))
                .firstOrNull()?.get(0)?.unsafeCast<Number>()?.toLong() ?: startedAt
        }

        /** Sockets still open for [profileId]; the one closing right now is no longer counted. */
        private fun open(profileId: String): Int = ctx.getWebSockets(profileId).unsafeCast<Array<dynamic>>()
            .count { it.readyState == WEBSOCKET_OPEN }
    }

    private companion object {
        const val BACKUP_KEY = "last_backup"
        const val BACKUP_RETRY_KEY = "backup_failed_at"
        const val SESSION_CHECK_KEY = "last_session_check"
        val BACKUP_EVERY = 1.days
        val BACKUP_RETRY = 5.minutes
        val SUCCESS = 200..299
        val SESSION_CHECK = 1.minutes
        const val ALARM_SLACK_MS = 50L
        const val POLICY_VIOLATION = 1008
        const val WEBSOCKET_OPEN = 1
        const val DATE_LENGTH = 10
    }
}

/** Events wait for the request's transaction to commit; a rolled-back request sends none. */
private class BufferedEvents : EventSink {
    private val pending = mutableListOf<Pair<String, ServerEvent>>()

    override fun publish(profileId: String, event: ServerEvent) {
        pending += profileId to event
    }

    fun flush(send: (String, ServerEvent) -> Unit) {
        val events = pending.toList()
        pending.clear()
        events.forEach { (profile, event) -> send(profile, event) }
    }

    fun discard() = pending.clear()
}

/**
 * `ctx.storage.sql`. `rowsWritten` counts index rows too, so the rows a statement changed come from `changes()`;
 * transactions are the host's (`transactionSync`), never `BEGIN`.
 */
private class DurableObjectBackend(private val sql: dynamic, private val storage: dynamic) : SqlBackend {
    // Nested inside the request's own `transactionSync`: a service's failed transaction undoes only its writes.
    override fun <T> atomically(block: () -> T): T = storage.transactionSync(block).unsafeCast<T>()

    override fun query(sql: String, args: Array<Any?>): Array<Array<Any?>> =
        exec(sql, args).raw().toArray().unsafeCast<Array<Array<Any?>>>()

    override fun execute(sql: String, args: Array<Any?>): Long {
        exec(sql, args).toArray()
        return exec("SELECT changes() AS changed", emptyArray()).one().changed.unsafeCast<Number>().toLong()
    }

    private fun exec(query: String, args: Array<Any?>): dynamic =
        sql.exec.apply(sql, arrayOf<Any?>(query) + args)
}

private fun entries(value: dynamic): Map<String, String> {
    if (value == null) return emptyMap()
    val keys = js("Object.keys")(value).unsafeCast<Array<String>>()
    return keys.associateWith { value[it].unsafeCast<String>() }
}

private fun ApiResponse.toJs(): dynamic {
    val result: dynamic = js("({})")
    result.status = status
    result.body = body
    val headers: dynamic = js("({})")
    this.headers.forEach { (name, value) -> headers[name] = value }
    result.headers = headers
    return result
}
