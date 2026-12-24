package com.goda87.ajedrez.engine

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.coroutines.DefaultDispatcher
import com.goda87.ajedrez.engine.uci.UciBackend
import com.goda87.ajedrez.engine.uci.UciGo
import com.goda87.ajedrez.engine.uci.UciInfo
import com.goda87.ajedrez.engine.uci.UciParser
import com.goda87.ajedrez.engine.uci.UciPosition
import com.goda87.ajedrez.engine.uci.UciSearchResult
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** [ChessEngine] on top of a Stockfish [UciBackend]. One per app: the native engine is a process-wide singleton. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
public class StockfishChessEngine(
    private val backend: UciBackend,
    @DefaultDispatcher dispatcher: CoroutineDispatcher,
) : ChessEngine {
    // Searches run here rather than in the caller, so a cancelled caller can stop the engine and wait for it.
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()
    private var options = emptyMap<String, String>()

    override suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int?): Move {
        val position = game.position
        require(position.legalMoves.isNotEmpty()) { "No legal move in ${position.fen}" }
        val strength = if (elo == null) {
            mapOf(LIMIT_STRENGTH to "false")
        } else {
            val clamped = elo.coerceIn(EngineStrength.MIN_ELO, EngineStrength.MAX_ELO)
            mapOf(LIMIT_STRENGTH to "true", UCI_ELO to clamped.toString())
        }
        val uciPosition = UciPosition(game.initialPosition.fen, game.moves.map { it.uci })
        val result = search(strength + (MULTI_PV to "1"), uciPosition, limits)
        // A weakened or interrupted engine still answers with a legal move; anything else is a bug worth seeing.
        return Move.parseUci(result.bestMove)?.takeIf(position::isLegal)
            ?: error("Engine answered '${result.bestMove}' in ${position.fen}")
    }

    override suspend fun analyse(position: Position, limits: SearchLimits, lines: Int): List<EngineLine> {
        if (position.legalMoves.isEmpty()) return emptyList()
        val multiPv = lines.coerceIn(1, position.legalMoves.size)
        val result = search(
            mapOf(LIMIT_STRENGTH to "false", MULTI_PV to multiPv.toString()),
            UciPosition(position.fen, emptyList()),
            limits,
        )
        return linesOf(result, position, multiPv)
    }

    private suspend fun search(
        wanted: Map<String, String>,
        position: UciPosition,
        limits: SearchLimits,
    ): UciSearchResult = mutex.withLock {
        val effective = if (limits.isEmpty) SearchLimits.DEFAULT else limits
        val go = UciGo(effective.depth, effective.moveTimeMillis, effective.nodes)
        // Completed when the caller gives up: a search that has not been sent yet is then not sent at all (a `stop`
        // sent before `go` is ignored, and the engine would think for the whole limit holding the mutex).
        val abandoned = Job()
        val running = scope.async {
            try {
                for ((name, value) in wanted) {
                    if (options[name] != value) {
                        backend.setOption(name, value)
                        options = options + (name to value)
                    }
                }
                if (abandoned.isCompleted) {
                    UciSearchResult(UciParser.NO_MOVE, emptyList())
                } else {
                    backend.search(position, go)
                }
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Throwable,
            ) {
                // The backend may have restarted (a crashed Web Worker): its options are the defaults again, so a
                // weakened bot must not silently play at full strength. Send them all next time. Here, not around
                // `await`: when the caller gave up, it only joins, and a join does not rethrow.
                options = emptyMap()
                throw e
            }
        }
        try {
            running.await()
        } catch (e: CancellationException) {
            // Leave the engine idle for the next caller: stop it and wait for its `bestmove`.
            abandoned.complete()
            backend.stop()
            withContext(NonCancellable) { running.join() }
            throw e
        }
    }

    private fun linesOf(result: UciSearchResult, position: Position, multiPv: Int): List<EngineLine> {
        // The last complete line reported for each multipv slot is the deepest one.
        val latest = result.infos
            .filter { !it.upperOrLowerBound && it.pv.isNotEmpty() }
            .groupBy { it.multiPv }
            .mapValues { (_, infos) -> infos.last() }
        return (1..multiPv).mapNotNull { slot -> latest[slot]?.toLine(position) }
    }

    private fun UciInfo.toLine(position: Position): EngineLine? {
        val moves = pvMoves(position, pv)
        if (moves.isEmpty()) return null
        val score = mate?.let { EngineScore.Mate(it) } ?: EngineScore.Centipawns(centipawns ?: 0)
        return EngineLine(moves, score, depth)
    }

    /** The legal prefix of [pv]: engines may append garbage, or `(none)`, after the last real move. */
    private fun pvMoves(start: Position, pv: List<String>): List<Move> {
        val moves = mutableListOf<Move>()
        var position = start
        for (uci in pv) {
            val move = Move.parseUci(uci)?.takeIf(position::isLegal) ?: break
            moves += move
            position = position.play(move)
        }
        return moves
    }

    private companion object {
        const val LIMIT_STRENGTH = "UCI_LimitStrength"
        const val UCI_ELO = "UCI_Elo"
        const val MULTI_PV = "MultiPV"
    }
}
