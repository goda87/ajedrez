package com.goda87.ajedrez.web

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.goda87.ajedrez.app.App
import dev.zacsweers.metro.createGraphFactory
import io.ktor.client.engine.js.Js

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val graph = createGraphFactory<WebAppGraph.Factory>().create(
        engineFactory = Js,
        isDebug = false,
    )
    ComposeViewport { App(graph) }
}
