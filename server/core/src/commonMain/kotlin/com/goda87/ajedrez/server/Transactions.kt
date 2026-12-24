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
 * In a Durable Object there is one thread and no `BEGIN` at all, so the lock is a harmless no-op write. There the
 * transaction itself is a nested `transactionSync` ([atomically]): a failure inside rolls back what it wrote, even
 * though the request around it goes on to answer with that failure's error and commits.
 */
public fun <T> ServerDatabase.writeTransaction(block: () -> T): T = atomically {
    transactionWithResult {
        lockQueries.takeWriteLock()
        block()
    }
}

/** Runs [block] all or nothing where SQLDelight's own transaction cannot: a no-op on the JVM. */
internal expect fun <T> ServerDatabase.atomically(block: () -> T): T
