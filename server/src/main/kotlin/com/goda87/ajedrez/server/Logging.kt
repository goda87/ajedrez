package com.goda87.ajedrez.server

import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.calllogging.processingTimeMillis
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import org.slf4j.LoggerFactory
import org.slf4j.event.Level

/**
 * One line per request: status, method, path and time. No client address (docs/SAFETY_PRIVACY.md: logs keep no
 * full IPs), no headers (the token), and codes typed by people are masked in the path.
 */
internal fun Application.installCallLogging() {
    install(CallLogging) {
        level = Level.INFO
        // Ktor's own loggers are kept at WARN in logback.xml; requests have their own.
        logger = LoggerFactory.getLogger("com.goda87.ajedrez.server.Calls")
        filter { it.request.path() != Paths.HEALTH }
        format { call ->
            "${call.response.status()?.value} ${call.request.httpMethod.value} ${redactPath(call.request.path())} " +
                "${call.processingTimeMillis()}ms"
        }
    }
}

/** Invitation and device-link codes open a door: they never reach a log. */
internal fun redactPath(path: String): String = SECRET_SEGMENT.replace(path) { "${it.groupValues[1]}/***" }

private val SECRET_SEGMENT = Regex("(/(?:invites|link-codes))/[^/?]+")
