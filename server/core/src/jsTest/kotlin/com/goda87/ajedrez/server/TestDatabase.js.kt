package com.goda87.ajedrez.server

import com.goda87.ajedrez.server.db.ServerDatabase

@Suppress("UnusedParameter", "UnusedPrivateProperty") // An external declaration: the parameters are JavaScript's.
@JsModule("node:sqlite")
@JsNonModule
private external object NodeSqlite {
    class DatabaseSync(path: String) {
        fun prepare(sql: String): dynamic

        fun exec(sql: String)
    }
}

/** Node's built-in SQLite (Node ≥ 22) behind the same driver a Durable Object uses: the JS half of the tests. */
internal class NodeBackend : SqlBackend {
    private val db = NodeSqlite.DatabaseSync(":memory:")

    override fun query(sql: String, args: Array<Any?>): Array<Array<Any?>> {
        val statement = db.prepare(sql)
        statement.setReturnArrays(true)
        return statement.all.apply(statement, args).unsafeCast<Array<Array<Any?>>>()
    }

    override fun execute(sql: String, args: Array<Any?>): Long {
        val statement = db.prepare(sql)
        val result = statement.run.apply(statement, args)
        return result.changes.unsafeCast<Number>().toLong()
    }

    /** A whole SQL script at once, as the `sqlite3` shell runs one. */
    fun load(script: String) = db.exec(script)

    override fun begin() = db.exec("BEGIN")

    override fun commit() = db.exec("COMMIT")

    override fun rollback() = db.exec("ROLLBACK")
}

internal actual fun testDatabase(): ServerDatabase = SyncSqlDriver(NodeBackend()).migrateServerDatabase()
