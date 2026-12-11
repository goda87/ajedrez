package com.goda87.ajedrez.server

import app.cash.sqldelight.db.QueryResult
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DatabaseTest {
    @Test
    fun aFileDatabaseUsesWalAndForeignKeys() {
        val path = Files.createTempDirectory("ajedrez-db").resolve("nested/ajedrez.db").toString()
        val (_, driver) = Databases.file(path)
        driver.use {
            assertEquals("wal", it.pragma("journal_mode"))
            assertEquals("1", it.pragma("foreign_keys"))
            assertEquals(schemaVersion, it.pragma("user_version").toLong())
        }
        // Opening it again migrates nothing and keeps the data.
        Databases.file(path).second.use { assertEquals(schemaVersion, it.pragma("user_version").toLong()) }
    }

    @Test
    fun aMemberMustBeARealProfile() {
        val server = TestServer()
        val owner = server.profile(Role.OWNER)
        val club = server.club(owner)
        assertFailsWith<Exception> { server.join(club, "nobody") }
    }

    @Test
    fun anUnknownRoleIsRejectedByTheSchema() {
        val (database, driver) = Databases.inMemory()
        driver.use {
            database.profileQueries.insertAccount("a", null, 0)
            assertFailsWith<Exception> { database.profileQueries.insertProfile("p", "a", "X", "knight", "GOD", 0) }
        }
    }

    private fun app.cash.sqldelight.db.SqlDriver.pragma(name: String): String =
        executeQuery(null, "PRAGMA $name", { cursor ->
            cursor.next()
            QueryResult.Value(cursor.getString(0).orEmpty())
        }, 0).value

    private val schemaVersion = com.goda87.ajedrez.server.db.ServerDatabase.Schema.version
}
