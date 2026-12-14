package com.goda87.ajedrez.server

import com.goda87.ajedrez.server.db.ServerDatabase

/**
 * A transaction that reads and then writes: use it instead of `transactionWithResult` for those.
 *
 * SQLDelight opens every transaction with a plain (deferred) `BEGIN`. One that reads first and writes later cannot
 * wait for a concurrent writer: SQLite aborts it with `SQLITE_BUSY` at once, ignoring the busy timeout, and the
 * client gets a 500 (two families redeeming the last use, a double-tapped link code). Writing nothing first takes
 * the write lock before any read, and waiting for that lock does honour the busy timeout.
 *
 * In a Durable Object there is one thread and no `BEGIN` at all: the host runs each request in
 * `transactionSync`, and this lock is a harmless no-op write.
 */
public fun <T> ServerDatabase.writeTransaction(block: () -> T): T = transactionWithResult {
    lockQueries.takeWriteLock()
    block()
}
