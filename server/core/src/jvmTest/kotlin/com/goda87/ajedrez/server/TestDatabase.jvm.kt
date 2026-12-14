package com.goda87.ajedrez.server

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.goda87.ajedrez.server.db.ServerDatabase
import java.util.Properties

internal actual fun testDatabase(): ServerDatabase = ServerDatabase(
    JdbcSqliteDriver(
        JdbcSqliteDriver.IN_MEMORY,
        Properties().apply { put("foreign_keys", "true") },
        ServerDatabase.Schema,
        migrateEmptySchema = true,
    ),
)
