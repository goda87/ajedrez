package com.goda87.ajedrez.android.di

import com.goda87.ajedrez.app.di.AppEntryPoint
import com.goda87.ajedrez.di.DebugBuild
import com.goda87.ajedrez.storage.KeyValueStore
import com.goda87.ajedrez.storage.SecureStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory

/**
 * The Android dependency graph. Declared here, not shared, because Metro merges contributions where the
 * graph is declared — see AGENTS.md › Dependency injection.
 *
 * Everything the platform must decide enters through [Factory]; everything else is contributed. When a binding
 * needs an Android `Context` (DataStore, WorkManager…), add `@Provides application: Application` to [Factory]
 * and pass `this` from `MainApplication`.
 */
@DependencyGraph(AppScope::class)
interface AndroidAppGraph : AppEntryPoint {
    @DependencyGraph.Factory
    fun interface Factory {
        fun create(
            @Provides engineFactory: HttpClientEngineFactory<HttpClientEngineConfig>,
            @Provides @DebugBuild isDebug: Boolean,
            @Provides store: KeyValueStore,
            @Provides secureStore: SecureStore,
        ): AndroidAppGraph
    }
}
