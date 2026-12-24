package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ErrorCodes
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract

/** The HTTP statuses the API answers with; each host maps them to its own type. */
public object Status {
    public const val OK: Int = 200
    public const val CREATED: Int = 201
    public const val NO_CONTENT: Int = 204
    public const val BAD_REQUEST: Int = 400
    public const val UNAUTHORIZED: Int = 401
    public const val FORBIDDEN: Int = 403
    public const val NOT_FOUND: Int = 404
    public const val CONFLICT: Int = 409
    public const val PAYLOAD_TOO_LARGE: Int = 413
    public const val UNPROCESSABLE: Int = 422
    public const val TOO_MANY_REQUESTS: Int = 429
    public const val INTERNAL: Int = 500
}

/** Refuses with [problem] unless [condition] holds: validation that reads as a list of rules. */
@OptIn(ExperimentalContracts::class)
public inline fun ensure(condition: Boolean, problem: () -> ApiProblem) {
    contract { returns() implies condition }
    if (!condition) throw problem()
}

/** A refusal with a stable [code] and HTTP [status], thrown anywhere under a route and answered by the host. */
public class ApiProblem(public val status: Int, public val code: String) : RuntimeException(code) {
    public companion object {
        public fun invalid(code: String): ApiProblem = ApiProblem(Status.UNPROCESSABLE, code)

        public fun badRequest(): ApiProblem = ApiProblem(Status.BAD_REQUEST, ErrorCodes.BAD_REQUEST)

        public fun notFound(code: String = ErrorCodes.NOT_FOUND): ApiProblem = ApiProblem(Status.NOT_FOUND, code)

        public fun forbidden(): ApiProblem = ApiProblem(Status.FORBIDDEN, ErrorCodes.FORBIDDEN)

        public fun conflict(code: String): ApiProblem = ApiProblem(Status.CONFLICT, code)

        public fun unauthorized(): ApiProblem = ApiProblem(Status.UNAUTHORIZED, ErrorCodes.UNAUTHORIZED)

        public fun tooManyRequests(): ApiProblem = ApiProblem(Status.TOO_MANY_REQUESTS, ErrorCodes.TOO_MANY_REQUESTS)
    }
}

/** Invitation and device-link codes open a door: they never reach a log. */
public fun redactPath(path: String): String = SECRET_SEGMENT.replace(path) { "${it.groupValues[1]}/***" }

private val SECRET_SEGMENT = Regex("(/(?:invites|link-codes))/+[^/?]+")
