package com.goda87.ajedrez.network

/**
 * What the HTTP client needs to know about the backend. Provided by the composition root (`:apps:app`) from
 * the generated `AppBuildConfig`, so environments are a build decision, not a library one.
 */
public data class NetworkConfig(
    val baseUrl: String,
    val requestTimeoutMillis: Long = 30_000,
)
