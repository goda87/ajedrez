package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.GameMode
import com.goda87.ajedrez.api.GameStatus
import com.goda87.ajedrez.api.GameView
import com.goda87.ajedrez.api.PlayedMove
import com.goda87.ajedrez.api.PlayerColor
import com.goda87.ajedrez.api.ProfileCard
import com.goda87.ajedrez.api.ServerEvent
import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chess.pgnToken
import com.goda87.ajedrez.server.db.ServerDatabase
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid
import migrations.Game_card

/** Why a game ended, as `GameView.reason`. */
public object GameReasons {
    public fun of(result: GameResult): String = when (result) {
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
public object Reactions {
    public val ALL: Set<String> = setOf("hello", "good_move", "wow", "oops", "thinking", "good_game")
}

/**
 * Online games. The server is the referee (docs/SAFETY_PRIVACY.md): every move is checked with libs/chess against
 * the moves stored so far, and the game ends here — mate, draw rules, resignation, agreement, time per move.
 * Only its two players can load or act on a game; to anyone else it does not exist (404).
 */
public class Games(
    private val database: ServerDatabase,
    private val clock: Clock,
    private val hub: EventSink,
    private val presence: Presence,
) {
    /** Within the caller's transaction (accepting a challenge). */
    internal fun create(white: String, black: String, mode: GameMode, daysPerMove: Int?, now: Long): String {
        val id = Uuid.random().toString()
        val clockMs = LIVE_CLOCK.inWholeMilliseconds.takeIf { mode == GameMode.LIVE }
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
            clockMs,
            clockMs,
        )
        return id
    }

    public fun list(profileId: String, status: GameStatus): List<GameView> {
        val now = clock.now().toEpochMilliseconds()
        database.gameQueries.dueCandidatesOf(profileId, now).executeAsList()
            .filter { due(it, now) != null }
            .forEach { settle(it.id) }
        return database.gameQueries.gamesOfPlayer(profileId, status.name, LIST_LIMIT).executeAsList()
            .map { row -> view(row, profileId, moves = emptyList()) }
    }

    public fun get(gameId: String, profileId: String): GameView {
        settleIfDue(gameId, profileId)
        return database.transactionWithResult { load(gameId, profileId).let { view(it.row, profileId, it.moves) } }
    }

    /**
     * Plays [uci] as move number [ply] (from 0). Idempotent: sending again a move that was already played at that
     * ply returns the game as it is, so the app can retry after losing a response.
     */
    public fun move(gameId: String, profileId: String, ply: Int, uci: String): GameView {
        var settled = false
        val view = act(gameId, profileId) { game -> play(game, ply, uci) { settled = true } }
        // Something fell due while waiting for the write lock (a flag, a fallback to turn-based): it was applied;
        // now the move meets the game as it is — over (409) or turn-based.
        return if (settled) move(gameId, profileId, ply, uci) else view
    }

    private fun play(game: Loaded, ply: Int, uci: String, onSettled: () -> Unit): List<Pair<String, ServerEvent>> {
        val gameId = game.row.id
        val played = game.moves
        ensure(ply >= 0) { ApiProblem.badRequest() }
        if (ply < played.size) {
            val mine = (ply % 2 == 0) == (game.color == PlayerColor.WHITE)
            ensure(played[ply].uci == uci && mine) { ApiProblem.conflict(ErrorCodes.PLY_CONFLICT) }
            return emptyList()
        }
        val now = clock.now().toEpochMilliseconds()
        val settling = settleIn(game.row, now)
        if (settling.isNotEmpty()) {
            onSettled()
            return settling
        }
        ensure(game.row.status == GameStatus.ACTIVE.name) { ApiProblem.conflict(ErrorCodes.GAME_OVER) }
        ensure(ply == played.size) { ApiProblem.conflict(ErrorCodes.PLY_CONFLICT) }
        ensure(game.chess.position.sideToMove == game.color.side) { ApiProblem.conflict(ErrorCodes.NOT_YOUR_TURN) }
        val move = Move.parseUci(uci)
        ensure(move != null && game.chess.position.isLegal(move)) { ApiProblem.invalid(ErrorCodes.ILLEGAL_MOVE) }
        // Positive: a fallen flag was settled just above. A wall clock stepped back gives no free time.
        val left = game.row.clockOf(game.color)?.let { it - (now - game.row.turn_started_at).coerceAtLeast(0) }
        val san = game.chess.position.san(move)
        val next = game.chess.play(move)
        val mine = left?.let { it + INCREMENT.inWholeMilliseconds }
        val white = if (game.color == PlayerColor.WHITE) mine else game.row.white_clock_ms
        val black = if (game.color == PlayerColor.BLACK) mine else game.row.black_clock_ms
        database.gameQueries.insertMove(gameId, ply.toLong(), move.uci, san, now)
        database.gameQueries.afterMove(
            fen = next.position.fen,
            now = now,
            whiteClock = white,
            blackClock = black,
            mover = game.color.name,
            id = gameId,
        )
        val event = ServerEvent.MovePlayed(gameId, PlayedMove(ply, move.uci, san), next.position.fen, white, black)
        return game.toBoth(event) + (next.result?.let { finish(game, it, now) }.orEmpty())
    }

    public fun resign(gameId: String, profileId: String): GameView = act(gameId, profileId) { game ->
        ensure(game.row.status == GameStatus.ACTIVE.name) { ApiProblem.conflict(ErrorCodes.GAME_OVER) }
        finish(game, GameResult.Resignation(game.color.side.opposite), clock.now().toEpochMilliseconds())
    }

    /** Offers a draw, or agrees to the one the opponent offered. The opponent moving instead declines it. */
    public fun offerDraw(gameId: String, profileId: String): GameView = act(gameId, profileId) { game ->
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

    public fun declineDraw(gameId: String, profileId: String): GameView = act(gameId, profileId) { game ->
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
    public fun react(gameId: String, profileId: String, reactionId: String) {
        ensure(reactionId in Reactions.ALL) { ApiProblem.invalid(ErrorCodes.UNKNOWN_REACTION) }
        val events = database.writeTransaction {
            val game = load(gameId, profileId)
            val now = clock.now()
            val recent = database.gameQueries
                .reactionsSince(gameId, profileId, (now - REACTION_GAP).toEpochMilliseconds())
                .executeAsOne()
            val total = database.gameQueries.reactionsSince(gameId, profileId, 0).executeAsOne()
            ensure(recent == 0L && total < MAX_REACTIONS) {
                ApiProblem.tooManyRequests()
            }
            database.gameQueries.insertReaction(gameId, profileId, reactionId, now.toEpochMilliseconds())
            val opponent = game.opponent
            val allowed = database.profileQueries.mayPlay(from = profileId, to = opponent).executeAsOne() > 0
            if (allowed) listOf(opponent to ServerEvent.Reaction(gameId, game.color, reactionId)) else emptyList()
        }
        hub.publish(events)
    }

    /**
     * Ends live games whose side to move ran out of clock, and turns to turn-based the ones a player left, even when
     * nobody looks at them. Run every `ServerConfig.liveClockTick`; only a game that is due costs a write.
     */
    public fun sweepLive() {
        val now = clock.now().toEpochMilliseconds()
        database.gameQueries.liveGames().executeAsList()
            .filter { due(it, now) != null }
            .forEach { settle(it.id) }
    }

    /**
     * When the next live game falls due (a flag, or a player away for [DISCONNECT_GRACE]), as epoch ms, or `null`
     * when none can: a host without a background loop (a Durable Object's alarm) wakes up then to [sweepLive].
     */
    public fun nextLiveDue(): Long? = database.gameQueries.liveGames().executeAsList()
        .mapNotNull { row -> candidates(row).minOfOrNull { it.at } }
        .minOrNull()

    /**
     * Before acting on or showing a game: only its players get past this (404), and only a game that is due costs
     * a write — a plain read never takes the write lock.
     */
    private fun settleIfDue(gameId: String, profileId: String) {
        val row = database.gameQueries.gameOfPlayer(gameId, profileId).executeAsOneOrNull()
        ensure(row != null) { ApiProblem.notFound() }
        if (due(row, clock.now().toEpochMilliseconds()) != null) settle(gameId)
    }

    /** What has to happen to an active game by [now], if anything: whichever came first. */
    private fun due(row: Game_card, now: Long): Due? = candidates(row).filter { it.at <= now }.minByOrNull { it.at }

    /** What will happen to an active game unless someone moves or comes back, and when. */
    private fun candidates(row: Game_card): List<Due> {
        if (row.status != GameStatus.ACTIVE.name) return emptyList()
        val toMove = row.turn()
        val flagAt = row.deadline ?: row.clockOf(toMove)?.let { row.turn_started_at + it }
        val leftAt = if (row.mode == GameMode.LIVE.name) {
            listOf(row.white_profile_id, row.black_profile_id)
                .mapNotNull(presence::absentSince)
                .minOrNull()
                ?.let { maxOf(it, row.created_at) + DISCONNECT_GRACE.inWholeMilliseconds }
        } else {
            null
        }
        return listOfNotNull(flagAt?.let { Due.Flag(it, toMove) }, leftAt?.let(Due::ToTurn))
    }

    /** Applies what [due] says, in its own transaction (checked again in it). */
    private fun settle(gameId: String) {
        val events = database.writeTransaction {
            database.gameQueries.gameById(gameId).executeAsOneOrNull()
                ?.let { settleIn(it, clock.now().toEpochMilliseconds()) }
                .orEmpty()
        }
        hub.publish(events)
    }

    /**
     * Within the caller's transaction, applies everything due by [now], in order: a game seen late can have gone
     * turn-based and then run out of its days per move since.
     */
    private fun settleIn(first: Game_card, now: Long): List<Pair<String, ServerEvent>> {
        val events = mutableListOf<Pair<String, ServerEvent>>()
        var row = first
        repeat(MAX_TRANSITIONS) {
            val due = due(row, now) ?: return events
            events += when (due) {
                is Due.Flag -> {
                    finish(loaded(row, row.white_profile_id), GameResult.Timeout(due.side.side.opposite), due.at)
                }

                is Due.ToTurn -> {
                    database.gameQueries.toTurnBased(daysPerMove = FALLBACK_DAYS_PER_MOVE, now = due.at, id = row.id)
                    val changed = ServerEvent.GameModeChanged(row.id, GameMode.TURN)
                    listOf(row.white_profile_id to changed, row.black_profile_id to changed)
                }
            }
            row = database.gameQueries.gameById(row.id).executeAsOne()
        }
        return events
    }

    private sealed interface Due {
        val at: Long

        /** [side] ran out of time (per move, or their live clock) [at]. */
        data class Flag(override val at: Long, val side: PlayerColor) : Due

        /** A player of a live game had been away for [DISCONNECT_GRACE] [at]. */
        data class ToTurn(override val at: Long) : Due
    }

    private fun act(gameId: String, profileId: String, block: (Loaded) -> List<Pair<String, ServerEvent>>): GameView {
        settleIfDue(gameId, profileId)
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
        // A finished game shows stored clocks as they are: the side that lost on time shows 0:00, not its time at the
        // start of the turn.
        if (result is GameResult.Timeout && game.row.white_clock_ms != null) {
            val loser = if (result.winner == Side.WHITE) PlayerColor.BLACK else PlayerColor.WHITE
            database.gameQueries.zeroClock(side = loser.name, id = game.row.id)
        }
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
        val turn = row.turn()
        val live = row.white_clock_ms != null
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
            whiteClockMs = row.white_clock_ms,
            blackClockMs = row.black_clock_ms,
            clockStartedAt = row.turn_started_at.takeIf { live && active },
            serverNow = clock.now().toEpochMilliseconds().takeIf { live },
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

    public companion object {
        public const val MAX_DAYS_PER_MOVE: Int = 7
        public const val MAX_REACTIONS: Long = 30L

        /** Live games: 10 minutes each plus 5 seconds a move (docs/plans/05-online.md). */
        public val LIVE_CLOCK: Duration = 10.minutes
        public val INCREMENT: Duration = 5.seconds

        /** A live game whose player has been away this long goes on turn-based. */
        public val DISCONNECT_GRACE: Duration = 2.minutes

        /**
         * Days per move once a live game went turn-based: enough that a dropped connection never loses a game,
         * short enough that whoever is losing cannot leave it hanging for ever (owner's decision, 2026-12-12).
         */
        public const val FALLBACK_DAYS_PER_MOVE: Long = 3L

        /** A fallback to turn-based, then running out of its days: the most that can be due at once. */
        private const val MAX_TRANSITIONS = 2
        public val REACTION_GAP: Duration = 2.seconds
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

private fun Game_card.turn(): PlayerColor =
    if (Position.fromFen(fen).sideToMove == Side.WHITE) PlayerColor.WHITE else PlayerColor.BLACK

private fun Game_card.clockOf(color: PlayerColor): Long? =
    if (color == PlayerColor.WHITE) white_clock_ms else black_clock_ms
