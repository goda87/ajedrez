package com.goda87.ajedrez.ios

import androidx.compose.ui.window.ComposeUIViewController
import com.goda87.ajedrez.app.App
import com.goda87.ajedrez.storage.KeychainStore
import com.goda87.ajedrez.storage.UserDefaultsStore
import dev.zacsweers.metro.createGraphFactory
import io.ktor.client.engine.darwin.Darwin
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import platform.UIKit.UIViewController

/** One graph per process, created on first use. */
@OptIn(ExperimentalNativeApi::class)
private val graph: IosAppGraph by lazy {
    createGraphFactory<IosAppGraph.Factory>().create(
        engineFactory = Darwin,
        isDebug = Platform.isDebugBinary,
        store = UserDefaultsStore(),
        secureStore = KeychainStore.forThisInstall(UserDefaultsStore()),
    )
}

/**
 * The iOS entry point, called from Swift (`iosApp/iosApp/iOSApp.swift`) as
 * `MainViewControllerKt.MainViewController()`.
 *
 * Swift-only SDKs that `cinterop` cannot bind are created on the Swift side and passed in here as
 * parameters implementing a Kotlin interface — keep this function the only boundary between the two.
 */
@Suppress("FunctionName")
fun MainViewController(): UIViewController = ComposeUIViewController { App(graph) }
