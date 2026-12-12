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
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

/** Refuses with [problem] unless [condition] holds: validation that reads as a list of rules. */
@OptIn(ExperimentalContracts::class)
internal inline fun ensure(condition: Boolean, problem: () -> ApiProblem) {
    contract { returns() implies condition }
    if (!condition) throw problem()
}

/** A refusal with a stable [code], thrown anywhere under a route and answered by [installErrors]. */
class ApiProblem(val status: HttpStatusCode, val code: String) : RuntimeException(code) {
    companion object {
        fun invalid(code: String) = ApiProblem(HttpStatusCode.UnprocessableEntity, code)

        fun badRequest() = ApiProblem(HttpStatusCode.BadRequest, ErrorCodes.BAD_REQUEST)

        fun notFound(code: String = ErrorCodes.NOT_FOUND) = ApiProblem(HttpStatusCode.NotFound, code)

        fun forbidden() = ApiProblem(HttpStatusCode.Forbidden, ErrorCodes.FORBIDDEN)

        fun conflict(code: String) = ApiProblem(HttpStatusCode.Conflict, code)
    }
}

private val log = LoggerFactory.getLogger("com.goda87.ajedrez.server.Errors")

internal fun Application.installErrors() {
    install(StatusPages) {
        exception<ApiProblem> { call, problem -> call.respond(problem.status, ApiError(problem.code)) }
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
