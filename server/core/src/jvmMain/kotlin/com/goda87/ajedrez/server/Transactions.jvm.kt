package com.goda87.ajedrez.server

import com.goda87.ajedrez.server.db.ServerDatabase

// JDBC runs real `BEGIN`/`ROLLBACK`: SQLDelight's transaction is enough.
internal actual fun <T> ServerDatabase.atomically(block: () -> T): T = block()
