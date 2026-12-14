package com.goda87.ajedrez.server

import app.cash.sqldelight.db.QueryResult
import com.goda87.ajedrez.api.Role
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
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
    fun aDatabaseFromPhase51IsUpgradedKeepingItsData() {
        val path = Files.createTempDirectory("ajedrez-db").resolve("ajedrez.db").toString()
        // The database as phase 5.1 left it: only 1.sqm, and the version SQLDelight gave it (one past it).
        DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
            connection.createStatement().use { statement ->
                File("core/src/commonMain/sqldelight/migrations/1.sqm").readText().split(";")
                    .map { sql -> sql.lines().filterNot { it.trim().startsWith("--") }.joinToString("\n").trim() }
                    .filter { it.isNotEmpty() }
                    .forEach(statement::execute)
                statement.execute("INSERT INTO club(id, name, created_at) VALUES ('c', '4ºB', 0)")
                statement.execute("PRAGMA user_version = 2")
            }
        }
        val (database, driver) = Databases.file(path)
        driver.use {
            assertEquals(schemaVersion, it.pragma("user_version").toLong())
            assertEquals("4ºB", database.clubQueries.clubName("c").executeAsOne())
            assertEquals(emptyList(), database.inviteQueries.invitesOfClub("c").executeAsList())
        }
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
