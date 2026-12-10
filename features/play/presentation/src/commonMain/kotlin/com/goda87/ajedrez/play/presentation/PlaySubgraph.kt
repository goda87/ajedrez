package com.goda87.ajedrez.play.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.navigation.GameReviewLinks
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SettingsLink
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.navigation.TopBarAction
import com.goda87.ajedrez.navigation.TopLevelDestination
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.coach_settings_link
import com.goda87.ajedrez.play.presentation.resources.play_tab
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** The "Jugar" tab: a game on this device, against a person or a bot. */
@Serializable
public data object PlayRoute : NavKey

@Inject
@ContributesIntoSet(AppScope::class)
internal class PlaySubgraph(
    topBarActions: Set<TopBarAction>,
    private val reviewLinks: GameReviewLinks,
) : SubgraphContributor {
    private val topBarActions = topBarActions.sortedBy(TopBarAction::order)

    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.playScreen(navigator, topBarActions, reviewLinks)
        scope.newGameScreen(navigator)
        scope.coachSettingsScreen(navigator)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(PlayRoute::class)
            subclass(NewGameRoute::class)
            subclass(CoachSettingsRoute::class)
        }
    }
}

/** `order = 0`: the start destination. */
@ContributesTo(AppScope::class)
@BindingContainer
public object PlayTabModule {
    @Provides
    @IntoSet
    internal fun providePlayTab(): TopLevelDestination = TopLevelDestination(
        route = PlayRoute,
        label = Res.string.play_tab,
        icon = Icons.Outlined.PlayArrow,
        selectedIcon = Icons.Filled.PlayArrow,
        order = 0,
    )
}

/** Ajustes › Entrenador, right after the players (the coach is set per player). */
@ContributesTo(AppScope::class)
@BindingContainer
public object CoachSettingsModule {
    @Provides
    @IntoSet
    internal fun provideCoachSettingsLink(): SettingsLink = SettingsLink(
        route = CoachSettingsRoute,
        label = Res.string.coach_settings_link,
        icon = Icons.Filled.Face,
        order = 100,
    )
}
