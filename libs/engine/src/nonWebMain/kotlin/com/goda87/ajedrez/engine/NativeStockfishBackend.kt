package com.goda87.ajedrez.engine

import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.engine.uci.UciBackend
import com.goda87.ajedrez.engine.uci.UciGo
import com.goda87.ajedrez.engine.uci.UciInfo
import com.goda87.ajedrez.engine.uci.UciPosition
import com.goda87.ajedrez.engine.uci.UciSearchResult
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import fr.axl_lvy.stockfish_multiplatform.Bound
import fr.axl_lvy.stockfish_multiplatform.Score
import fr.axl_lvy.stockfish_multiplatform.SearchInfo
import fr.axl_lvy.stockfish_multiplatform.StockfishEngine
import fr.axl_lvy.stockfish_multiplatform.getStockfish
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Stockfish 18 "lite" (small NNUE net bundled in the artifact, nothing downloaded at runtime) through
 * Stockfish-Multiplatform's JNI/C++ bridge. Reading engine output blocks a thread, hence [io].
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
public class NativeStockfishBackend(
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : UciBackend {
    // Set once started; read by stop() from another thread.
    @Volatile
    private var engine: StockfishEngine? = null

    private suspend fun engine(): StockfishEngine = engine ?: getStockfish().also { engine = it }

    override suspend fun setOption(name: String, value: String): Unit = withContext(io) {
        engine().setOption(name, value)
    }

    override suspend fun search(position: UciPosition, go: UciGo): UciSearchResult = withContext(io) {
        val sf = engine()
        sf.setPosition(position.fen, position.moves)
        val result = sf.search(depth = go.depth, moveTime = go.moveTimeMillis, nodes = go.nodes)
        UciSearchResult(result.bestMove, result.info.mapNotNull { it.toUciInfo() })
    }

    override fun stop() {
        engine?.stop()
    }

    private fun SearchInfo.toUciInfo(): UciInfo? {
        val score = score ?: return null
        return UciInfo(
            depth = depth ?: 0,
            multiPv = multiPV ?: 1,
            centipawns = (score as? Score.Cp)?.centipawns,
            mate = (score as? Score.Mate)?.moves,
            upperOrLowerBound = bound == Bound.LOWER || bound == Bound.UPPER,
            pv = pv,
        )
    }
}
