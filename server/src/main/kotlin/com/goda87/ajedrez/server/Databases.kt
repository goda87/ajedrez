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
