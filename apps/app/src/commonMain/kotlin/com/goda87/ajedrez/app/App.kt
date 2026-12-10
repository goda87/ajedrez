package com.goda87.ajedrez.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.goda87.ajedrez.app.di.AppEntryPoint
import com.goda87.ajedrez.app.navigation.AppNavHost
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.AppGate
import com.goda87.ajedrez.settings.domain.ThemeMode
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory

/**
 * The whole app, on every platform. Each shell builds its dependency graph and calls this — nothing else.
 *
 * Platform choices (HTTP engine, debug flag, Android `Context`…) are made by the shell when it builds the
 * graph, never here: this function only reads [entryPoint].
 */
@Composable
public fun App(entryPoint: AppEntryPoint) {
    val themeMode by remember(entryPoint) { entryPoint.observeThemeMode() }
        .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    AppTheme(darkTheme = darkTheme) {
        ProvideViewModelStoreOwner {
            CompositionLocalProvider(LocalMetroViewModelFactory provides entryPoint.metroViewModelFactory) {
                val gates = remember(entryPoint) { entryPoint.appGates.sortedBy(AppGate::order) }
                val online by entryPoint.onlineAccess.isOpen.collectAsState()
                val destinations = remember(entryPoint, online) {
                    entryPoint.topLevelDestinations.filterTo(LinkedHashSet()) { online || !it.requiresOnline }
                }
                Gated(gates) {
                    AppNavHost(contributors = entryPoint.subgraphContributors, destinations = destinations)
                }
            }
        }
    }
}

/** Each gate wraps the next, the lowest order outermost; the app is the innermost content. */
@Composable
private fun Gated(gates: List<AppGate>, content: @Composable () -> Unit) {
    val outer = gates.firstOrNull() ?: return content()
    outer.Content { Gated(gates.drop(1), content) }
}

/**
 * Navigation 3 scopes a `ViewModelStore` to every back-stack entry, but needs a parent owner to hang them on.
 * Android's Activity and iOS's `ComposeUIViewController` provide one; any host that does not gets one here.
 */
@Composable
private fun ProvideViewModelStoreOwner(content: @Composable () -> Unit) {
    if (LocalViewModelStoreOwner.current != null) {
        content()
        return
    }
    val owner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
