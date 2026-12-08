package com.goda87.ajedrez.network

/**
 * A non-2xx response. `expectSuccess` is on, so every failed call surfaces as this exception — repositories
 * catch it (or let it propagate to the ViewModel) instead of inspecting status codes by hand.
 */
public class HttpError(
    public val code: Int,
    public val body: String,
    public val endpoint: String,
) : Exception("HTTP $code on $endpoint")
