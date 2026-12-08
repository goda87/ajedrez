package com.goda87.ajedrez.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

// The browser is single-threaded: there is no IO pool to move work to.
internal actual val ioDispatcher: CoroutineDispatcher = Dispatchers.Default
