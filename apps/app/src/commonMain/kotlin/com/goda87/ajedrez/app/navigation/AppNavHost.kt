package com.goda87.ajedrez.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.goda87.ajedrez.navigation.NavKeySerializer
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.navigation.TopLevelDestination
import com.goda87.ajedrez.navigation.decoratedEntries
import com.goda87.ajedrez.navigation.entriesInUse
import com.goda87.ajedrez.navigation.rememberNavigationState
import com.goda87.ajedrez.navigation.routeSerializersModule
import org.jetbrains.compose.resources.stringResource

/** Width from which tabs move from a bottom bar to a side rail (Material's "medium" window class). */
private val RailBreakpoint = 600.dp

/**
 * Assembles the navigation graph from what features contributed — this file imports no feature.
 *
 * Tabs come from `Set<TopLevelDestination>` (sorted by `order`; the first is the start destination) and
 * screens from `Set<SubgraphContributor>`.
 */
@Composable
internal fun AppNavHost(
    contributors: Set<SubgraphContributor>,
    destinations: Set<TopLevelDestination>,
    modifier: Modifier = Modifier,
) {
    val tabs = remember(destinations) { destinations.sortedBy(TopLevelDestination::order) }
    check(tabs.isNotEmpty()) { "No TopLevelDestination contributed: at least one feature must provide a tab." }

    val navigationState = rememberNavigationState(
        startRoute = tabs.first().route,
        topLevelRoutes = remember(tabs) { tabs.mapTo(LinkedHashSet(), TopLevelDestination::route) },
        navKeySerializer = NavKeySerializer,
        serializersModule = remember(contributors) { contributors.routeSerializersModule() },
    )
    val navigator = remember(navigationState) { Navigator(navigationState) }
    val entryProvider = remember(contributors, navigator) {
        entryProvider<NavKey> {
            contributors.forEach { it.contribute(navigator) }
        }
    }
    val entries = navigationState.entriesInUse(navigationState.decoratedEntries(entryProvider))

    AdaptiveNavigationScaffold(
        tabs = tabs,
        selectedRoute = navigationState.topLevelRoute,
        onSelect = navigator::selectTopLevel,
        modifier = modifier,
    ) {
        NavDisplay(
            entries = entries,
            onBack = navigator::goBack,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun AdaptiveNavigationScaffold(
    tabs: List<TopLevelDestination>,
    selectedRoute: NavKey,
    onSelect: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (tabs.size < 2) {
        Box(modifier.fillMaxSize()) { content() }
        return
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth >= RailBreakpoint) {
            Row(Modifier.fillMaxSize()) {
                // In landscape the rail sits where a camera cutout can be.
                NavigationRail(
                    windowInsets = NavigationRailDefaults.windowInsets.union(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
                    ),
                ) {
                    tabs.forEach { tab ->
                        val selected = tab.route == selectedRoute
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onSelect(tab.route) },
                            icon = { TabIcon(tab, selected) },
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    NavigationBar {
                        tabs.forEach { tab ->
                            val selected = tab.route == selectedRoute
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelect(tab.route) },
                                icon = { TabIcon(tab, selected) },
                                label = { Text(stringResource(tab.label)) },
                            )
                        }
                    }
                },
            ) { padding ->
                // Consuming the bar's padding stops each screen's own Scaffold from adding the navigation-bar
                // inset a second time.
                Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) { content() }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: TopLevelDestination, selected: Boolean) {
    // The label already names the tab for accessibility.
    Icon(imageVector = if (selected) tab.selectedIcon else tab.icon, contentDescription = null)
}
