package com.goda87.ajedrez.arena

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.pgnToken
import com.goda87.ajedrez.engine.bots.ChessBot

/** One finished game: [whiteScore] is 1, ½ or 0. */
internal data class GameRecord(val white: String, val black: String, val whiteScore: Double, val plies: Int) {
    fun toLine(): String = listOf(white, black, whiteScore, plies).joinToString("\t")

    companion object {
        fun parse(line: String): GameRecord? {
            val fields = line.split('\t').takeIf { it.size == FIELDS } ?: return null
            val score = fields[SCORE].toDoubleOrNull()
            val plies = fields[PLIES].toIntOrNull()
            return if (score != null && plies != null) GameRecord(fields[0], fields[1], score, plies) else null
        }

        private const val FIELDS = 4
        private const val SCORE = 2
        private const val PLIES = 3
    }
}

/** Plays one game to the end. Games that drag on are adjudicated a draw: bots this weak rarely convert. */
internal suspend fun playGame(white: ChessBot, black: ChessBot, maxPlies: Int = MatchRules.MAX_PLIES): Game {
    var game = Game.new()
    while (!game.isOver && game.moves.size < maxPlies) {
        val bot = if (game.position.sideToMove == Side.WHITE) white else black
        game = game.play(bot.chooseMove(game))
    }
    return game
}

internal val Game.whiteScore: Double
    get() = when (result?.winner) {
        Side.WHITE -> 1.0
        Side.BLACK -> 0.0
        null -> MatchRules.DRAW
    }

/** For logs: `1-0`, or `*` for an adjudicated game. */
internal val Game.resultToken: String get() = result?.pgnToken ?: "*"

private object MatchRules {
    const val MAX_PLIES = 300
    const val DRAW = 0.5
}
