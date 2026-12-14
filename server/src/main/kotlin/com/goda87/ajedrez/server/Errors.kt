package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.api.ErrorCodes
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.respond
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("com.goda87.ajedrez.server.Errors")

internal fun Application.installErrors() {
    install(StatusPages) {
        exception<ApiProblem> { call, problem ->
            call.respond(HttpStatusCode.fromValue(problem.status), ApiError(problem.code))
        }
        exception<BadRequestException> { call, _ ->
            call.respond(HttpStatusCode.BadRequest, ApiError(ErrorCodes.BAD_REQUEST))
        }
        exception<Throwable> { call, cause ->
            // The path only: a query string may carry a secret (a WebSocket ticket, phase 5.3).
            log.error("Unhandled error on {} {}", call.request.httpMethod.value, redactPath(call.request.path()), cause)
            call.respond(HttpStatusCode.InternalServerError, ApiError(ErrorCodes.INTERNAL))
        }
        status(HttpStatusCode.Unauthorized) { call, status ->
            call.respond(status, ApiError(ErrorCodes.UNAUTHORIZED))
        }
        status(HttpStatusCode.NotFound) { call, status ->
            call.respond(status, ApiError(ErrorCodes.NOT_FOUND))
        }
        status(HttpStatusCode.TooManyRequests) { call, status ->
            call.respond(status, ApiError(ErrorCodes.TOO_MANY_REQUESTS))
        }
    }
}
