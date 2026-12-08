package com.goda87.ajedrez.network

import com.goda87.ajedrez.di.DebugBuild
import com.goda87.ajedrez.logging.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory

/**
 * The one [HttpClient] of the app. Its two inputs come from outside this module:
 * - `HttpClientEngineFactory` — from each shell's graph factory.
 * - [NetworkConfig] — from `:apps:app`, built from `AppBuildConfig`.
 */
@ContributesTo(AppScope::class)
@BindingContainer
public object NetworkModule {
    @Provides
    @SingleIn(AppScope::class)
    internal fun provideHttpClient(
        engineFactory: HttpClientEngineFactory<HttpClientEngineConfig>,
        config: NetworkConfig,
        logger: Logger,
        @DebugBuild isDebug: Boolean,
    ): HttpClient = createHttpClient(engineFactory, config, logger, logBodies = isDebug)
}
