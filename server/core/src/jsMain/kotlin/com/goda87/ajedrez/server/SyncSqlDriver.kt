package com.goda87.ajedrez.server

import app.cash.sqldelight.Query
import app.cash.sqldelight.Transacter
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import com.goda87.ajedrez.server.db.ServerDatabase
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.Uint8Array

/**
 * A synchronous SQLite reached from JavaScript: a Durable Object's `ctx.storage.sql`, or Node's `node:sqlite` in
 * tests. Values cross as JavaScript values: `null`, numbers, strings and byte arrays.
 */
public interface SqlBackend {
    /** Every row of [sql], each as an array of its column values. */
    public fun query(sql: String, args: Array<Any?>): Array<Array<Any?>>

    /** Runs [sql] and returns how many rows it changed (SQLite's `changes()`, not counting index rows). */
    public fun execute(sql: String, args: Array<Any?>): Long

    /**
     * Transactions. A Durable Object forbids `BEGIN` and runs each request in `transactionSync` instead, so its
     * backend leaves these empty; Node's runs real ones.
     */
    public fun begin() {
        // Nothing by default: see above.
    }

    public fun commit() {
        // Nothing by default: see above.
    }

    public fun rollback() {
        // Nothing by default: the host's transaction rolls back.
    }

    /**
     * Runs [block] all or nothing: a Durable Object's backend wraps it in `transactionSync`, which nests and rolls
     * back when [block] throws. A backend with real transactions leaves it as is.
     */
    public fun <T> atomically(block: () -> T): T = block()
}

/** Each database's backend, for [atomically]. A WeakMap: a database a test drops takes its entry with it. */
private val backends: dynamic = js("new WeakMap()")

internal actual fun <T> ServerDatabase.atomically(block: () -> T): T {
    val backend = backends.get(this).unsafeCast<SqlBackend?>() ?: return block()
    return backend.atomically(block)
}

/**
 * SQLDelight over a [SqlBackend], synchronous like the JVM's JDBC driver, so the services run unchanged. Nested
 * transactions join the outer one, as in the JDBC driver.
 */
public class SyncSqlDriver(internal val backend: SqlBackend) : SqlDriver {
    private var transaction: Tx? = null

    override fun <R> executeQuery(
        identifier: Int?,
        sql: String,
        mapper: (SqlCursor) -> QueryResult<R>,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> {
        val rows = backend.query(sql, Arguments(parameters).apply { binders?.invoke(this) }.values)
        return mapper(RowsCursor(rows))
    }

    override fun execute(
        identifier: Int?,
        sql: String,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<Long> =
        QueryResult.Value(backend.execute(sql, Arguments(parameters).apply { binders?.invoke(this) }.values))

    override fun newTransaction(): QueryResult<Transacter.Transaction> {
        val enclosing = transaction
        if (enclosing == null) backend.begin()
        return QueryResult.Value(Tx(enclosing).also { transaction = it })
    }

    override fun currentTransaction(): Transacter.Transaction? = transaction

    // No query flows on the server: nothing listens.
    override fun addListener(vararg queryKeys: String, listener: Query.Listener): Unit = Unit

    override fun removeListener(vararg queryKeys: String, listener: Query.Listener): Unit = Unit

    override fun notifyListeners(vararg queryKeys: String): Unit = Unit

    // The runtime owns the database.
    override fun close(): Unit = Unit

    private inner class Tx(override val enclosingTransaction: Transacter.Transaction?) : Transacter.Transaction() {
        override fun endTransaction(successful: Boolean): QueryResult<Unit> {
            try {
                if (enclosingTransaction == null) {
                    if (successful) backend.commit() else backend.rollback()
                }
            } finally {
                // Even when COMMIT or ROLLBACK fails: left pointing here, every later transaction would think it
                // is nested and never begin or commit again.
                transaction = enclosingTransaction as Tx?
            }
            return QueryResult.Unit
        }
    }
}

/** Kotlin values as the JavaScript values SQLite takes: a `Long` is a number (every one here fits in 2^53). */
private class Arguments(size: Int) : SqlPreparedStatement {
    val values: Array<Any?> = arrayOfNulls(size)

    override fun bindBytes(index: Int, bytes: ByteArray?) {
        values[index] = bytes?.let { Uint8Array(it.unsafeCast<Int8Array>().buffer) }
    }

    override fun bindLong(index: Int, long: Long?) {
        values[index] = long?.toDouble()
    }

    override fun bindDouble(index: Int, double: Double?) {
        values[index] = double
    }

    override fun bindString(index: Int, string: String?) {
        values[index] = string
    }

    override fun bindBoolean(index: Int, boolean: Boolean?) {
        values[index] = boolean?.let { if (it) 1.0 else 0.0 }
    }
}

private class RowsCursor(private val rows: Array<Array<Any?>>) : SqlCursor {
    private var row = -1

    override fun next(): QueryResult<Boolean> = QueryResult.Value(++row < rows.size)

    override fun getString(index: Int): String? = value(index)?.toString()

    override fun getLong(index: Int): Long? = value(index)?.unsafeCast<Number>()?.toLong()

    override fun getDouble(index: Int): Double? = value(index)?.unsafeCast<Number>()?.toDouble()

    override fun getBoolean(index: Int): Boolean? = getLong(index)?.let { it != 0L }

    override fun getBytes(index: Int): ByteArray? = value(index)?.let { value ->
        val buffer = if (value is ArrayBuffer) value else value.unsafeCast<Uint8Array>().buffer
        Int8Array(buffer).unsafeCast<ByteArray>()
    }

    private fun value(index: Int): Any? = rows[row][index]
}

/**
 * Brings the schema up to date, as the JVM driver's `migrateEmptySchema` does there. `PRAGMA user_version` is not
 * allowed in a Durable Object, so the version lives in a table of its own, outside the SQLDelight schema.
 */
public fun SyncSqlDriver.migrateServerDatabase(): ServerDatabase {
    execute(null, "CREATE TABLE IF NOT EXISTS ajedrez_schema (version INTEGER NOT NULL)", 0).value
    val stored = executeQuery(
        null,
        "SELECT version FROM ajedrez_schema",
        { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null) },
        0,
    ).value
    val target = ServerDatabase.Schema.version
    val current = stored ?: 0L
    if (current < target) {
        ServerDatabase.Schema.migrate(this, current, target).value
        if (stored == null) {
            execute(null, "INSERT INTO ajedrez_schema (version) VALUES (?)", 1) { bindLong(0, target) }
        } else {
            execute(null, "UPDATE ajedrez_schema SET version = ?", 1) { bindLong(0, target) }
        }
    }
    return ServerDatabase(this).also { backends.set(it, backend) }
}
