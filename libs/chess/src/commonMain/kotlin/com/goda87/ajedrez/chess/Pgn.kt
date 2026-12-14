package com.goda87.ajedrez.chess

internal object Pgn {
    private const val LINE_WIDTH = 80

    // The closing `\]` is escaped: Kotlin/JS compiles regexes with the `u` flag, which rejects a lone `]`.
    private val TAG = Regex("""^\s*\[(\w+)\s+"((?:[^"\\]|\\.)*)"\s*\]\s*$""")
    private val MOVE_NUMBER = Regex("""^\d+\.+$""")
    private val NUMBER_AND_MOVE = Regex("""^(\d+\.+)(\S+)$""")
    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")

    fun write(game: Game, tags: Map<String, String>): String {
        val result = game.result?.pgnToken ?: "*"
        val all = linkedMapOf(
            "Event" to "?",
            "Site" to "?",
            "Date" to "????.??.??",
            "Round" to "?",
            "White" to "?",
            "Black" to "?",
            "Result" to result,
        )
        all.putAll(tags)
        all["Result"] = result
        if (game.initialPosition != Position.START) {
            all["SetUp"] = "1"
            all["FEN"] = game.initialPosition.fen
        }
        val header = all.entries.joinToString("\n") { (key, value) -> "[$key \"${escape(value)}\"]" }

        val tokens = mutableListOf<String>()
        val start = game.initialPosition
        game.sanMoves.forEachIndexed { i, san ->
            val whiteToMove = (start.sideToMove == Side.WHITE) == (i % 2 == 0)
            val number = start.fullmoveNumber + (i + if (start.sideToMove == Side.BLACK) 1 else 0) / 2
            when {
                whiteToMove -> tokens += "$number."
                i == 0 -> tokens += "$number..."
            }
            tokens += san
        }
        tokens += result
        return header + "\n\n" + wrap(tokens) + "\n"
    }

    fun read(pgn: String): Game {
        val (tags, movetext) = firstGame(pgn)
        var game = Game.new(tags["FEN"]?.let { Position.fromFen(it) } ?: Position.START)
        var resultToken: String? = null
        for (token in tokenize(stripCommentsAndVariations(movetext))) {
            if (token in RESULT_TOKENS) {
                resultToken = token
                break
            }
            if (!token.startsWith("$") && !MOVE_NUMBER.matches(token)) game = game.playSan(token)
        }
        return withDeclaredResult(game, resultToken ?: tags["Result"])
    }

    /** The tags and movetext of the file's first game. */
    private fun firstGame(pgn: String): Pair<Map<String, String>, String> {
        val tags = mutableMapOf<String, String>()
        val movetext = StringBuilder()
        for (line in pgn.lines()) {
            val tag = TAG.matchEntire(line)
            when {
                // A tag after the movetext starts the next game of the file: only the first is read.
                tag != null && movetext.isNotBlank() -> break

                tag != null -> tags[tag.groupValues[1]] = unescape(tag.groupValues[2])

                // `;` comments are left to stripCommentsAndVariations: a `;` inside `{…}` is plain comment text.
                !line.trimStart().startsWith("%") -> movetext.append(line).append('\n')
            }
        }
        return tags to movetext.toString()
    }

    /** A decisive result without mate in the movetext is recorded as a resignation: PGN does not say why. */
    private fun withDeclaredResult(game: Game, token: String?): Game = when {
        game.isOver -> game
        token == "1-0" -> game.resign(Side.BLACK)
        token == "0-1" -> game.resign(Side.WHITE)
        token == "1/2-1/2" -> game.agreeDraw()
        else -> game
    }

    private fun escape(value: String): String = value.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun unescape(value: String): String = value.replace("\\\"", "\"").replace("\\\\", "\\")

    /**
     * Removes `{…}` and `;…` comments and `(…)` variations. Each leaves a space behind, so a comment written
     * without spaces (`1. e4{good}e5`) still separates the moves around it.
     */
    private fun stripCommentsAndVariations(text: String): String {
        val out = StringBuilder()
        var depth = 0
        var inComment = false
        var inLineComment = false
        for (c in text) {
            when {
                inComment -> {
                    if (c == '}') {
                        inComment = false
                        out.append(' ')
                    }
                }

                inLineComment -> {
                    if (c == '\n') {
                        inLineComment = false
                        out.append(' ')
                    }
                }

                c == '{' -> {
                    inComment = true
                }

                c == ';' -> {
                    inLineComment = true
                }

                c == '(' -> {
                    depth++
                }

                c == ')' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    out.append(' ')
                }

                depth == 0 -> {
                    out.append(c)
                }
            }
        }
        return out.toString()
    }

    private fun tokenize(text: String): List<String> =
        text.split(Regex("""\s+""")).filter { it.isNotEmpty() }.flatMap { token ->
            // `1.e4` → `1.`, `e4`
            val m = if (MOVE_NUMBER.matches(token)) null else NUMBER_AND_MOVE.matchEntire(token)
            if (m == null ||
                m.groupValues[2] in RESULT_TOKENS
            ) {
                listOf(token)
            } else {
                listOf(m.groupValues[1], m.groupValues[2])
            }
        }

    private fun wrap(tokens: List<String>): String {
        val lines = mutableListOf<String>()
        val line = StringBuilder()
        for (t in tokens) {
            if (line.isNotEmpty() && line.length + 1 + t.length > LINE_WIDTH) {
                lines += line.toString()
                line.clear()
            }
            if (line.isNotEmpty()) line.append(' ')
            line.append(t)
        }
        if (line.isNotEmpty()) lines += line.toString()
        return lines.joinToString("\n")
    }
}
