package com.goda87.ajedrez.server

import com.goda87.ajedrez.api.ErrorCodes
import com.goda87.ajedrez.api.LinkCodeResponse
import com.goda87.ajedrez.api.LinkDeviceRequest
import com.goda87.ajedrez.api.LinkDeviceResponse
import com.goda87.ajedrez.api.Role
import com.goda87.ajedrez.api.SessionGrant
import com.goda87.ajedrez.server.db.ServerDatabase
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

/**
 * Adding a device to a family (docs/SAFETY_PRIVACY.md, "Sesiones"): the adult's device asks for a 6-digit code for
 * some of the family's profiles; the new device types it within [LIFETIME] and gets a session for each. A code
 * works once, and a family has one live code at a time (a new one ends the last). Guessing is held back by the
 * rate limit on typed codes, the short life of each code and how few of them are live.
 */
public class DeviceLinks(
    private val database: ServerDatabase,
    private val clock: Clock,
    private val tokens: DeviceTokens,
) {
    public fun createCode(caller: DevicePrincipal, profileIds: List<String>): LinkCodeResponse {
        val wanted = profileIds.distinct()
        ensure(wanted.isNotEmpty() && wanted.size <= MAX_PROFILES) { ApiProblem.badRequest() }
        return database.writeTransaction {
            val family = database.profileQueries.profilesOfAccount(caller.accountId).executeAsList().map { it.id }
            ensure(family.containsAll(wanted)) { ApiProblem.invalid(ErrorCodes.UNKNOWN_PROFILE) }
            val now = clock.now()
            database.linkCodeQueries.deleteStaleLinkCodes(now.toEpochMilliseconds())
            database.linkCodeQueries.deleteLinkCodesOfAccount(caller.accountId)
            val code = generateSequence { newCode() }
                .take(ATTEMPTS)
                .firstOrNull {
                    database.linkCodeQueries.linkCodeHashTaken(DeviceTokens.hash(it)).executeAsOneOrNull() ==
                        null
                }
                ?: error("No free link code after $ATTEMPTS attempts")
            val id = Uuid.random().toString()
            val expiresAt = (now + LIFETIME).toEpochMilliseconds()
            database.linkCodeQueries.insertLinkCode(
                id,
                DeviceTokens.hash(code),
                caller.accountId,
                now.toEpochMilliseconds(),
                expiresAt,
            )
            wanted.forEach { database.linkCodeQueries.insertLinkCodeProfile(id, it) }
            LinkCodeResponse(code, expiresAt)
        }
    }

    public fun link(request: LinkDeviceRequest): LinkDeviceResponse {
        ensure(request.platform in Platforms.ALL) { ApiProblem.badRequest() }
        val code = request.code.filter(Char::isDigit)
        ensure(code.length == CODE_DIGITS) { ApiProblem.notFound(ErrorCodes.LINK_CODE_INVALID) }
        return database.writeTransaction {
            val now = clock.now().toEpochMilliseconds()
            val linkCode = database.linkCodeQueries.linkCodeByHash(DeviceTokens.hash(code), now).executeAsOneOrNull()
            ensure(linkCode != null) { ApiProblem.notFound(ErrorCodes.LINK_CODE_INVALID) }
            val profiles = database.linkCodeQueries.profilesOfLinkCode(linkCode).executeAsList()
            ensure(database.linkCodeQueries.deleteLinkCode(linkCode).value == 1L && profiles.isNotEmpty()) {
                ApiProblem.notFound(ErrorCodes.LINK_CODE_INVALID)
            }
            LinkDeviceResponse(
                profiles.map {
                    val role = Role.valueOf(it.role)
                    SessionGrant(it.id, it.nickname, it.avatar_id, role, tokens.issue(it.id, request.platform))
                },
            )
        }
    }

    private fun newCode(): String = (1..CODE_DIGITS).map { SecureRandom.nextInt(DIGITS) }.joinToString("")

    public companion object {
        public val LIFETIME: Duration = 10.minutes
        private const val CODE_DIGITS = 6
        private const val DIGITS = 10
        private const val ATTEMPTS = 20

        /** A family's profiles, adult included. */
        private const val MAX_PROFILES = Invites.MAX_CHILDREN + 1
    }
}
