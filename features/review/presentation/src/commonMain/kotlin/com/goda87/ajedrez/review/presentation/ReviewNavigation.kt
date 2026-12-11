package com.goda87.ajedrez.review.presentation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.navigation.GameReviewLinks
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

/** "Mis partidas": the active player's games. */
@Serializable
public data object GamesRoute : NavKey

/** The review of one game, named by its `ReviewableGame.id` (or, from "Jugar", its `contentKey`). */
@Serializable
public data class ReviewRoute(val gameKey: String) : NavKey

@Inject
@ContributesIntoSet(AppScope::class)
internal class ReviewSubgraph : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.gamesScreen(navigator)
        scope.reviewScreen(navigator)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(GamesRoute::class)
            subclass(ReviewRoute::class)
        }
    }
}

@Inject
@ContributesBinding(AppScope::class)
internal class ReviewLinks : GameReviewLinks {
    override val games: NavKey = GamesRoute

    override fun review(gameKey: String): NavKey = ReviewRoute(gameKey)
}
