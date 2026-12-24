package com.goda87.ajedrez.server

import com.goda87.ajedrez.server.db.ServerDatabase

/**
 * The database as SQL text, each row's INSERT on one line: what the Durable Object copies to R2 each day.
 *
 * It is also the way back to the Ktor host: `sqlite3 ajedrez.db < dump.sql` gives the file `server/deploy/` runs
 * on, with `PRAGMA user_version` set so the JDBC driver does not migrate it again. [restore] loads it into an empty
 * Durable Object. Tables of the host's own (`ajedrez_*`, the platform's `_cf_*`) are left out.
 */
public object SqlDump {
    private const val HEADER = "-- Ajedrez backup"
    private const val VERSION_PREFIX = "PRAGMA user_version = "

    /** Leaves out SQLite's, the platform's (`_cf_*`, `__*`) and the host's own (`ajedrez_*`) objects. */
    private const val OWN_NAMES = "name NOT LIKE 'sqlite_%' AND name NOT LIKE '\\_cf\\_%' ESCAPE '\\' " +
        "AND name NOT LIKE 'ajedrez\\_%' ESCAPE '\\' AND name NOT LIKE '\\_\\_%' ESCAPE '\\'"

    public fun dump(backend: SqlBackend): String {
        val lines = mutableListOf(HEADER, "PRAGMA foreign_keys = OFF;", "BEGIN;")
        tables(backend).forEach { (name, create) ->
            // As written in the migration, comments and line breaks included: joined on one line, a `--` comment
            // would swallow the rest of the statement. Only INSERTs need to be one line each.
            lines += "$create;"
            val columns = backend.query("SELECT name FROM pragma_table_info(?)", arrayOf(name)).map { it[0].toString() }
            val list = columns.joinToString(", ") { quoteName(it) }
            backend.query("SELECT $list FROM ${quoteName(name)}", emptyArray()).forEach { row ->
                lines +=
                    "INSERT INTO ${quoteName(name)} ($list) VALUES (${row.joinToString(", ", transform = ::literal)});"
            }
        }
        // Indexes (unique ones are constraints too) and triggers of those tables, once the rows are in. A view's
        // `tbl_name` is its own name, not the tables it reads, so views are picked by name like the tables.
        val tableList = tables(backend).joinToString(", ") { "'" + it.first.replace("'", "''") + "'" }
        backend.query(
            "SELECT sql FROM sqlite_master WHERE sql IS NOT NULL AND (" +
                "(type IN ('index', 'trigger') AND tbl_name IN ($tableList)) OR (type = 'view' AND $OWN_NAMES)" +
                ") ORDER BY rowid",
            emptyArray(),
        ).forEach { lines += "${it[0]};" }
        lines += "$VERSION_PREFIX${ServerDatabase.Schema.version};"
        lines += "COMMIT;"
        return lines.joinToString("\n", postfix = "\n")
    }

    /**
     * Loads a [dump] into a database whose schema is up to date and that holds nothing yet. Refuses anything else:
     * restoring over live data would mix two histories.
     */
    public fun restore(backend: SqlBackend, dump: String) {
        val lines = dump.lines()
        require(lines.firstOrNull() == HEADER) { "Not an Ajedrez backup" }
        // A dump of another schema version would load into the wrong columns, or leave a newer schema's data out.
        val version = lines.firstOrNull {
            it.startsWith(VERSION_PREFIX)
        }?.removePrefix(VERSION_PREFIX)?.removeSuffix(";")
        require(version?.toLongOrNull() == ServerDatabase.Schema.version) {
            "The backup is of schema version $version, this server runs ${ServerDatabase.Schema.version}"
        }
        val tables = tables(backend).map { it.first }
        val rows = tables.sumOf { table ->
            backend.query("SELECT count(*) FROM ${quoteName(table)}", emptyArray()).single()[0].unsafeCast<Number>()
                .toLong()
        }
        require(rows == 0L) { "The database is not empty: restore only into a new one" }
        lines.filter { it.startsWith("INSERT INTO ") }.forEach { backend.execute(it.removeSuffix(";"), emptyArray()) }
    }

    /** The schema's tables in creation order, which is the order their foreign keys allow inserting in. */
    private fun tables(backend: SqlBackend): List<Pair<String, String>> = backend.query(
        "SELECT name, sql FROM sqlite_master WHERE type = 'table' AND $OWN_NAMES ORDER BY rowid",
        emptyArray(),
    ).map { it[0].toString() to it[1].toString() }

    private fun quoteName(name: String) = "\"" + name.replace("\"", "\"\"") + "\""

    /** A value as an SQL literal on one line: a newline inside text becomes `char(10)`, a NUL `char(0)`. */
    private fun literal(value: Any?): String = when {
        value == null -> {
            "NULL"
        }

        jsTypeOf(value) == "number" -> {
            value.toString()
        }

        jsTypeOf(value) == "string" -> {
            val text = value.unsafeCast<String>()
            "'" + text.replace("'", "''").replace("\r", "' || char(13) || '").replace("\n", "' || char(10) || '")
                .replace("\u0000", "' || char(0) || '") + "'"
        }

        else -> {
            error("Unexpected column value of type ${jsTypeOf(value)}")
        }
    }
}
