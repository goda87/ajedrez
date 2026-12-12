package com.goda87.ajedrez.web

import com.goda87.ajedrez.app.di.AppEntryPoint
import com.goda87.ajedrez.di.DebugBuild
import com.goda87.ajedrez.storage.KeyValueStore
import com.goda87.ajedrez.storage.SecureStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory

/** The web dependency graph — the twin of `AndroidAppGraph`. */
@DependencyGraph(AppScope::class)
internal interface WebAppGraph : AppEntryPoint {
    @DependencyGraph.Factory
    fun interface Factory {
        fun create(
            @Provides engineFactory: HttpClientEngineFactory<HttpClientEngineConfig>,
            @Provides @DebugBuild isDebug: Boolean,
            @Provides store: KeyValueStore,
            @Provides secureStore: SecureStore,
        ): WebAppGraph
    }
}
