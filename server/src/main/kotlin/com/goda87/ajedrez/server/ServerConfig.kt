package com.goda87.ajedrez.server

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Everything the server reads from its environment; the Docker image sets these (see `server/README.md`). */
data class ServerConfig(
    val port: Int = DEFAULT_PORT,
    /** The SQLite file. Its directory is the Docker volume that Litestream backs up. */
    val databasePath: String = "data/ajedrez.db",
    /** Origins the web app is served from (`https://…`), allowed by CORS. Empty: no browser may call the API. */
    val allowedOrigins: List<AllowedOrigin> = emptyList(),
    /**
     * Whether a reverse proxy (Caddy, cloudflared) sits in front. Only then is `X-Forwarded-For` trusted for the
     * client's address: otherwise anyone could pick their own and dodge the rate limits.
     */
    val behindProxy: Boolean = false,
    val limits: RateLimits = RateLimits(),
    /** How often a live event stream checks its session is still valid: revoking a device closes it this soon. */
    val sessionCheck: Duration = 1.minutes,
    /** How often live games are checked for a fallen flag or a player gone away; `null` turns it off (tests). */
    val liveClockTick: Duration? = 1.seconds,
) {
    companion object {
        const val DEFAULT_PORT: Int = 8080

        fun fromEnvironment(env: Map<String, String> = System.getenv()): ServerConfig = ServerConfig(
            port = env["PORT"]?.toIntOrNull() ?: DEFAULT_PORT,
            databasePath = env["AJEDREZ_DATABASE"] ?: "data/ajedrez.db",
            allowedOrigins = AllowedOrigin.parseList(env["AJEDREZ_ALLOWED_ORIGINS"]),
            behindProxy = env["AJEDREZ_BEHIND_PROXY"] == "true",
        )
    }
}
