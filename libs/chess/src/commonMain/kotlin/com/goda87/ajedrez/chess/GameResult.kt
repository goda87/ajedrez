package com.goda87.ajedrez.chess

/** How a game ended. [winner] is `null` for draws. */
public sealed interface GameResult {
    public val winner: Side?

    public data class Checkmate(override val winner: Side) : GameResult

    public data class Resignation(override val winner: Side) : GameResult

    public data class Timeout(override val winner: Side) : GameResult

    public sealed interface Draw : GameResult {
        override val winner: Side? get() = null
    }

    public data object Stalemate : Draw

    public data object InsufficientMaterial : Draw

    /** Applied automatically (no claim needed): simpler for children. */
    public data object ThreefoldRepetition : Draw

    /** Applied automatically after 50 moves per side without capture or pawn move. */
    public data object FiftyMoveRule : Draw

    public data object Agreement : Draw
}

/** PGN result token: `1-0`, `0-1` or `1/2-1/2`. */
public val GameResult.pgnToken: String
    get() = when (winner) {
        Side.WHITE -> "1-0"
        Side.BLACK -> "0-1"
        null -> "1/2-1/2"
    }
