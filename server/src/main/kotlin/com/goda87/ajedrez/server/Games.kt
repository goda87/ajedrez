package com.goda87.ajedrez.server

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.pgnToken
import com.goda87.ajedrez.server.db.ServerDatabase
import io.ktor.http.HttpStatusCode
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import migrations.Game_card

/** Why a game ended, as `GameView.reason`. */
object GameReasons {
    fun of(result: GameResult): String = when (result) {
        is GameResult.Checkmate -> "CHECKMATE"
        is GameResult.Resignation -> "RESIGNATION"
        is GameResult.Timeout -> "TIMEOUT"
        GameResult.Stalemate -> "STALEMATE"
        GameResult.InsufficientMaterial -> "INSUFFICIENT_MATERIAL"
        GameResult.ThreefoldRepetition -> "THREEFOLD_REPETITION"
        GameResult.FiftyMoveRule -> "FIFTY_MOVE_RULE"
        GameResult.Agreement -> "AGREEMENT"
    }
}

/** Reactions are picked from this list (docs/SAFETY_PRIVACY.md: no free text). The app draws them. */
object Reactions {
    val ALL = setOf("hello", "good_move", "wow", "oops", "thinking", "good_game")
}

/**
 * Online games. The server is the referee (docs/SAFETY_PRIVACY.md): every move is checked with libs/chess against
 * the moves stored so far, and the game ends here — mate, draw rules, resignation, agreement, time per move.
 * Only its two players can load or act on a game; to anyone else it does not exist (404).
 */
class Games(private val database: ServerDatabase, private val clock: Clock, private val hub: EventHub) {
    /** Within the caller's transaction (accepting a challenge). */
    internal fun create(white: String, black: String, mode: GameMode, daysPerMove: Int?, now: Long): String {
        val id = UUID.randomUUID().toString()
        database.gameQueries.insertGame(
            id,
            white,
            black,
            mode.name,
            daysPerMove?.toLong(),
            Position.START.fen,
            now,
            now,
            now,
        )
        return id
    }

    fun list(profileId: String, status: GameStatus): List<GameView> {
        val now = clock.now().toEpochMilliseconds()
        database.gameQueries.overdueOf(profileId, now).executeAsList().forEach(::settleOverdue)
        return database.gameQueries.gamesOfPlayer(profileId, status.name, LIST_LIMIT).executeAsList()
            .map { row -> view(row, profileId, moves = emptyList()) }
    }

    fun get(gameId: String, profileId: String): GameView {
        settleIfOverdue(gameId, profileId)
        return database.transactionWithResult { load(gameId, profileId).let { view(it.row, profileId, it.moves) } }
    }

    /**
     * Plays [uci] as move number [ply] (from 0). Idempotent: sending again a move that was already played at that
     * ply returns the game as it is, so the app can retry after losing a response.
     */
    fun move(gameId: String, profileId: String, ply: Int, uci: String): GameView = act(gameId, profileId) { game ->
        val played = game.moves
        ensure(ply >= 0) { ApiProblem.badRequest() }
        if (ply < played.size) {
            val mine = (ply % 2 == 0) == (game.color == PlayerColor.WHITE)
            ensure(played[ply].uci == uci && mine) { ApiProblem.conflict(ErrorCodes.PLY_CONFLICT) }
            return@act emptyList()
        }
        ensure(game.row.status == GameStatus.ACTIVE.name) { ApiProblem.conflict(ErrorCodes.GAME_OVER) }
        ensure(ply == played.size) { ApiProblem.conflict(ErrorCodes.PLY_CONFLICT) }
        ensure(game.chess.position.sideToMove == game.color.side) { ApiProblem.conflict(ErrorCodes.NOT_YOUR_TURN) }
        val move = Move.parseUci(uci)
        ensure(move != null && game.chess.position.isLegal(move)) { ApiProblem.invalid(ErrorCodes.ILLEGAL_MOVE) }
        val san = game.chess.position.san(move)
        val next = game.chess.play(move)
        val now = clock.now().toEpochMilliseconds()
        database.gameQueries.insertMove(gameId, ply.toLong(), move.uci, san, now)
        database.gameQueries.afterMove(fen = next.position.fen, now = now, mover = game.color.name, id = gameId)
        val events = game.toBoth(ServerEvent.MovePlayed(gameId, PlayedMove(ply, move.uci, san), next.position.fen))
        events + (next.result?.let { finish(game, it, now) }.orEmpty())
    }

