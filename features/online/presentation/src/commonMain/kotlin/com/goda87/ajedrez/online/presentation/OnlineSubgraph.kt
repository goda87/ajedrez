package com.goda87.ajedrez.online.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.outlined.Face
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.navigation.TopLevelDestination
import com.goda87.ajedrez.online.presentation.resources.Res
import com.goda87.ajedrez.online.presentation.resources.online_tab
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

@Serializable
public data object OnlineRoute : NavKey

@Serializable
public data class OnlineGameRoute(val gameId: String) : NavKey

@Inject
@ContributesIntoSet(AppScope::class)
internal class OnlineSubgraph : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.entry<OnlineRoute> {
            val viewModel: OnlineHomeViewModel = metroViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(viewModel) { viewModel.openGame.collect { navigator.navigate(OnlineGameRoute(it.gameId)) } }
            OnlineHomeScreen(
                state = state,
                onAction = viewModel::onAction,
                onOpenGame = { navigator.navigate(OnlineGameRoute(it)) },
            )
        }
        scope.entry<OnlineGameRoute> { route ->
            val viewModel: OnlineGameViewModel = metroViewModel()
            LaunchedEffect(route.gameId) { viewModel.open(route.gameId) }
            val state by viewModel.state.collectAsStateWithLifecycle()
            OnlineGameScreen(state = state, onAction = viewModel::onAction, onBack = navigator::goBack)
        }
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(OnlineRoute::class)
            subclass(OnlineGameRoute::class)
        }
    }
}

/** The "Online" tab: only while the device is not "solo offline" (ADR-0008). */
@ContributesTo(AppScope::class)
@BindingContainer
public object OnlineTabModule {
    @Provides
    @IntoSet
    internal fun provideOnlineTab(): TopLevelDestination = TopLevelDestination(
        route = OnlineRoute,
        label = Res.string.online_tab,
        icon = Icons.Outlined.Face,
        selectedIcon = Icons.Filled.Face,
        order = 30,
        requiresOnline = true,
    )
}
