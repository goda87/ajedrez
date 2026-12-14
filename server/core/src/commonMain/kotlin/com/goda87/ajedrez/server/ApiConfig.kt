package com.goda87.ajedrez.server

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** One origin the web app is served from, as browsers send it in `Origin`: scheme and host[:port], no path. */
public data class AllowedOrigin(public val scheme: String, public val host: String) {
    /** As a browser sends it in `Origin`. */
    public val origin: String get() = "$scheme://$host"

    public companion object {
        private val ORIGIN = Regex("^(https?)://([A-Za-z0-9.-]+(?::[0-9]+)?)/?$")

        /** Fails at startup on anything a browser's `Origin` could never match, instead of silently never matching. */
        public fun parse(origin: String): AllowedOrigin {
            val match = requireNotNull(ORIGIN.matchEntire(origin)) {
                "AJEDREZ_ALLOWED_ORIGINS: '$origin' is not an origin like https://ajedrez.example"
            }
            return AllowedOrigin(match.groupValues[1], match.groupValues[2])
        }

        /** A comma-separated list, as the hosts read it from their environment. */
        public fun parseList(origins: String?): List<AllowedOrigin> = origins.orEmpty()
            .split(',')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map(::parse)
    }
}

/** Requests per client address and [period]. */
public data class RateLimits(
    /** Every request. Generous: a child's app polls and moves, but nothing near this. */
    public val perMinute: Int = 300,
    /** Guessing doors (redeeming an invitation, linking a device): a person types a code, a script tries many. */
    public val codesPerMinute: Int = 10,
    public val period: Duration = 1.minutes,
)
