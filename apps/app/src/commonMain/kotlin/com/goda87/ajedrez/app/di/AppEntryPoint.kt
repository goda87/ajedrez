package com.goda87.ajedrez.app.di

import com.goda87.ajedrez.navigation.AppGate
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.navigation.TopLevelDestination
import com.goda87.ajedrez.parental.OnlineAccessGate
import com.goda87.ajedrez.settings.domain.ObserveThemeModeUseCase
import dev.zacsweers.metrox.viewmodel.ViewModelGraph

/**
 * What [com.goda87.ajedrez.app.App] needs from the dependency graph.
 *
 * Every shell's `@DependencyGraph` extends this interface — that is the whole contract between a shell and the
 * shared UI. [ViewModelGraph] brings `metroViewModelFactory` and the (possibly empty) ViewModel multibindings.
 */
public interface AppEntryPoint : ViewModelGraph {
    public val subgraphContributors: Set<SubgraphContributor>
    public val topLevelDestinations: Set<TopLevelDestination>
    public val observeThemeMode: ObserveThemeModeUseCase
    public val appGates: Set<AppGate>

    /** Online tabs show only while it is open (ADR-0008). */
    public val onlineAccess: OnlineAccessGate
}