    fun resign(gameId: String, profileId: String): GameView = act(gameId, profileId) { game ->
        ensure(game.row.status == GameStatus.ACTIVE.name) { ApiProblem.conflict(ErrorCodes.GAME_OVER) }
        finish(game, GameResult.Resignation(game.color.side.opposite), clock.now().toEpochMilliseconds())
    }

    /** Offers a draw, or agrees to the one the opponent offered. The opponent moving instead declines it. */
    fun offerDraw(gameId: String, profileId: String): GameView = act(gameId, profileId) { game ->
        ensure(game.row.status == GameStatus.ACTIVE.name) { ApiProblem.conflict(ErrorCodes.GAME_OVER) }
        val now = clock.now().toEpochMilliseconds()
        when (game.row.draw_offered_by) {
            game.color.opposite.name -> {
                finish(game, GameResult.Agreement, now)
            }

            game.color.name -> {
                emptyList()
            }

            else -> {
                database.gameQueries.offerDraw(side = game.color.name, now = now, id = gameId)
                game.toBoth(ServerEvent.DrawOffered(gameId, game.color))
            }
        }
    }

    fun declineDraw(gameId: String, profileId: String): GameView = act(gameId, profileId) { game ->
        ensure(game.row.status == GameStatus.ACTIVE.name) { ApiProblem.conflict(ErrorCodes.GAME_OVER) }
        ensure(game.row.draw_offered_by == game.color.opposite.name) {
            ApiProblem.conflict(ErrorCodes.NO_DRAW_OFFER)
        }
        database.gameQueries.clearDrawOffer(now = clock.now().toEpochMilliseconds(), id = gameId)
        game.toBoth(ServerEvent.DrawDeclined(gameId))
    }

    /**
     * A predefined reaction to the opponent. Throttled ([REACTION_GAP], [MAX_REACTIONS] a game). When the two may no
     * longer play (one blocked the other, or left the club) it is accepted and dropped, so a block stays silent.
     */
    fun react(gameId: String, profileId: String, reactionId: String) {
        ensure(reactionId in Reactions.ALL) { ApiProblem.invalid(ErrorCodes.UNKNOWN_REACTION) }
        val events = database.writeTransaction {
            val game = load(gameId, profileId)
            val now = clock.now()
            val recent = database.gameQueries
                .reactionsSince(gameId, profileId, (now - REACTION_GAP).toEpochMilliseconds())
                .executeAsOne()
            val total = database.gameQueries.reactionsSince(gameId, profileId, 0).executeAsOne()
            ensure(recent == 0L && total < MAX_REACTIONS) {
                ApiProblem(HttpStatusCode.TooManyRequests, ErrorCodes.TOO_MANY_REQUESTS)
            }
            database.gameQueries.insertReaction(gameId, profileId, reactionId, now.toEpochMilliseconds())
            val opponent = game.opponent
            val allowed = database.profileQueries.mayPlay(from = profileId, to = opponent).executeAsOne() > 0
            if (allowed) listOf(opponent to ServerEvent.Reaction(gameId, game.color, reactionId)) else emptyList()
        }
        hub.publish(events)
    }

    /**
     * Before acting on or showing a game: only its players get past this (404), and only an overdue game costs a
     * write — a plain read never takes the write lock.
     */
    private fun settleIfOverdue(gameId: String, profileId: String) {
        val row = database.gameQueries.gameOfPlayer(gameId, profileId).executeAsOneOrNull()
        ensure(row != null) { ApiProblem.notFound() }
        val deadline = row.deadline
        if (row.status == GameStatus.ACTIVE.name && deadline != null && deadline <= clock.now().toEpochMilliseconds()) {
            settleOverdue(gameId)
        }
    }

