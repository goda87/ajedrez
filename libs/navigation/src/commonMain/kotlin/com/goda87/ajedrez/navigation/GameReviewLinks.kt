package com.goda87.ajedrez.navigation

import androidx.navigation3.runtime.NavKey

/**
 * The review feature's screens, for the play feature to open without importing their routes: "Mis partidas" from
 * the top bar of "Jugar", and "Revisar partida" when a game ends. Bound by the review feature.
 */
public interface GameReviewLinks {
    /** The list of the active player's games. */
    public val games: NavKey

    /** The review of the game whose `contentKey` (see `features/play/domain`) is [gameKey]. */
    public fun review(gameKey: String): NavKey
}
