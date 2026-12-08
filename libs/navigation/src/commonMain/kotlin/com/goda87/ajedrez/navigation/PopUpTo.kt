package com.goda87.ajedrez.navigation

import androidx.navigation3.runtime.NavKey

/** What to pop off the current back stack before pushing a new route. */
public sealed interface PopUpTo {
    /** Pop nothing: a plain push. */
    public data object None : PopUpTo

    /** Pop the current screen: the new route replaces it and back skips it. */
    public data object Current : PopUpTo

    /** Pop everything above the current tab's root. */
    public data object TopLevel : PopUpTo

    /**
     * Pop everything above the last occurrence of [key] ([inclusive] also pops [key] itself).
     * If [key] is not on the stack, nothing is popped.
     */
    public data class Route(val key: NavKey, val inclusive: Boolean = false) : PopUpTo
}
