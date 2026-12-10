package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import kotlinx.coroutines.CompletableDeferred

/** Plays the first legal move, or waits for [gate] when set (to change the game while the bot "thinks"). */
class FakeBotPlayer : BotPlayer {
    override val bots: List<BotInfo> = listOf(BotInfo("ant", 150), BotInfo("robot", 3000))
    var gate: CompletableDeferred<Unit>? = null
    val asked = mutableListOf<Game>()

    override suspend fun chooseMove(botId: String, game: Game): Move {
        asked += game
        gate?.await()
        return game.position.legalMoves.first()
    }
}
