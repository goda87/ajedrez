package com.goda87.ajedrez.engine

import com.goda87.ajedrez.engine.uci.UciBackend
import com.goda87.ajedrez.engine.uci.UciGo
import com.goda87.ajedrez.engine.uci.UciPosition
import com.goda87.ajedrez.engine.uci.UciSearchResult
import kotlinx.coroutines.CompletableDeferred

/** Answers each search with [answer]; with [hang], searches wait until [stop] like a real infinite search. */
internal class FakeUciBackend(var answer: (UciPosition) -> UciSearchResult) : UciBackend {
    val options = mutableListOf<Pair<String, String>>()
    val positions = mutableListOf<UciPosition>()
    val gos = mutableListOf<UciGo>()
    var hang = false
    var stops = 0
    val searchStarted = CompletableDeferred<Unit>()
    private var stopSignal = CompletableDeferred<Unit>()

    /** When set, `setoption` waits for it, like a worker still loading. */
    var optionsReady: CompletableDeferred<Unit>? = null
    val optionStarted = CompletableDeferred<Unit>()

    override suspend fun setOption(name: String, value: String) {
        optionStarted.complete(Unit)
        optionsReady?.await()
        options += name to value
    }

    override suspend fun search(position: UciPosition, go: UciGo): UciSearchResult {
        positions += position
        gos += go
        searchStarted.complete(Unit)
        if (hang) {
            stopSignal.await()
            stopSignal = CompletableDeferred()
        }
        return answer(position)
    }

    override fun stop() {
        stops++
        stopSignal.complete(Unit)
    }
}
