package com.goda87.ajedrez.medals.presentation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.navigation.MedalsLink
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SubgraphContributor
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** "Mis medallas": the practice streak and the milestones. */
@Serializable
public data object MedalsRoute : NavKey

@Inject
@ContributesIntoSet(AppScope::class)
internal class MedalsSubgraph : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.medalsScreen(navigator)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) { subclass(MedalsRoute::class) }
    }
}

@Inject
@ContributesBinding(AppScope::class)
internal class MedalsRouteLink : MedalsLink {
    override fun route(): NavKey = MedalsRoute
}
