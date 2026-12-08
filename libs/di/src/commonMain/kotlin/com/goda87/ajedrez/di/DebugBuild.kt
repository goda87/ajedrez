package com.goda87.ajedrez.di

import dev.zacsweers.metro.Qualifier

/**
 * Whether this is a debuggable build. Each shell provides it through its graph factory (Android reads
 * `BuildConfig.DEBUG`, iOS `Platform.isDebugBinary`), because a KMP library has no build types of its own.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class DebugBuild
