package com.goda87.ajedrez.home.presentation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The home tab's root. Registered in [HomeSubgraph.routeSerializers]. */
@Serializable
public data object HomeRoute : NavKey

/** A route with an argument: the id travels in the route and survives process death with it. */
@Serializable
public data class HomeDetailRoute(val itemId: Long) : NavKey
