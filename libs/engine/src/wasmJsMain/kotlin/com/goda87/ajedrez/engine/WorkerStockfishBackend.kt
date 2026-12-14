@file:OptIn(ExperimentalWasmJsInterop::class)

package com.goda87.ajedrez.engine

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
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Stockfish 18 lite, single-threaded npm build, in a Web Worker served by our own web app (`stockfish/` next to
 * `index.html`, fetched at build time by `apps/web-app`). Single-threaded on purpose: the multi-threaded build needs
 * SharedArrayBuffer, i.e. COOP/COEP headers on every host, and a child's game does not need the extra strength.
 * Nothing is loaded from a CDN: the app makes no third-party requests (`docs/SAFETY_PRIVACY.md`).
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
public class WorkerStockfishBackend : UciBackend {
    private var lines = Channel<String>(Channel.UNLIMITED)
    private var worker: JsAny? = null

    private suspend fun worker(): JsAny = worker ?: startWorker(WORKER_URL.toJsString()).also { started ->
        val output = Channel<String>(Channel.UNLIMITED)
        lines = output
        worker = started
        onWorkerLine(started) { line -> output.trySend(line.toString()) }
        // A worker that cannot load (a missing file) or that crashes never answers again: fail the search that waits
        // for it, so the caller falls back (the bots have a Kotlin move, the coach goes quiet), and start a new
        // worker next time instead of waiting for ever.
        onWorkerError(started) { message ->
            if (worker === started) worker = null
            terminate(started)
            output.close(IllegalStateException("The Stockfish worker failed: $message"))
        }
        post(started, "uci")
        readUntil { it == "uciok" }
    }

    override suspend fun setOption(name: String, value: String) {
        val w = worker()
        post(w, "setoption name $name value $value")
        post(w, "isready")
        readUntil { it == "readyok" }
    }

    override suspend fun search(position: UciPosition, go: UciGo): UciSearchResult {
        val w = worker()
        post(w, position.command)
        post(w, go.command)
        val infos = mutableListOf<UciInfo>()
        var best: String = UciParser.NO_MOVE
        readUntil { line ->
            UciParser.info(line)?.let(infos::add)
            if (UciParser.isBestMove(line)) best = UciParser.bestMove(line)
            UciParser.isBestMove(line)
        }
        return UciSearchResult(best, infos)
    }

    override fun stop() {
        worker?.let { post(it, "stop") }
    }

    /**
     * A worker that stops answering without an error event would hold the engine's mutex for ever: after
     * [READ_TIMEOUT] it is thrown away and the search fails, so the caller falls back and the next search starts a
     * fresh worker.
     */
    private suspend fun readUntil(done: (String) -> Boolean) {
        val answered = withTimeoutOrNull(READ_TIMEOUT) {
            while (true) {
                if (done(lines.receive())) break
            }
        }
        if (answered == null) {
            worker?.let(::terminate)
            worker = null
            lines.close()
            error("The Stockfish worker did not answer in $READ_TIMEOUT")
        }
    }

    private companion object {
        const val WORKER_URL = "stockfish/stockfish-18-lite-single.js"

        // Far above any search the app asks for (bots think for a few seconds, the coach to a small depth).
        val READ_TIMEOUT = 60.seconds
    }
}

@JsFun("(url) => new Worker(url)")
private external fun startWorker(url: JsString): JsAny

@JsFun(
    """(worker, onLine) => {
  worker.onmessage = (e) => { if (typeof e.data === 'string') onLine(e.data); };
}""",
)
private external fun onWorkerLine(worker: JsAny, onLine: (JsString) -> Unit)

@JsFun(
    """(worker, onError) => {
  worker.onerror = (e) => { e.preventDefault(); onError(String((e && e.message) || 'error')); };
  worker.onmessageerror = () => onError('unreadable message');
}""",
)
private external fun onWorkerError(worker: JsAny, onError: (JsString) -> Unit)

@JsFun("(worker) => worker.terminate()")
private external fun terminate(worker: JsAny)

@JsFun("(worker, line) => worker.postMessage(line)")
private external fun postLine(worker: JsAny, line: JsString)

private fun post(worker: JsAny, line: String) = postLine(worker, line.toJsString())
