package com.goda87.ajedrez.engine

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position

/**
 * A UCI-style engine (Stockfish) behind our own types (ADR-0006). One instance per app: searches are serialised,
 * and cancelling the calling coroutine stops the search in the engine before returning.
 */
public interface ChessEngine {
    /**
     * The move the engine plays in [game]'s current position. The whole game is sent, so the engine sees repetitions.
     * [elo] weakens the engine (`UCI_Elo`, clamped to [EngineStrength.MIN_ELO]..[EngineStrength.MAX_ELO]); `null`
     * plays at full strength.
     */
    public suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int? = null): Move

    /** The best [lines] continuations from [position], best first, always at full strength. */
    public suspend fun analyse(position: Position, limits: SearchLimits, lines: Int = 1): List<EngineLine>
}

/** At least one limit should be set; an empty one is treated as [SearchLimits.DEFAULT]. */
public data class SearchLimits(
    val depth: Int? = null,
    val moveTimeMillis: Long? = null,
    val nodes: Long? = null,
) {
    public val isEmpty: Boolean get() = depth == null && moveTimeMillis == null && nodes == null

    public companion object {
        public val DEFAULT: SearchLimits = SearchLimits(depth = 12)
    }
}

/** A principal variation: [moves] starting from the analysed position, scored from the side to move's view. */
public data class EngineLine(
    val moves: List<Move>,
    val score: EngineScore,
    val depth: Int,
) {
    val firstMove: Move get() = moves.first()
}

/** Evaluation from the point of view of the side to move. */
public sealed interface EngineScore {
    /** [value] in centipawns; positive means the side to move is better. */
    public data class Centipawns(val value: Int) : EngineScore

    /** Mate in [moves] full moves; positive means the side to move mates, negative that it is mated. */
    public data class Mate(val moves: Int) : EngineScore

    /** The same score seen by the other side. */
    public fun negate(): EngineScore = when (this) {
        is Centipawns -> Centipawns(-value)
        is Mate -> Mate(-moves)
    }
}

public object EngineStrength {
    /** Stockfish's `UCI_Elo` range. Below it, the Kotlin bots and sampled Stockfish take over. */
    public const val MIN_ELO: Int = 1320
    public const val MAX_ELO: Int = 3190
}
