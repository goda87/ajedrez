package com.goda87.ajedrez.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.modules.SerializersModule

/**
 * How a feature puts its screens into the app's navigation graph without the app importing them.
 *
 * Contribute one per feature with `@ContributesIntoSet(AppScope::class)`; `:apps:app` collects the set and
 * calls [contribute] inside its `entryProvider { }`.
 *
 * ```kotlin
 * @Inject
 * @ContributesIntoSet(AppScope::class)
 * class HomeSubgraph : SubgraphContributor {
 *     context(scope: EntryProviderScope<NavKey>)
 *     override fun contribute(navigator: Navigator) {
 *         scope.homeScreen(onItemClick = { navigator.navigate(HomeDetailRoute(it)) })
 *     }
 *     override val routeSerializers = SerializersModule {
 *         polymorphic(NavKey::class) { subclass(HomeRoute::class); subclass(HomeDetailRoute::class) }
 *     }
 * }
 * ```
 */
public interface SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    public fun contribute(navigator: Navigator)

    /**
     * The `polymorphic(NavKey::class) { subclass(…) }` registration of **every** route [contribute] adds.
     *
     * The back stack is persisted with a `PolymorphicSerializer(NavKey::class)` on every platform (Kotlin/Native
     * and wasm have no reflection to find route classes), and it encodes on the first composition — so a route
     * missing here crashes the first time it is pushed, with `Serializer for subclass 'X' is not found in the
     * polymorphic scope of 'NavKey'`. Abstract on purpose: an empty default would compile and fail at runtime.
     */
    public val routeSerializers: SerializersModule
}
