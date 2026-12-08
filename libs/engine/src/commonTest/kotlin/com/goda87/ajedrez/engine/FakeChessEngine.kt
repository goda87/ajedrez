package com.goda87.ajedrez.engine

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position

/** Returns scripted lines; [bestMove] plays the first one (or the first legal move). */
internal class FakeChessEngine(private val lines: (Position) -> List<EngineLine>) : ChessEngine {
    val calls = mutableListOf<Position>()

    override suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int?): Move {
        calls += game.position
        return lines(game.position).firstOrNull()?.firstMove ?: game.position.legalMoves.first()
    }

    override suspend fun analyse(position: Position, limits: SearchLimits, lines: Int): List<EngineLine> {
        calls += position
        return lines(position).take(lines)
    }
}
