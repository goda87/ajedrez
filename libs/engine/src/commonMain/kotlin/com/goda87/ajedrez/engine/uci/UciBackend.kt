package com.goda87.ajedrez.engine.uci

/**
 * The raw engine process, one per platform: the Stockfish JNI/C++ library on Android, desktop and iOS, a Web
 * Worker running the npm build in the browser. [StockfishChessEngine] serialises every call.
 */
public interface UciBackend {
    public suspend fun setOption(name: String, value: String)

    /** Runs `position` + `go` and suspends until `bestmove`; [stop] makes it return early. */
    public suspend fun search(position: UciPosition, go: UciGo): UciSearchResult

    /** Asks a running [search] to finish now. Safe to call from any thread, and when nothing runs. */
    public fun stop()
}

public data class UciPosition(val fen: String, val moves: List<String>) {
    public val command: String
        get() = buildString {
            append("position fen ").append(fen)
            if (moves.isNotEmpty()) append(" moves ").append(moves.joinToString(" "))
        }
}

public data class UciGo(val depth: Int?, val moveTimeMillis: Long?, val nodes: Long?) {
    public val command: String
        get() = buildString {
            append("go")
            depth?.let { append(" depth ").append(it) }
            moveTimeMillis?.let { append(" movetime ").append(it) }
            nodes?.let { append(" nodes ").append(it) }
        }
}

/** [bestMove] is `(none)` when the position has no legal move. */
public data class UciSearchResult(val bestMove: String, val infos: List<UciInfo>)

/** One `info` line that carries a score. Scores are from the side to move's view, as UCI defines them. */
public data class UciInfo(
    val depth: Int,
    val multiPv: Int,
    val centipawns: Int?,
    val mate: Int?,
    val upperOrLowerBound: Boolean,
    val pv: List<String>,
)
