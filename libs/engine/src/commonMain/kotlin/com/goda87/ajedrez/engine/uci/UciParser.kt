package com.goda87.ajedrez.engine.uci

/** Parses the engine lines the browser backend reads itself (the native library parses its own). */
internal object UciParser {
    fun isBestMove(line: String): Boolean = line.startsWith("bestmove")

    fun bestMove(line: String): String = line.split(' ').getOrNull(1) ?: NO_MOVE

    /** `null` for info lines without a score (`info string …`, `currmove`, …). */
    fun info(line: String): UciInfo? {
        if (!line.startsWith("info ")) return null
        val tokens = line.split(' ').filter { it.isNotEmpty() }
        var depth: Int? = null
        var multiPv = 1
        var centipawns: Int? = null
        var mate: Int? = null
        var bound = false
        var pv = emptyList<String>()
        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> {
                    depth = tokens.getOrNull(++i)?.toIntOrNull()
                }

                "multipv" -> {
                    multiPv = tokens.getOrNull(++i)?.toIntOrNull() ?: 1
                }

                "score" -> {
                    when (tokens.getOrNull(++i)) {
                        "cp" -> centipawns = tokens.getOrNull(++i)?.toIntOrNull()
                        "mate" -> mate = tokens.getOrNull(++i)?.toIntOrNull()
                    }
                }

                "lowerbound", "upperbound" -> {
                    bound = true
                }

                "pv" -> {
                    pv = tokens.subList(i + 1, tokens.size)
                    i = tokens.size
                }
            }
            i++
        }
        if (depth == null || (centipawns == null && mate == null)) return null
        return UciInfo(depth, multiPv, centipawns, mate, bound, pv)
    }

    const val NO_MOVE: String = "(none)"
}
