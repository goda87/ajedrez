package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.server.db.ServerDatabase
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** Who a request comes from, once its device token checked out. */
data class DevicePrincipal(val sessionId: String, val profileId: String, val accountId: String, val role: Role)

/**
 * Device sessions (docs/SAFETY_PRIVACY.md): a random 256-bit token handed to the device once, of which only the
 * SHA-256 is kept. A session ends when revoked, when its profile is deleted, or after [UNUSED_FOR] without use.
 */
class DeviceTokens(private val database: ServerDatabase, private val clock: Clock) {
    private val random = SecureRandom()

    /** Starts a session and returns its token: the only time it exists outside the device. */
    fun issue(profileId: String, platform: String): String {
        val token = ByteArray(
            TOKEN_BYTES,
        ).also(random::nextBytes).let(Base64.getUrlEncoder().withoutPadding()::encodeToString)
        val now = clock.now().toEpochMilliseconds()
        database.deviceSessionQueries.insertSession(
            UUID.randomUUID().toString(),
            profileId,
            hash(token),
            platform,
            now,
            now,
        )
        return token
    }

    fun authenticate(token: String): DevicePrincipal? {
        val now = clock.now()
        val session = database.deviceSessionQueries
            .activeSession(tokenHash = hash(token), unusedSince = (now - UNUSED_FOR).toEpochMilliseconds())
            .executeAsOneOrNull() ?: return null
        val role = Role.entries.firstOrNull { it.name == session.role } ?: return null
        // Once an hour is enough to keep it alive, and spares a write on every request.
        if (now.toEpochMilliseconds() - session.last_seen_at > TOUCH_EVERY.inWholeMilliseconds) {
            database.deviceSessionQueries.touchSession(now.toEpochMilliseconds(), session.id)
        }
        return DevicePrincipal(session.id, session.profile_id, session.account_id, role)
    }

    fun isActive(sessionId: String): Boolean = database.deviceSessionQueries
        .sessionActive(sessionId, unusedSince = (clock.now() - UNUSED_FOR).toEpochMilliseconds())
        .executeAsOne() > 0

    fun revoke(sessionId: String) {
        database.deviceSessionQueries.revokeSession(now = clock.now().toEpochMilliseconds(), id = sessionId)
    }

    companion object {
        val UNUSED_FOR = 180.days
        private val TOUCH_EVERY = 1.hours
        private const val TOKEN_BYTES = 32

        fun hash(token: String): String =
            MessageDigest.getInstance("SHA-256").digest(token.encodeToByteArray()).joinToString("") {
                "%02x".format(it)
            }
    }
}
