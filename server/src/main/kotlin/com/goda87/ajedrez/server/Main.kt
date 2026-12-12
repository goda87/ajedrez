package com.goda87.ajedrez.server

import io.ktor.server.application.ApplicationStopped
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import kotlin.system.exitProcess
import kotlin.time.Clock
import org.slf4j.LoggerFactory

/** With arguments, the admin tools ([AdminCli]) on the same database; without, the server. */
fun main(args: Array<String>) {
    val config = ServerConfig.fromEnvironment()
    val (database, driver) = Databases.file(config.databasePath)
    if (args.isNotEmpty()) {
        val code = driver.use { AdminCli(database, Clock.System, ::println).run(args.toList()) }
        exitProcess(code)
    }
    val dependencies = ServerDependencies(database, Clock.System, config)
    LoggerFactory.getLogger("com.goda87.ajedrez.server.Main").info("Listening on port {}", config.port)
    embeddedServer(CIO, port = config.port, host = "0.0.0.0") {
        // After Ktor has drained the requests in flight on SIGTERM, not alongside it.
        monitor.subscribe(ApplicationStopped) { driver.close() }
        module(dependencies)
    }.start(wait = true)
}
