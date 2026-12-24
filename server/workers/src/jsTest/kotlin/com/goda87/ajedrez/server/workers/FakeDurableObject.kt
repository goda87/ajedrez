package com.goda87.ajedrez.server.workers

@Suppress("UnusedParameter", "UnusedPrivateProperty") // An external declaration: the parameters are JavaScript's.
@JsModule("node:sqlite")
private external object NodeSqlite {
    class DatabaseSync(path: String) {
        fun prepare(sql: String): dynamic

        fun exec(sql: String)
    }
}

/** A WebSocket as the Hibernation API hands it back: tags, an attachment, a state, what was sent. */
internal class FakeSocket(val tags: List<String>, attachment: dynamic) {
    private val attachment: dynamic = attachment
    val sent = mutableListOf<String>()
    var closedWith: Int? = null

    /** A socket the runtime fails to close (already gone at the other end). */
    var failOnClose = false

    @JsName("readyState")
    var readyState: Int = 1

    @JsName("send")
    fun send(text: String) {
        sent += text
    }

    @JsName("close")
    fun close(
        code: Int,
        @Suppress("UNUSED_PARAMETER") reason: String,
    ) {
        if (failOnClose) error("socket already gone")
        closedWith = code
        readyState = CLOSED
    }

    @JsName("deserializeAttachment")
    fun deserializeAttachment(): dynamic = attachment

    companion object {
        const val CLOSED = 3
    }
}

/**
 * The part of a Durable Object's `ctx` that `WorkerServer` uses, over Node's SQLite: `storage.sql.exec` with its
 * cursor, `storage.transactionSync` (savepoints, so they nest and roll back) and `getWebSockets(tag)`. `BEGIN` is
 * refused, as in the real thing.
 */
internal class FakeDurableObject {
    private val db = NodeSqlite.DatabaseSync(":memory:")
    val sockets = mutableListOf<FakeSocket>()
    val ctx: dynamic = js("({ storage: {} })")

    init {
        val database = db
        ctx.storage.sql = js("({})")
        ctx.storage.sql.exec = { query: String, args: Array<Any?> -> exec(database, query, args) }
        // Called by Kotlin with the spread arguments as an array: wrap to the runtime's variadic signature.
        val exec = ctx.storage.sql.exec
        ctx.storage.sql.exec =
            js(
                "(function (f) { return function (q) { return f(q, Array.prototype.slice.call(arguments, 1)); }; })",
            )(exec)
        var depth = 0
        ctx.storage.transactionSync = { block: () -> Any? ->
            val name = "t${depth++}"
            database.exec("SAVEPOINT $name")
            try {
                val result = block()
                database.exec("RELEASE $name")
                result
            } catch (failure: Throwable) {
                database.exec("ROLLBACK TO $name")
                database.exec("RELEASE $name")
                throw failure
            } finally {
                depth--
            }
        }
        val all = sockets
        ctx.getWebSockets = { tag: String? ->
            all.filter { tag == null || tag in it.tags }.toTypedArray()
        }
    }

    /** Runs [query] straight on the database, as a test's back door. */
    fun sql(query: String, vararg args: Any?) {
        exec(db, query, arrayOf(*args))
    }

    fun count(table: String): Int =
        exec(db, "SELECT count(*) AS n FROM $table", emptyArray()).one().n.unsafeCast<Int>()

    /** What `ctx.acceptWebSocket` keeps: the socket `index.js` would accept for an accepted ticket. */
    fun accept(accepted: dynamic): FakeSocket {
        val tags = accepted.tags.unsafeCast<Array<String>>().toList()
        return FakeSocket(tags, accepted.attachment).also {
            sockets += it
            it.send(accepted.ready.unsafeCast<String>())
        }
    }
}

private fun exec(db: NodeSqlite.DatabaseSync, query: String, args: Array<Any?>): dynamic {
    require(!query.trimStart().startsWith("BEGIN", ignoreCase = true)) { "BEGIN is not allowed in a Durable Object" }
    val statement = db.prepare(query)
    val reader = statement.columns().length.unsafeCast<Int>() > 0
    val objects: Array<dynamic> = if (reader) {
        statement.all.apply(statement, args).unsafeCast<Array<dynamic>>()
    } else {
        statement.run.apply(statement, args)
        emptyArray()
    }
    val arrays: Array<dynamic> = if (reader) {
        statement.setReturnArrays(true)
        statement.all.apply(statement, args).unsafeCast<Array<dynamic>>()
    } else {
        emptyArray()
    }
    val cursor: dynamic = js("({})")
    cursor.toArray = { objects }
    cursor.one = { objects.single() }
    cursor.raw = {
        val raw: dynamic = js("({})")
        raw.toArray = { arrays }
        raw
    }
    return cursor
}
