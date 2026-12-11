package com.goda87.ajedrez.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import org.jetbrains.compose.resources.StringResource

/**
 * A bottom-bar (or navigation-rail) tab, contributed by its feature:
 *
 * ```kotlin
 * @Provides @IntoSet
 * fun homeTab() = TopLevelDestination(route = HomeRoute, label = Res.string.home_tab, icon = …, order = 0)
 * ```
 *
 * [label] is a [StringResource], resolved in composition: `getString()` is `suspend` and cannot run in a
 * `@Provides` function. Tabs are sorted by [order]; the lowest is the start destination.
 *
 * A tab with [requiresOnline] is not shown at all while the device is "solo offline" (ADR-0008). It must not be
 * the start destination.
 */
public data class TopLevelDestination(
    val route: NavKey,
    val label: StringResource,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val order: Int,
    val requiresOnline: Boolean = false,
)
