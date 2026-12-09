package com.goda87.ajedrez.navigation

import androidx.compose.runtime.Composable

/**
 * Something the app needs before any tab is shown — today, knowing who is playing. Contributed by its feature
 * with `@ContributesIntoSet(AppScope::class)`; `App()` nests every gate around the navigation host, lowest
 * [order] outermost, so the app root imports no feature screen.
 */
public interface AppGate {
    public val order: Int

    /** Shows the gate's own UI until it is satisfied, then [content]. */
    @Composable
    public fun Content(content: @Composable () -> Unit)
}
