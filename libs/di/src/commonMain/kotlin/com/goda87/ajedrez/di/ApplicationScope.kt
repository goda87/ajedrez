package com.goda87.ajedrez.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * A [CoroutineScope] that lives as long as the dependency graph — for work that must outlive any screen
 * (warming a cache, syncing). Never use `GlobalScope`.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class ApplicationScope

@ContributesTo(AppScope::class)
@BindingContainer
public object ApplicationScopeModule {
    @Provides
    @SingleIn(AppScope::class)
    @ApplicationScope
    internal fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
