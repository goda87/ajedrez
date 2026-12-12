package com.goda87.ajedrez.server

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.goda87.ajedrez.server.db.ServerDatabase
import java.io.File
import java.util.Properties

/** Opens the SQLite database and brings its schema up to date by running the migrations it has not seen. */
object Databases {
    /**
     * WAL lets the healthcheck and Litestream read while a move is written; foreign keys are off in SQLite unless
     * asked for; the busy timeout makes a second writer wait instead of failing.

     */
    fun file(path: String): Pair<ServerDatabase, SqlDriver> {
        File(path).absoluteFile.parentFile?.mkdirs()
        val properties = Properties().apply {
            put("journal_mode", "WAL")
            put("foreign_keys", "true")
            put("busy_timeout", BUSY_TIMEOUT_MILLIS.toString())
        }
        return open(JdbcSqliteDriver("jdbc:sqlite:$path", properties, ServerDatabase.Schema, migrateEmptySchema = true))
    }

    /** For tests: one connection, gone when closed. */
    fun inMemory(): Pair<ServerDatabase, SqlDriver> = open(
        JdbcSqliteDriver(
            JdbcSqliteDriver.IN_MEMORY,
            Properties().apply { put("foreign_keys", "true") },
            ServerDatabase.Schema,
            migrateEmptySchema = true,
        ),
    )

    private fun open(driver: SqlDriver) = ServerDatabase(driver) to driver

    private const val BUSY_TIMEOUT_MILLIS = 5_000
}

/**
 * A transaction that reads and then writes: use it instead of `transactionWithResult` for those.
 *
 * SQLDelight opens every transaction with a plain (deferred) `BEGIN`. One that reads first and writes later cannot
 * wait for a concurrent writer: SQLite aborts it with `SQLITE_BUSY` at once, ignoring the busy timeout, and the
 * client gets a 500 (two families redeeming the last use, a double-tapped link code). Writing nothing first takes
 * the write lock before any read, and waiting for that lock does honour the busy timeout.
 */
fun <T> ServerDatabase.writeTransaction(block: () -> T): T = transactionWithResult {
    lockQueries.takeWriteLock()
    block()
}
