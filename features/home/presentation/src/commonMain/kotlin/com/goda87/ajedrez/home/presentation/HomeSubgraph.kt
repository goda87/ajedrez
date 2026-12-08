package com.goda87.ajedrez.home.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Home
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.home.presentation.detail.homeDetailScreen
import com.goda87.ajedrez.home.presentation.list.homeScreen
import com.goda87.ajedrez.home.presentation.resources.Res
import com.goda87.ajedrez.home.presentation.resources.home_tab
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.navigation.TopLevelDestination
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** Puts the home screens into the app's navigation graph. Nothing outside this module names them. */
@Inject
@ContributesIntoSet(AppScope::class)
internal class HomeSubgraph : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.homeScreen(onItemClick = { id -> navigator.navigate(HomeDetailRoute(id)) })
        scope.homeDetailScreen(onBack = navigator::goBack)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(HomeRoute::class)
            subclass(HomeDetailRoute::class)
        }
    }
}

/** The home tab. `order = 0` makes it the start destination. */
@ContributesTo(AppScope::class)
@BindingContainer
public object HomeTabModule {
    @Provides
    @IntoSet
    internal fun provideHomeTab(): TopLevelDestination = TopLevelDestination(
        route = HomeRoute,
        label = Res.string.home_tab,
        icon = Icons.Outlined.Home,
        selectedIcon = Icons.Filled.Home,
        order = 0,
    )
}
