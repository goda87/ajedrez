package com.goda87.ajedrez.server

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

/** Every error body: a stable code for the app, never a message or a stack trace. */
@Serializable
data class ApiError(val error: String)

object ErrorCodes {
    const val BAD_REQUEST = "bad_request"
    const val UNAUTHORIZED = "unauthorized"
    const val FORBIDDEN = "forbidden"
    const val NOT_FOUND = "not_found"
    const val TOO_MANY_REQUESTS = "too_many_requests"
    const val INTERNAL = "internal"

    /** An invitation that does not exist, expired, was revoked or ran out of uses: the app cannot tell which. */
    const val INVITE_INVALID = "invite_invalid"

    /** A link code that does not exist, expired or was already used. */
    const val LINK_CODE_INVALID = "link_code_invalid"
    const val TERMS_NOT_ACCEPTED = "terms_not_accepted"
    const val NO_CHILDREN = "no_children"
    const val TOO_MANY_CHILDREN = "too_many_children"
    const val UNKNOWN_PROFILE = "unknown_profile"
    const val NICKNAME_LENGTH = "nickname_length"
    const val NICKNAME_CHARACTERS = "nickname_characters"
    const val NICKNAME_DIGITS = "nickname_digits"
    const val NICKNAME_BLOCKED = "nickname_blocked"
    const val NICKNAME_TAKEN = "nickname_taken"
    const val AVATAR_INVALID = "avatar_invalid"
    const val CHALLENGE_EXISTS = "challenge_exists"
    const val TOO_MANY_CHALLENGES = "too_many_challenges"
    const val ILLEGAL_MOVE = "illegal_move"
    const val NOT_YOUR_TURN = "not_your_turn"

    /** The ply sent is not the next one, or a different move was already played at it. */
    const val PLY_CONFLICT = "ply_conflict"
    const val GAME_OVER = "game_over"
    const val NO_DRAW_OFFER = "no_draw_offer"
    const val UNKNOWN_REACTION = "unknown_reaction"
}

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
