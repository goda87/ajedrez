package com.goda87.ajedrez.server

import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlin.time.Clock
import org.slf4j.LoggerFactory

fun main() {
    val config = ServerConfig.fromEnvironment()
    val (database, driver) = Databases.file(config.databasePath)
    val dependencies = ServerDependencies(database, Clock.System, config)
    LoggerFactory.getLogger("com.goda87.ajedrez.server.Main").info("Listening on port {}", config.port)
    Runtime.getRuntime().addShutdownHook(Thread { driver.close() })
    embeddedServer(CIO, port = config.port, host = "0.0.0.0") { module(dependencies) }.start(wait = true)
}
