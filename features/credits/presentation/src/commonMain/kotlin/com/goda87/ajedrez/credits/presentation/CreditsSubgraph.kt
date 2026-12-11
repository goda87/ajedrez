package com.goda87.ajedrez.credits.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.credits.presentation.resources.Res
import com.goda87.ajedrez.credits.presentation.resources.credits_settings_link
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SettingsLink
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.parental.ParentalGate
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

/** Credits and third-party licenses: reached from Ajustes. */
@Serializable
public data object CreditsRoute : NavKey

/** The full text of one bundled license. */
@Serializable
public data class LicenseTextRoute(val license: License) : NavKey

@Inject
@ContributesIntoSet(AppScope::class)
internal class CreditsSubgraph(private val gate: ParentalGate) : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.creditsScreens(navigator, gate)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(CreditsRoute::class)
            subclass(LicenseTextRoute::class)
        }
    }
}

@ContributesTo(AppScope::class)
@BindingContainer
public object CreditsSettingsModule {
    @Provides
    @IntoSet
    internal fun provideCreditsLink(): SettingsLink = SettingsLink(
        route = CreditsRoute,
        label = Res.string.credits_settings_link,
        icon = Icons.Filled.Info,
        // Last: it is the least used entry in Ajustes.
        order = 900,
    )
}
