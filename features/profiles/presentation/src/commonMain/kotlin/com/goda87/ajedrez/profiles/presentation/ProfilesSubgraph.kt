package com.goda87.ajedrez.profiles.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SettingsLink
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.profiles.presentation.resources.Res
import com.goda87.ajedrez.profiles.presentation.resources.profiles_settings_link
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

/** Managing the players: reached from Ajustes. */
@Serializable
public data object ProfilesRoute : NavKey

@Inject
@ContributesIntoSet(AppScope::class)
internal class ProfilesSubgraph : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.profilesScreen(navigator)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(ProfilesRoute::class)
        }
    }
}

@ContributesTo(AppScope::class)
@BindingContainer
public object ProfilesSettingsModule {
    @Provides
    @IntoSet
    internal fun provideProfilesLink(): SettingsLink = SettingsLink(
        route = ProfilesRoute,
        label = Res.string.profiles_settings_link,
        icon = Icons.Filled.Face,
        order = 0,
    )
}
