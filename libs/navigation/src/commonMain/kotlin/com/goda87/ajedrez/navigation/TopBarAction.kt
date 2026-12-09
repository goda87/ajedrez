package com.goda87.ajedrez.navigation

import androidx.compose.runtime.Composable

/**
 * A button another feature puts in the top bar of a tab root — today, the active player's avatar for switching
 * player from "Jugar". Contributed with `@ContributesIntoSet(AppScope::class)`; the screen showing it receives the
 * whole set and draws it in ascending [order], so it does not depend on the contributing feature.
 */
public interface TopBarAction {
    public val order: Int

    /** May draw nothing, e.g. when there is a single player to switch between. */
    @Composable
    public fun Content()
}
