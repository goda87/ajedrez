package com.goda87.ajedrez.coroutines

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Blocking IO (disk, network on engines that block). Inject it; never call `Dispatchers.IO` directly. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class IoDispatcher

/** CPU-bound work. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class DefaultDispatcher

/** The UI thread. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class MainDispatcher

@ContributesTo(AppScope::class)
@BindingContainer
public object DispatchersModule {
    @Provides
    @IoDispatcher
    internal fun provideIoDispatcher(): CoroutineDispatcher = ioDispatcher

    @Provides
    @DefaultDispatcher
    internal fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @MainDispatcher
    internal fun provideMainDispatcher(): CoroutineDispatcher = Dispatchers.Main
}

/** `Dispatchers.IO` only exists on the JVM-based targets, so it is chosen per platform. */
internal expect val ioDispatcher: CoroutineDispatcher
