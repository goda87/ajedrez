package com.goda87.ajedrez.arena

import com.goda87.ajedrez.engine.NativeStockfishBackend
import kotlinx.coroutines.Dispatchers

/** The same Stockfish build the desktop and mobile apps ship, so the arena measures what children play against. */
internal fun nativeBackend() = NativeStockfishBackend(Dispatchers.IO)
