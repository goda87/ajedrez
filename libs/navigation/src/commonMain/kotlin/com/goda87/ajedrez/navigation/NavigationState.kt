package com.goda87.ajedrez.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.savedstate.compose.serialization.serializers.MutableStateSerializer
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.KSerializer
import kotlinx.serialization.modules.SerializersModule

/**
 * The persisted navigation state: one back stack per top-level destination, plus which one is selected.
 *
 * Survives configuration changes and process death. Restoring means turning stored blobs back into route
 * classes, which is why it needs [navKeySerializer] and the [serializersModule] that registers every route
 * (see [SubgraphContributor.routeSerializers]).
 */
@Composable
public fun rememberNavigationState(
    startRoute: NavKey,
    topLevelRoutes: Set<NavKey>,
    navKeySerializer: KSerializer<NavKey>,
    serializersModule: SerializersModule,
): NavigationState {
    val configuration = remember(serializersModule) {
        SavedStateConfiguration { this.serializersModule = serializersModule }
    }

    // Not keyed on topLevelRoutes: a tab appearing or disappearing (online on/off) must not throw the user out of
    // the tab they are in. The fallback below covers the selected tab disappearing.
    val topLevelRoute = rememberSerializable(
        startRoute,
        serializer = MutableStateSerializer(navKeySerializer),
        configuration = configuration,
    ) {
        mutableStateOf(startRoute)
    }

    val backStackSerializer = remember(navKeySerializer) { NavBackStackSerializer(navKeySerializer) }
    // key(route) ties each saved stack to its tab, not to its position: without it, inserting or removing a tab in
    // the middle (the online tab) hands every later tab the stack of its neighbour.
    val backStacks = topLevelRoutes.associateWith { route ->
        key(route) {
            rememberSerializable(
                serializer = backStackSerializer,
                configuration = configuration,
            ) { NavBackStack(route) }
        }
    }

    // A restored tab that no longer exists (it was removed in an app update) falls back to the start route.
    if (topLevelRoute.value !in topLevelRoutes) topLevelRoute.value = startRoute

    return remember(startRoute, topLevelRoutes) {
        NavigationState(
            startRoute = startRoute,
            topLevelRoute = topLevelRoute,
            backStacks = backStacks,
        )
    }
}

public class NavigationState(
    public val startRoute: NavKey,
    topLevelRoute: MutableState<NavKey>,
    public val backStacks: Map<NavKey, NavBackStack<NavKey>>,
) {
    /** The selected tab. */
    public var topLevelRoute: NavKey by topLevelRoute

    /** The visible route: the top of the selected tab's stack. */
    public val currentRoute: NavKey
        get() = backStacks[topLevelRoute]?.lastOrNull() ?: startRoute

    /**
     * The stacks rendered, bottom first. The start tab stays beneath any other tab, so back from a secondary
     * tab's root returns to the start tab before leaving the app.
     */
    public val stacksInUse: List<NavKey>
        get() = if (topLevelRoute == startRoute) listOf(startRoute) else listOf(startRoute, topLevelRoute)
}

/**
 * Decorates every back stack's entries so each entry keeps its own saveable state and its own
 * `ViewModelStore` (a ViewModel is scoped to its screen and cleared when the entry is popped).
 */
@Composable
public fun NavigationState.decoratedEntries(
    entryProvider: (NavKey) -> NavEntry<NavKey>,
): Map<NavKey, List<NavEntry<NavKey>>> = backStacks.mapValues { (route, stack) ->
    // Keyed by tab for the same reason as the stacks themselves: saved screen state and ViewModels follow the tab.
    key(route) {
        val decorators = listOf<NavEntryDecorator<NavKey>>(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        )
        rememberDecoratedNavEntries(
            backStack = stack,
            entryDecorators = decorators,
            entryProvider = entryProvider,
        )
    }
}

/** The entries `NavDisplay` should render right now, in [NavigationState.stacksInUse] order. */
public fun NavigationState.entriesInUse(
    decoratedEntries: Map<NavKey, List<NavEntry<NavKey>>>,
): List<NavEntry<NavKey>> = stacksInUse.flatMap { decoratedEntries[it].orEmpty() }
