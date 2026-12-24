package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.Role
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The daily copy to R2 restores into a new Durable Object with everything in it (plan 05b, W4). */
class SqlDumpTest {
    @Test
    fun aDumpRestoresIntoANewDatabaseWithEverything() {
        val source = NodeBackend()
        val database = SyncSqlDriver(source).migrateServerDatabase()
        database.profileQueries.insertAccount("family", null, 1L)
        // Quotes and newlines survive the one-line-per-statement format.
        database.profileQueries.insertProfile("alba", "family", "O'Neil\nX", "knight-red", Role.CHILD.name, 2L)
        database.clubQueries.insertClub("club", "4ºB", null, 3L)
        database.clubQueries.insertMember("club", "alba", "MEMBER", 4L)
        val dump = SqlDump.dump(source)
        assertTrue(dump.lines().none { it.contains("ajedrez_schema") }, "the host's own tables stay out")

        val target = NodeBackend()
        val restored = SyncSqlDriver(target).migrateServerDatabase()
        SqlDump.restore(target, dump)
        assertEquals("O'Neil\nX", restored.profileQueries.activeProfile("alba").executeAsOne().nickname)
        assertEquals("4ºB", restored.clubQueries.clubName("club").executeAsOne())
        assertEquals(SqlDump.dump(source), SqlDump.dump(target))
    }

    @Test
    fun sqliteItselfLoadsADumpTheWayBackToTheKtorHost() {
        val source = NodeBackend()
        val database = SyncSqlDriver(source).migrateServerDatabase()
        database.profileQueries.insertAccount("family", null, 1L)
        database.profileQueries.insertProfile("alba", "family", "Alba", "knight-red", Role.CHILD.name, 2L)
        // What `sqlite3 ajedrez.db < dump.sql` does: the whole text in one go, into an empty file.
        val plain = NodeBackend()
        plain.load(SqlDump.dump(source))
        assertEquals(1, plain.query("SELECT count(*) FROM profile WHERE nickname = 'Alba'", emptyArray()).single()[0])
        assertEquals(
            6,
            plain.query("PRAGMA user_version", emptyArray()).single()[0],
            "the JDBC driver will not migrate it",
        )
        val indexes = { backend: NodeBackend ->
            backend.query("SELECT name FROM sqlite_master WHERE type = 'index' ORDER BY name", emptyArray())
                .map { it[0] }
        }
        assertEquals(indexes(source), indexes(plain), "every index, unique ones included")
        val views = { backend: NodeBackend ->
            backend.query("SELECT name FROM sqlite_master WHERE type = 'view' ORDER BY name", emptyArray())
                .map { it[0] }
        }
        assertTrue("game_card" in views(source), "the schema has views")
        assertEquals(views(source), views(plain), "views too: a view's tbl_name is its own name")
        plain.query("SELECT count(*) FROM game_card", emptyArray())
    }

    @Test
    fun aRestoreRefusesABackupOfAnotherSchemaVersion() {
        val source = NodeBackend()
        SyncSqlDriver(source).migrateServerDatabase()
        val older = SqlDump.dump(source).replace("PRAGMA user_version = 6;", "PRAGMA user_version = 5;")
        val target = NodeBackend()
        SyncSqlDriver(target).migrateServerDatabase()
        assertFailsWith<IllegalArgumentException> { SqlDump.restore(target, older) }
    }

    @Test
    fun aNulInsideTextSurvivesTheOneLineFormat() {
        val source = NodeBackend()
        val database = SyncSqlDriver(source).migrateServerDatabase()
        database.profileQueries.insertAccount("family", null, 1L)
        database.profileQueries.insertProfile("alba", "family", "A\u0000B", "knight-red", Role.CHILD.name, 2L)
        val dump = SqlDump.dump(source)
        assertTrue(dump.lines().none { it.contains('\u0000') })
        val target = NodeBackend()
        val restored = SyncSqlDriver(target).migrateServerDatabase()
        SqlDump.restore(target, dump)
        assertEquals("A\u0000B", restored.profileQueries.activeProfile("alba").executeAsOne().nickname)
    }

    @Test
    fun aRestoreNeverMixesTwoHistories() {
        val backend = NodeBackend()
        val database = SyncSqlDriver(backend).migrateServerDatabase()
        val dump = SqlDump.dump(backend)
        database.profileQueries.insertAccount("family", null, 1L)
        assertFailsWith<IllegalArgumentException> { SqlDump.restore(backend, dump) }
        assertFailsWith<IllegalArgumentException> { SqlDump.restore(NodeBackend(), "DROP TABLE account;") }
    }
}
