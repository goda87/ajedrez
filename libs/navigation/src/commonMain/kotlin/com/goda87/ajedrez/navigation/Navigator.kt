package com.goda87.ajedrez.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey

/**
 * The only way screens change. Handed to every [SubgraphContributor].
 *
 * - `navigate(DetailRoute(id))` — push.
 * - `navigate(SuccessRoute, popUpTo = PopUpTo.Current)` — replace the current screen.
 * - `navigate(ListRoute, popUpTo = PopUpTo.TopLevel)` — end of a flow: back to the tab root, then push.
 * - `navigate(SettingsRoute)` where `SettingsRoute` is a tab — switches tab, keeping its back stack.
 */
public class Navigator(private val state: NavigationState) {
    public val currentRoute: NavKey get() = state.currentRoute

    public fun navigate(
        route: NavKey,
        popUpTo: PopUpTo = PopUpTo.None,
        launchSingleTop: Boolean = false,
    ) {
        if (route in state.backStacks.keys && popUpTo == PopUpTo.None) {
            switchToTab(route)
            return
        }
        val stack = state.backStacks.getValue(state.topLevelRoute)
        stack.pop(popUpTo)
        if (launchSingleTop && stack.lastOrNull()?.let { it::class == route::class } == true) {
            stack.removeLastOrNull()
        }
        stack.push(route)
    }

    /** Back: pop the current tab, or return to the start tab from another tab's root. */
    public fun goBack() {
        val stack = state.backStacks.getValue(state.topLevelRoute)
        if (stack.size > 1) {
            stack.removeLastOrNull()
        } else if (state.topLevelRoute != state.startRoute) {
            switchToTab(state.startRoute)
        }
    }

    /** A tab was tapped. Re-selecting the current tab pops it back to its root. */
    public fun selectTopLevel(route: NavKey) {
        if (route == state.topLevelRoute) {
            val stack = state.backStacks.getValue(route)
            while (stack.size > 1) stack.removeLastOrNull()
        }
        switchToTab(route)
    }

    private fun switchToTab(route: NavKey) {
        state.backStacks[route]?.let { stack -> if (stack.isEmpty()) stack.add(route) }
        state.topLevelRoute = route
    }

    // One stack never holds the same key twice: SaveableStateHolder rejects a duplicate registration.
    // Moving the existing entry to the top keeps its state.
    private fun NavBackStack<NavKey>.push(route: NavKey) {
        if (lastOrNull() == route) return
        remove(route)
        add(route)
    }

    private fun NavBackStack<NavKey>.pop(popUpTo: PopUpTo) {
        when (popUpTo) {
            PopUpTo.None -> {
                return
            }

            PopUpTo.Current -> {
                removeLastOrNull()
            }

            PopUpTo.TopLevel -> {
                while (size > 1) removeLastOrNull()
            }

            is PopUpTo.Route -> {
                val index = indexOfLast { it == popUpTo.key }
                if (index >= 0) {
                    val keep = if (popUpTo.inclusive) index else index + 1
                    while (size > keep) removeLastOrNull()
                }
            }
        }
    }
}