    /** Ends a turn-based game whose side to move ran out of time, in its own transaction (checked again in it). */
    private fun settleOverdue(gameId: String) {
        val events = database.writeTransaction {
            val row = database.gameQueries.gameById(gameId).executeAsOneOrNull()
                ?.takeIf { it.status == GameStatus.ACTIVE.name }
            val deadline = row?.deadline
            if (row == null || deadline == null || deadline > clock.now().toEpochMilliseconds()) {
                return@writeTransaction emptyList()
            }
            val game = loaded(row, row.white_profile_id)
            finish(game, GameResult.Timeout(game.chess.position.sideToMove.opposite), deadline)
        }
        hub.publish(events)
    }

    private fun act(gameId: String, profileId: String, block: (Loaded) -> List<Pair<String, ServerEvent>>): GameView {
        settleIfOverdue(gameId, profileId)
        val (view, events) = database.writeTransaction {
            val events = block(load(gameId, profileId))
            val after = load(gameId, profileId)
            view(after.row, profileId, after.moves) to events
        }
        hub.publish(events)
        return view
    }

    private fun finish(game: Loaded, result: GameResult, now: Long): List<Pair<String, ServerEvent>> {
        val reason = GameReasons.of(result)
        database.gameQueries.finish(result = result.pgnToken, reason = reason, now = now, id = game.row.id)
        return game.toBoth(ServerEvent.GameFinished(game.row.id, result.pgnToken, reason))
    }

    private fun load(gameId: String, profileId: String): Loaded {
        val row = database.gameQueries.gameOfPlayer(gameId, profileId).executeAsOneOrNull()
        ensure(row != null) { ApiProblem.notFound() }
        return loaded(row, profileId)
    }

    private fun loaded(row: Game_card, profileId: String): Loaded {
        val moves = database.gameQueries.movesOf(row.id).executeAsList()
            .map { PlayedMove(it.ply.toInt(), it.uci, it.san) }
        val chess = Game.fromUci(Position.START.fen, moves.map { it.uci })
        val color = if (row.white_profile_id == profileId) PlayerColor.WHITE else PlayerColor.BLACK
        return Loaded(row, moves, chess, color)
    }

    private fun view(row: Game_card, profileId: String, moves: List<PlayedMove>): GameView {
        val turn = if (Position.fromFen(row.fen).sideToMove == Side.WHITE) PlayerColor.WHITE else PlayerColor.BLACK
        val active = row.status == GameStatus.ACTIVE.name
        val yourColor = if (row.white_profile_id == profileId) PlayerColor.WHITE else PlayerColor.BLACK
        return GameView(
            id = row.id,
            white = ProfileCard(row.white_profile_id, row.white_nickname, row.white_avatar),
            black = ProfileCard(row.black_profile_id, row.black_nickname, row.black_avatar),
            mode = GameMode.valueOf(row.mode),
            daysPerMove = row.days_per_move?.toInt(),
            status = GameStatus.valueOf(row.status),
            result = row.result,
            reason = row.result_reason,
            fen = row.fen,
            turn = turn,
            yourColor = yourColor,
            drawOfferedBy = row.draw_offered_by?.let(PlayerColor::valueOf),
            moveDeadline = if (active) row.deadline else null,
            updatedAt = row.updated_at,
            yourTurn = active && turn == yourColor,
            moves = moves,
        )
    }

    private data class Loaded(
        val row: Game_card,
        val moves: List<PlayedMove>,
        val chess: Game,
        val color: PlayerColor,
    ) {
        val opponent: String get() = if (color == PlayerColor.WHITE) row.black_profile_id else row.white_profile_id

        fun toBoth(event: ServerEvent) = listOf(row.white_profile_id to event, row.black_profile_id to event)
    }

    companion object {
        const val MAX_DAYS_PER_MOVE = 7
        const val MAX_REACTIONS = 30L
        val REACTION_GAP = 2.seconds
        private const val LIST_LIMIT = 100L
    }
}

private val PlayerColor.side: Side get() = if (this == PlayerColor.WHITE) Side.WHITE else Side.BLACK
private val PlayerColor.opposite: PlayerColor get() = if (this ==
    PlayerColor.WHITE
) {
    PlayerColor.BLACK
} else {
    PlayerColor.WHITE
}

private val Game_card.deadline: Long? get() = days_per_move?.let { turn_started_at + it.days.inWholeMilliseconds }
