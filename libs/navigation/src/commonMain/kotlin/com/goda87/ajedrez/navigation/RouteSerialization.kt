package com.goda87.ajedrez.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.KSerializer
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.modules.EmptySerializersModule
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.plus

/**
 * The serializer the back stack is persisted with, on **every** platform.
 *
 * Nav3's reflective `NavKeySerializer` exists only on Android; Kotlin/Native and wasm cannot look a class up
 * by name. Using the polymorphic serializer everywhere means a forgotten route registration fails on the
 * platform you are developing on, not only on iOS.
 */
public val NavKeySerializer: KSerializer<NavKey> = PolymorphicSerializer(NavKey::class)

/** Every route the contributors register, merged into one module for [rememberNavigationState]. */
public fun Set<SubgraphContributor>.routeSerializersModule(): SerializersModule =
    fold(EmptySerializersModule()) { merged, contributor -> merged + contributor.routeSerializers }
