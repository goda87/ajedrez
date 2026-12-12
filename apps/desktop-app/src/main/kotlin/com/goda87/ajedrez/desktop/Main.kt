package com.goda87.ajedrez.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.goda87.ajedrez.app.App
import com.goda87.ajedrez.app.config.AppBuildConfig
import com.goda87.ajedrez.storage.PrivateFileSecureStore
import com.goda87.ajedrez.storage.PropertiesFileStore
import dev.zacsweers.metro.createGraphFactory
import io.ktor.client.engine.cio.CIO

fun main() {
    val graph = createGraphFactory<DesktopAppGraph.Factory>().create(
        engineFactory = CIO,
        isDebug = System.getProperty("app.debug").toBoolean(),
        store = PropertiesFileStore.default(),
        secureStore = PrivateFileSecureStore.default(),
    )
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = AppBuildConfig.APP_NAME,
            state = rememberWindowState(width = 1024.dp, height = 720.dp),
        ) {
            App(graph)
        }
    }
}
