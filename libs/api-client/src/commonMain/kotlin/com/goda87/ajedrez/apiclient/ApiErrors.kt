package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.api.ApiError
import com.goda87.ajedrez.network.AppJson
import com.goda87.ajedrez.network.HttpError
import kotlin.coroutines.cancellation.CancellationException

/**
 * The backend refused: [status] and its stable [code] (`ErrorCodes` in libs/api-contract). Screens map codes to
 * messages; they never show what the server sent.
 */
public class ApiException(
    public val status: Int,
    public val code: String,
    cause: Throwable? = null,
) : Exception("HTTP $status: $code", cause) {
    /** The session is gone (revoked, signed out, profile deleted): this device has to be linked again. */
    public val isUnauthorized: Boolean get() = status == UNAUTHORIZED

    private companion object {
        const val UNAUTHORIZED = 401
    }
}

/** Runs one backend call, turning an [HttpError] into an [ApiException] with the server's code. */
internal suspend fun <T> backendCall(block: suspend () -> T): T = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: HttpError) {
    val code = runCatching { AppJson.decodeFromString(ApiError.serializer(), error.body).error }
        .getOrDefault("http_${error.code}")
    throw ApiException(error.code, code, error)
}
