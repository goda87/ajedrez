package com.goda87.ajedrez.settings.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.navigation.TopLevelDestination
import com.goda87.ajedrez.settings.presentation.resources.Res
import com.goda87.ajedrez.settings.presentation.resources.settings_tab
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

@Serializable
public data object SettingsRoute : NavKey

@Inject
@ContributesIntoSet(AppScope::class)
internal class SettingsSubgraph : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.settingsScreen(navigator)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(SettingsRoute::class)
        }
    }
}

@ContributesTo(AppScope::class)
@BindingContainer
public object SettingsTabModule {
    @Provides
    @IntoSet
    internal fun provideSettingsTab(): TopLevelDestination = TopLevelDestination(
        route = SettingsRoute,
        label = Res.string.settings_tab,
        icon = Icons.Outlined.Settings,
        selectedIcon = Icons.Filled.Settings,
        order = 100,
    )
}
