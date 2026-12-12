package com.goda87.ajedrez.online.presentation

import com.goda87.ajedrez.online.domain.OnlineChallenge
import com.goda87.ajedrez.online.domain.OnlineCircleRepository
import com.goda87.ajedrez.online.domain.OnlineColor
import com.goda87.ajedrez.online.domain.OnlineException
import com.goda87.ajedrez.online.domain.OnlineGame
import com.goda87.ajedrez.online.domain.OnlineGamesRepository
import com.goda87.ajedrez.online.domain.OnlineIdentity
import com.goda87.ajedrez.online.domain.OnlineMate
import com.goda87.ajedrez.online.domain.OnlineMode
import com.goda87.ajedrez.online.domain.OnlineMove
import com.goda87.ajedrez.online.domain.OnlineProblem
import com.goda87.ajedrez.online.domain.OnlineUpdate
import com.goda87.ajedrez.online.domain.ReportReason
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

object Fens {
    const val START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
    const val AFTER_E4 = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
}

val CARLA = OnlineMate("c", "Carla", "pawn-blue", sibling = false)

fun game(id: String = "g", yourTurn: Boolean = true) = OnlineGame(
    id = id,
    opponent = CARLA,
    myColor = OnlineColor.WHITE,
    mode = OnlineMode.TURN,
    daysPerMove = null,
    finished = false,
    result = null,
    reason = null,
    fen = Fens.START,
    yourTurn = yourTurn,
    drawOfferedByOpponent = false,
    drawOfferedByMe = false,
    moveDeadline = null,
    clock = null,
    updatedAt = 0,
    moves = emptyList(),
)

class FakeOnlinePlay : OnlineCircleRepository, OnlineGamesRepository {
    override val identity = MutableStateFlow<OnlineIdentity?>(OnlineIdentity("a", "Alba", "knight-red"))
    var mates = listOf(CARLA)
    var challenges = listOf<OnlineChallenge>()
    var games = mutableMapOf<String, OnlineGame>()
    val updates = MutableSharedFlow<OnlineUpdate>(extraBufferCapacity = 8)
    val calls = mutableListOf<String>()
    var failWith: OnlineProblem? = null

    private fun call(name: String) {
        calls += name
        failWith?.let {
            failWith = null
            throw OnlineException(it)
        }
    }

    override suspend fun mates(): List<OnlineMate> = mates.also { call("mates") }

    override suspend fun challenges(): List<OnlineChallenge> = challenges.also { call("challenges") }

    override suspend fun challenge(mateId: String, mode: OnlineMode, daysPerMove: Int?) =
        call("challenge $mateId $mode $daysPerMove")

    override suspend fun accept(challengeId: String): String {
        call("accept $challengeId")
        return "new-game"
    }

    override suspend fun decline(challengeId: String) = call("decline $challengeId")

    override suspend fun cancel(challengeId: String) = call("cancel $challengeId")

    override suspend fun block(mateId: String) = call("block $mateId")

    override suspend fun report(mateId: String, reason: ReportReason, gameId: String?) =
        call("report $mateId ${reason.id} $gameId")

    override suspend fun games(finished: Boolean): List<OnlineGame> = games.values.toList().also { call("games") }

    override suspend fun game(gameId: String): OnlineGame {
        call("game $gameId")
        return games.getValue(gameId)
    }

    override suspend fun move(gameId: String, ply: Int, uci: String): OnlineGame {
        call("move $gameId $ply $uci")
        val next = games.getValue(
            gameId,
        ).copy(fen = Fens.AFTER_E4, yourTurn = false, moves = listOf(OnlineMove(ply, uci, "e4")))
        games[gameId] = next
        return next
    }

    override suspend fun resign(gameId: String): OnlineGame {
        call("resign $gameId")
        return games.getValue(gameId).copy(finished = true, result = "0-1", reason = "RESIGNATION", yourTurn = false)
    }

    override suspend fun offerDraw(gameId: String): OnlineGame {
        call("draw $gameId")
        return games.getValue(gameId).copy(drawOfferedByMe = true)
    }

    override suspend fun declineDraw(gameId: String): OnlineGame {
        call("declineDraw $gameId")
        return games.getValue(gameId)
    }

    override suspend fun react(gameId: String, reactionId: String) = call("react $gameId $reactionId")

    override fun updates(): Flow<OnlineUpdate> = updates
}
